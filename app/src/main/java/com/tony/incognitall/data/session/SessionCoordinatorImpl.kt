package com.tony.incognitall.data.session

import android.util.Log
import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.domain.resource.ResourceError
import com.tony.incognitall.di.qualifier.MainDispatcher
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import com.tony.incognitall.domain.model.SessionWipeStep
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.ClipboardController
import com.tony.incognitall.domain.repository.SessionMarkerRepository
import com.tony.incognitall.domain.repository.SessionResidueCleaner
import com.tony.incognitall.domain.security.SessionKeyManager
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.domain.usecase.StartSessionUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides the single idempotent state machine for the process-private browser session.
 *
 * @property startSessionUseCase Creates the private Gecko session after startup cleanup.
 * @property browserEngine Browser runtime split into independently awaited teardown operations.
 * @property sessionKeyManager In-memory key holder zeroed on startup and terminal wipe.
 * @property clipboardController Platform clipboard cleaner, used only by the terminal wipe.
 * @property sessionMarkerRepository Non-sensitive clean-close marker persistence.
 * @property sessionResidueCleaner Gecko-profile and plaintext-export cleaner.
 * @property mainDispatcher Dispatcher that serialises lifecycle and Gecko operations.
 * @property protectionPolicyProvider Source of the active level's background-wipe policy.
 */
@Singleton
class SessionCoordinatorImpl @Inject constructor(
    private val startSessionUseCase: StartSessionUseCase,
    private val browserEngine: BrowserEngine,
    private val sessionKeyManager: SessionKeyManager,
    private val clipboardController: ClipboardController,
    private val sessionMarkerRepository: SessionMarkerRepository,
    private val sessionResidueCleaner: SessionResidueCleaner,
    @param:MainDispatcher private val mainDispatcher: CoroutineDispatcher,
    private val protectionPolicyProvider: ProtectionPolicyProvider,
) : SessionCoordinator {

    private val transitionMutex = Mutex()
    private val coordinatorScope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    private val _previousSessionClosedCleanly = MutableStateFlow<Boolean?>(null)
    private val _terminationRequests = MutableSharedFlow<SessionTerminationReason>(
        replay = 1,
        extraBufferCapacity = 1,
    )

    private val _scheduledWipeAtEpochMillis = MutableStateFlow<Long?>(null)

    private var backgroundWipeJob: Job? = null

    /** `true` while the app is away, also before a session exists. */
    private var isAppInBackground: Boolean = false
    private var lastWipeResult: SessionWipeResult? = null
    private var terminationRequested: Boolean = false

    override val state: StateFlow<SessionState> = _state.asStateFlow()
    override val previousSessionClosedCleanly: StateFlow<Boolean?> =
        _previousSessionClosedCleanly.asStateFlow()
    override val terminationRequests: SharedFlow<SessionTerminationReason> =
        _terminationRequests.asSharedFlow()
    override val scheduledWipeAtEpochMillis: StateFlow<Long?> =
        _scheduledWipeAtEpochMillis.asStateFlow()

    /** Performs mandatory pre-Gecko cleanup once and leaves the state at [SessionState.Starting]. */
    override suspend fun prepareForStartup(): Resource<Unit> = withContext(mainDispatcher) {
        transitionMutex.withLock {
            when (_state.value) {
                SessionState.Idle -> Unit
                is SessionState.Starting,
                is SessionState.Active,
                is SessionState.BackgroundLocked -> return@withLock Resource.Success(Unit)
                is SessionState.Wiping -> return@withLock Resource.Error(
                    ResourceError.LogicError("Session wipe is already running", "SESSION_WIPING")
                )
                is SessionState.Wiped -> return@withLock Resource.Error(
                    ResourceError.LogicError("A new process is required", "SESSION_WIPED")
                )
            }

            val previousMarker = runCatching {
                sessionMarkerRepository.wasPreviousSessionClosedCleanly()
            }.getOrNull()
            _previousSessionClosedCleanly.value = previousMarker
            _state.value = SessionState.Starting(previousMarker)

            // Hydrated before any cleanup step so that a wipe triggered during startup already
            // uses the user's selected level rather than the conservative pre-hydration default.
            runCatching { protectionPolicyProvider.hydrate() }

            val failures = linkedSetOf<SessionWipeStep>()
            attempt(failures, SessionWipeStep.CLOSURE_MARKER) {
                sessionMarkerRepository.markSessionOpen()
            }
            attempt(failures, SessionWipeStep.PROFILE_DELETE) {
                sessionResidueCleaner.deleteGeckoProfile()
            }
            attempt(failures, SessionWipeStep.EXPORT_DELETE) {
                sessionResidueCleaner.deleteTemporaryExports()
            }
            // The clipboard is deliberately left alone here: at startup it holds whatever the user
            // copied elsewhere, often the very link they are about to paste. The terminal wipe
            // clears it.
            attempt(failures, SessionWipeStep.KEY_ZERO) {
                sessionKeyManager.destroyKey()
            }

            if (failures.isNotEmpty()) {
                val result = SessionWipeResult(failures)
                _state.value = SessionState.Wiped(result)
                return@withLock Resource.Error(
                    ResourceError.StorageError("Mandatory startup cleanup did not complete")
                )
            }
            Resource.Success(Unit)
        }
    }

    /** Creates one active private session after startup cleanup and reuses it on repeated calls. */
    override suspend fun activate(): Resource<SessionState.Active> = withContext(mainDispatcher) {
        transitionMutex.withLock {
            when (val current = _state.value) {
                is SessionState.Active -> return@withLock Resource.Success(current)
                is SessionState.BackgroundLocked ->
                    return@withLock Resource.Success(SessionState.Active(current.sessionId))
                SessionState.Idle -> return@withLock Resource.Error(
                    ResourceError.LogicError("Startup cleanup has not run", "SESSION_NOT_PREPARED")
                )
                is SessionState.Wiping -> return@withLock Resource.Error(
                    ResourceError.LogicError("Session wipe is already running", "SESSION_WIPING")
                )
                is SessionState.Wiped -> return@withLock Resource.Error(
                    ResourceError.LogicError("A new process is required", "SESSION_WIPED")
                )
                is SessionState.Starting -> Unit
            }

            runCatching { startSessionUseCase() }
                .fold(
                    onSuccess = { active ->
                        _state.value = active
                        // The user may have left during startup, when there was no session to lock.
                        if (isAppInBackground) onAppBackgrounded()
                        Resource.Success(active)
                    },
                    onFailure = { throwable ->
                        logFailure(SessionWipeStep.SESSION_START, throwable)
                        val failures = linkedSetOf(SessionWipeStep.SESSION_START)
                        attempt(failures, SessionWipeStep.KEY_ZERO) {
                            sessionKeyManager.destroyKey()
                        }
                        val result = SessionWipeResult(failures)
                        _state.value = SessionState.Wiped(result)
                        Resource.Error(
                            ResourceError.ServiceError(
                                message = "Private session could not start",
                                errorCode = "SESSION_START_FAILED",
                            )
                        )
                    },
                )
        }
    }

    /**
     * Locks the active session and applies the active level's background-wipe policy.
     *
     * The provider's cached policy is followed, also when it changes while the app is away.
     * It wipes without any timer, schedules the wipe after the configured delay, or never wipes.
     */
    override fun onAppBackgrounded() {
        isAppInBackground = true
        val active = _state.value as? SessionState.Active ?: return
        backgroundWipeJob?.cancel()
        _state.value = SessionState.BackgroundLocked(
            sessionId = active.sessionId,
            lockedAtEpochMillis = System.currentTimeMillis(),
        )

        backgroundWipeJob = coordinatorScope.launch {
            awaitBackgroundWipe()
            secureExit(SessionTerminationReason.BACKGROUND_TIMEOUT)
        }
    }

    /**
     * Returns when the session has to be wiped. A level change that ends while the app is in the
     * background counts from that moment, with the delay of the new level.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun awaitBackgroundWipe() {
        protectionPolicyProvider.policy
            .map { policy -> policy.backgroundWipePolicy }
            .distinctUntilChanged()
            .transformLatest { wipePolicy ->
                _scheduledWipeAtEpochMillis.value = (wipePolicy as? BackgroundWipePolicy.After)
                    ?.let { after -> System.currentTimeMillis() + after.timeoutMillis }
                when (wipePolicy) {
                    BackgroundWipePolicy.Disabled -> Unit
                    BackgroundWipePolicy.Immediate -> emit(Unit)
                    is BackgroundWipePolicy.After -> {
                        delay(wipePolicy.timeoutMillis)
                        emit(Unit)
                    }
                }
            }
            .first()
    }

    /** Cancels a pending background wipe and restores the same active session identity. */
    override fun onAppForegrounded() {
        isAppInBackground = false
        backgroundWipeJob?.cancel()
        backgroundWipeJob = null
        _scheduledWipeAtEpochMillis.value = null
        val locked = _state.value as? SessionState.BackgroundLocked ?: return
        _state.value = SessionState.Active(locked.sessionId)
    }

    /** Attempts every terminal wipe step once and notifies the host only after completion. */
    override suspend fun secureExit(reason: SessionTerminationReason): SessionWipeResult {
        val outcome = withContext(NonCancellable + mainDispatcher) {
            transitionMutex.withLock {
                lastWipeResult?.let { cached -> return@withLock WipeOutcome(cached, false) }

                backgroundWipeJob?.cancel()
                backgroundWipeJob = null
                _scheduledWipeAtEpochMillis.value = null
                val sessionId = when (val current = _state.value) {
                    is SessionState.Active -> current.sessionId
                    is SessionState.BackgroundLocked -> current.sessionId
                    is SessionState.Wiping -> current.sessionId
                    else -> null
                }
                _state.value = SessionState.Wiping(sessionId = sessionId, reason = reason)

                val failures = linkedSetOf<SessionWipeStep>()
                attempt(failures, SessionWipeStep.SESSION_CLOSE) {
                    browserEngine.closeSessions()
                }
                // Steps that do not depend on Gecko run before its shutdown, so a native crash
                // while the engine is being torn down cannot skip them.
                attempt(failures, SessionWipeStep.EXPORT_DELETE) {
                    sessionResidueCleaner.deleteTemporaryExports()
                }
                attempt(failures, SessionWipeStep.CLIPBOARD_CLEAR) {
                    clipboardController.clearPrimaryClip()
                }
                attempt(failures, SessionWipeStep.KEY_ZERO) {
                    sessionKeyManager.destroyKey()
                }
                attempt(failures, SessionWipeStep.GECKO_CLEAR) {
                    browserEngine.clearBrowsingData()
                }
                attempt(failures, SessionWipeStep.GECKO_SHUTDOWN) {
                    browserEngine.shutdown()
                }
                attempt(failures, SessionWipeStep.PROFILE_DELETE) {
                    sessionResidueCleaner.deleteGeckoProfile()
                }
                if (failures.isEmpty()) {
                    attempt(failures, SessionWipeStep.CLOSURE_MARKER) {
                        sessionMarkerRepository.markSessionClosedCleanly()
                    }
                }

                val result = SessionWipeResult(failures)
                lastWipeResult = result
                _state.value = SessionState.Wiped(result)
                val shouldRequestTermination = !terminationRequested
                terminationRequested = true
                WipeOutcome(result, shouldRequestTermination)
            }
        }

        if (outcome.shouldRequestTermination) {
            _terminationRequests.emit(reason)
            coordinatorScope.cancel()
        }
        return outcome.result
    }

    private suspend fun attempt(
        failures: MutableSet<SessionWipeStep>,
        step: SessionWipeStep,
        operation: suspend () -> Unit,
    ) {
        runCatching { operation() }
            .onFailure { throwable ->
                failures += step
                logFailure(step, throwable)
            }
    }

    private fun logFailure(step: SessionWipeStep, throwable: Throwable) {
        // Step name and exception class are intentionally the only logged fields: no paths,
        // URLs, exception messages, browsing data, or key material can reach production logs.
        // Diagnostics must never interrupt the remaining best-effort cleanup steps.
        runCatching {
            Log.e(
                LOG_TAG,
                "Session lifecycle step failed: $step (${throwable.javaClass.simpleName})",
            )
        }
    }

    private data class WipeOutcome(
        val result: SessionWipeResult,
        val shouldRequestTermination: Boolean,
    )

    private companion object {
        const val LOG_TAG = "SessionCoordinator"
    }
}
