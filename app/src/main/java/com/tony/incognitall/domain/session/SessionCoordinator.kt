package com.tony.incognitall.domain.session

import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Serialises private-session startup, background locking, wiping, and process-exit readiness.
 */
interface SessionCoordinator {

    /** Current process-scoped session lifecycle state. */
    val state: StateFlow<SessionState>

    /** Marker observed before the current session was marked open. */
    val previousSessionClosedCleanly: StateFlow<Boolean?>

    /** Emits only after all wipe operations have settled and process termination is safe. */
    val terminationRequests: SharedFlow<SessionTerminationReason>

    /**
     * Wall-clock time in milliseconds at which the background wipe is due, or `null` when no timed
     * wipe is pending. A level change while the app is away moves it.
     */
    val scheduledWipeAtEpochMillis: StateFlow<Long?>

    /**
     * Marks the session open and removes startup residue before Gecko can be created.
     *
     * Safe to invoke repeatedly; work runs at most once per process.
     *
     * @return [Resource.Success] after mandatory cleanup, or [Resource.Error] if Gecko must not
     *         be created in this process.
     */
    suspend fun prepareForStartup(): Resource<Unit>

    /**
     * Creates the private Gecko session after successful startup cleanup.
     *
     * @return [Resource.Success] with the active session, or [Resource.Error] when startup fails.
     */
    suspend fun activate(): Resource<SessionState.Active>

    /** Starts or refreshes the optional terminal-wipe timer when the app is backgrounded. */
    fun onAppBackgrounded()

    /** Cancels the background timer and restores an active session when possible. */
    fun onAppForegrounded()

    /**
     * Attempts every mandatory cleanup step exactly once and joins concurrent callers.
     *
     * @param reason Non-sensitive trigger for the terminal wipe.
     * @return Summary of failed steps after every step has settled.
     */
    suspend fun secureExit(reason: SessionTerminationReason): SessionWipeResult
}
