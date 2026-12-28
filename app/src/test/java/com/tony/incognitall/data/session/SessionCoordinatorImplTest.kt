package com.tony.incognitall.data.session

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeStep
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.ClipboardController
import com.tony.incognitall.domain.repository.SessionMarkerRepository
import com.tony.incognitall.domain.repository.SessionResidueCleaner
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import com.tony.incognitall.domain.security.SecureBytes
import com.tony.incognitall.domain.security.SessionKeyManager
import com.tony.incognitall.domain.usecase.StartSessionUseCase
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Verifies the reliable process-scoped session lifecycle and every roadmap failure path. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionCoordinatorImplTest {

    @Test
    fun `given process recreation when startup prepares then residue is cleaned before gecko starts`() = runTest {
        val fixture = fixture(previousCleanMarker = false)

        fixture.coordinator.prepareForStartup()

        assertThat(fixture.coordinator.previousSessionClosedCleanly.value).isFalse()
        assertThat(fixture.coordinator.state.value).isEqualTo(SessionState.Starting(false))
        assertThat(fixture.engine.initializeCalls).isEqualTo(0)
        assertThat(fixture.events).containsExactly(
            "marker.read",
            "marker.open",
            "profile.delete",
            "exports.delete",
            "key.destroy",
        ).inOrder()

        fixture.coordinator.activate()

        assertThat(fixture.engine.initializeCalls).isEqualTo(1)
        assertThat(fixture.events.indexOf("engine.initialize"))
            .isGreaterThan(fixture.events.indexOf("key.destroy"))
        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Active::class.java)
    }

    @Test
    fun `given rotation-like background foreground cycle when timeout passes then active session survives`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.HARDENED)
        val active = fixture.coordinator.state.value as SessionState.Active

        fixture.coordinator.onAppBackgrounded()
        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.BackgroundLocked::class.java)

        advanceTimeBy(30_000L)
        fixture.coordinator.onAppForegrounded()
        advanceTimeBy(HARDENED_TIMEOUT_MILLIS)
        advanceUntilIdle()

        assertThat(fixture.coordinator.state.value).isEqualTo(active)
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(0)
    }

    @Test
    fun `given active session in background when timeout elapses then session is wiped before termination request`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.HARDENED)

        fixture.coordinator.onAppBackgrounded()
        advanceTimeBy(HARDENED_TIMEOUT_MILLIS)
        advanceUntilIdle()

        val wiped = fixture.coordinator.state.value as SessionState.Wiped
        assertThat(wiped.result.completedCleanly).isTrue()
        assertThat(fixture.coordinator.terminationRequests.first())
            .isEqualTo(SessionTerminationReason.BACKGROUND_TIMEOUT)
        assertThat(fixture.events).containsAtLeast(
            "engine.sessions.close",
            "exports.delete",
            "clipboard.clear",
            "key.destroy",
            "engine.data.clear",
            "engine.shutdown",
            "profile.delete",
            "marker.clean",
        ).inOrder()
    }

    @Test
    fun `given wipe step failures when panic close runs then all later steps are still attempted`() = runTest {
        val fixture = activeFixture(
            failedEngineStep = SessionWipeStep.GECKO_SHUTDOWN,
            failedResidueStep = SessionWipeStep.EXPORT_DELETE,
        )

        val result = fixture.coordinator.secureExit(SessionTerminationReason.PANIC_CLOSE)

        assertThat(result.failedSteps).containsExactly(
            SessionWipeStep.GECKO_SHUTDOWN,
            SessionWipeStep.EXPORT_DELETE,
        )
        assertThat(fixture.events).containsAtLeast(
            "exports.delete",
            "clipboard.clear",
            "key.destroy",
            "engine.data.clear",
            "engine.shutdown",
            "profile.delete",
        ).inOrder()
        assertThat(fixture.events).doesNotContain("marker.clean")
        assertThat(fixture.coordinator.terminationRequests.first())
            .isEqualTo(SessionTerminationReason.PANIC_CLOSE)
    }

    @Test
    fun `given repeated concurrent panic close when invoked then teardown executes exactly once`() = runTest {
        val fixture = activeFixture()

        val results = listOf(
            async { fixture.coordinator.secureExit(SessionTerminationReason.PANIC_CLOSE) },
            async { fixture.coordinator.secureExit(SessionTerminationReason.PANIC_CLOSE) },
            async { fixture.coordinator.secureExit(SessionTerminationReason.PANIC_CLOSE) },
        ).awaitAll()

        assertThat(results).containsExactlyElementsIn(List(3) { results.first() })
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(1)
        assertThat(fixture.engine.clearDataCalls).isEqualTo(1)
        assertThat(fixture.engine.shutdownCalls).isEqualTo(1)
        assertThat(fixture.events.count { it == "marker.clean" }).isEqualTo(1)
    }

    @Test
    fun `given maximum level when app is backgrounded then session is wiped without waiting for a timer`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.MAXIMUM)

        fixture.coordinator.onAppBackgrounded()
        // No advanceTimeBy: MAXIMUM must not depend on a delay that a killed process may never
        // reach. Only the already-queued coroutine is allowed to run.
        advanceUntilIdle()

        val wiped = fixture.coordinator.state.value as SessionState.Wiped
        assertThat(wiped.result.completedCleanly).isTrue()
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(1)
        assertThat(fixture.coordinator.terminationRequests.first())
            .isEqualTo(SessionTerminationReason.BACKGROUND_TIMEOUT)
    }

    @Test
    fun `given private level when app is backgrounded then session survives the hardened timeout`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.PRIVATE)

        fixture.coordinator.onAppBackgrounded()
        // runCurrent, not advanceUntilIdle: the latter would drain the pending 5-minute delay
        // and could never distinguish "not yet due" from "never scheduled".
        advanceTimeBy(HARDENED_TIMEOUT_MILLIS)
        runCurrent()

        assertThat(fixture.coordinator.state.value)
            .isInstanceOf(SessionState.BackgroundLocked::class.java)
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(0)

        advanceTimeBy(PRIVATE_TIMEOUT_MILLIS - HARDENED_TIMEOUT_MILLIS)
        advanceUntilIdle()

        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Wiped::class.java)
    }

    @Test
    fun `given ultra with a chosen delay when app is left then the wipe waits for it`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.MAXIMUM)
        fixture.policyProvider.run {
            preferences = preferences.copy(backgroundWipeDelay = BackgroundWipeDelay.FIVE_MINUTES)
            refreshPreferences()
        }

        fixture.coordinator.onAppBackgrounded()
        advanceTimeBy(5 * 60 * 1_000L - 1)
        runCurrent()
        assertThat(fixture.coordinator.state.value)
            .isInstanceOf(SessionState.BackgroundLocked::class.java)

        advanceUntilIdle()
        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Wiped::class.java)
    }

    @Test
    fun `given the background wipe turned off when app is left for long then the session survives`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.PRIVATE)
        fixture.policyProvider.run {
            preferences = preferences.copy(backgroundWipeDelay = BackgroundWipeDelay.NEVER)
            refreshPreferences()
        }

        fixture.coordinator.onAppBackgrounded()
        advanceTimeBy(100 * PRIVATE_TIMEOUT_MILLIS)
        runCurrent()

        assertThat(fixture.coordinator.state.value)
            .isInstanceOf(SessionState.BackgroundLocked::class.java)
        fixture.coordinator.onAppForegrounded()
        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Active::class.java)
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(0)
    }

    @Test
    fun `given app left during the switch when maximum level takes effect then session is wiped at once`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.PRIVATE)
        fixture.coordinator.onAppBackgrounded()
        advanceTimeBy(1_000L)
        runCurrent()
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(0)

        fixture.policyProvider.run { setLevel(previewPolicy(ProtectionLevel.MAXIMUM)) }
        runCurrent()

        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Wiped::class.java)
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(1)
    }

    @Test
    fun `given app left during the switch when hardened level takes effect then its delay applies`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.PRIVATE)
        fixture.coordinator.onAppBackgrounded()
        runCurrent()

        fixture.policyProvider.run { setLevel(previewPolicy(ProtectionLevel.HARDENED)) }
        advanceTimeBy(HARDENED_TIMEOUT_MILLIS - 1)
        runCurrent()
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(0)

        advanceTimeBy(1)
        runCurrent()
        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Wiped::class.java)
    }

    @Test
    fun `given app back in front when maximum level takes effect then session is kept`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.PRIVATE)
        fixture.coordinator.onAppBackgrounded()
        runCurrent()
        fixture.coordinator.onAppForegrounded()

        fixture.policyProvider.run { setLevel(previewPolicy(ProtectionLevel.MAXIMUM)) }
        advanceUntilIdle()

        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Active::class.java)
        assertThat(fixture.engine.closeSessionCalls).isEqualTo(0)
    }

    @Test
    fun `given a timed wipe when the app is left then its deadline is published until the return`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.HARDENED)
        assertThat(fixture.coordinator.scheduledWipeAtEpochMillis.value).isNull()

        val leftAt = System.currentTimeMillis()
        fixture.coordinator.onAppBackgrounded()
        runCurrent()

        assertThat(fixture.coordinator.scheduledWipeAtEpochMillis.value)
            .isAtLeast(leftAt + HARDENED_TIMEOUT_MILLIS)
        fixture.coordinator.onAppForegrounded()
        assertThat(fixture.coordinator.scheduledWipeAtEpochMillis.value).isNull()
    }

    @Test
    fun `given a pending timed wipe when the session is wiped by hand then the deadline is gone`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.HARDENED)
        fixture.coordinator.onAppBackgrounded()
        runCurrent()

        fixture.coordinator.secureExit(SessionTerminationReason.PANIC_CLOSE)

        assertThat(fixture.coordinator.scheduledWipeAtEpochMillis.value).isNull()
    }

    @Test
    fun `given the background wipe turned off when the app is left then no deadline is published`() = runTest {
        val fixture = activeFixture(protectionLevel = ProtectionLevel.PRIVATE)
        fixture.policyProvider.run {
            preferences = preferences.copy(backgroundWipeDelay = BackgroundWipeDelay.NEVER)
            refreshPreferences()
        }

        fixture.coordinator.onAppBackgrounded()
        runCurrent()

        assertThat(fixture.coordinator.scheduledWipeAtEpochMillis.value).isNull()
    }

    @Test
    fun `given app left during startup when the session becomes active then its timed wipe still runs`() = runTest {
        val fixture = fixture(previousCleanMarker = true, protectionLevel = ProtectionLevel.HARDENED)
        fixture.coordinator.prepareForStartup()
        fixture.coordinator.onAppBackgrounded()

        fixture.coordinator.activate()
        runCurrent()

        assertThat(fixture.coordinator.state.value)
            .isInstanceOf(SessionState.BackgroundLocked::class.java)
        assertThat(fixture.coordinator.scheduledWipeAtEpochMillis.value).isNotNull()
        advanceTimeBy(HARDENED_TIMEOUT_MILLIS)
        advanceUntilIdle()
        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Wiped::class.java)
    }

    @Test
    fun `given app left and back during startup when the session becomes active then it is kept`() = runTest {
        val fixture = fixture(previousCleanMarker = true, protectionLevel = ProtectionLevel.MAXIMUM)
        fixture.coordinator.prepareForStartup()
        fixture.coordinator.onAppBackgrounded()
        fixture.coordinator.onAppForegrounded()

        fixture.coordinator.activate()
        advanceUntilIdle()

        assertThat(fixture.coordinator.state.value).isInstanceOf(SessionState.Active::class.java)
    }

    private suspend fun TestScope.activeFixture(
        protectionLevel: ProtectionLevel = ProtectionLevel.HARDENED,
        failedEngineStep: SessionWipeStep? = null,
        failedResidueStep: SessionWipeStep? = null,
    ): SessionCoordinatorFixture {
        val fixture = fixture(
            previousCleanMarker = true,
            protectionLevel = protectionLevel,
            failedEngineStep = failedEngineStep,
        )
        fixture.coordinator.prepareForStartup()
        fixture.coordinator.activate()
        fixture.events.clear()
        fixture.residueCleaner.failedStep = failedResidueStep
        return fixture
    }

    private fun TestScope.fixture(
        previousCleanMarker: Boolean?,
        protectionLevel: ProtectionLevel = ProtectionLevel.HARDENED,
        failedEngineStep: SessionWipeStep? = null,
    ): SessionCoordinatorFixture {
        val events = mutableListOf<String>()
        val engine = RecordingSessionBrowserEngine(events, failedEngineStep)
        val keyManager = RecordingCoordinatorKeyManager(events)
        val residueCleaner = RecordingResidueCleaner(events)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val policyProvider = FakeProtectionPolicyProvider(initialLevel = protectionLevel)
        val coordinator = SessionCoordinatorImpl(
            startSessionUseCase = StartSessionUseCase(
                sessionKeyManager = keyManager,
                browserEngine = engine,
                protectionPolicyProvider = policyProvider,
            ),
            browserEngine = engine,
            sessionKeyManager = keyManager,
            clipboardController = RecordingCoordinatorClipboard(events),
            sessionMarkerRepository = RecordingSessionMarker(events, previousCleanMarker),
            sessionResidueCleaner = residueCleaner,
            mainDispatcher = dispatcher,
            protectionPolicyProvider = policyProvider,
        )
        return SessionCoordinatorFixture(coordinator, engine, residueCleaner, events, policyProvider)
    }

    private companion object {
        /** Mirrors ProtectionPolicyResolver's HARDENED background timeout. */
        const val HARDENED_TIMEOUT_MILLIS = 60 * 1_000L

        /** Mirrors ProtectionPolicyResolver's PRIVATE background timeout. */
        const val PRIVATE_TIMEOUT_MILLIS = 5 * 60 * 1_000L
    }
}

private data class SessionCoordinatorFixture(
    val coordinator: SessionCoordinatorImpl,
    val engine: RecordingSessionBrowserEngine,
    val residueCleaner: RecordingResidueCleaner,
    val events: MutableList<String>,
    val policyProvider: FakeProtectionPolicyProvider,
)

private class RecordingSessionBrowserEngine(
    private val events: MutableList<String>,
    private val failedStep: SessionWipeStep?,
) : BrowserEngine {
    override val canGoBack: Boolean = false
    override val pageState: Flow<BrowserTab> = emptyFlow()
    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = MutableStateFlow(null)
    override val isFullScreen: StateFlow<Boolean> = MutableStateFlow(false)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = MutableStateFlow(true)
    var initializeCalls: Int = 0
    var closeSessionCalls: Int = 0
    var clearDataCalls: Int = 0
    var shutdownCalls: Int = 0

    override fun initialize() {
        initializeCalls += 1
        events += "engine.initialize"
    }

    override fun navigate(url: String) = Unit
    override fun goBack() = Unit
    override fun goForward() = Unit
    override fun reload() = Unit
    override fun stopLoading() = Unit

    override suspend fun closeSessions() {
        closeSessionCalls += 1
        events += "engine.sessions.close"
        failIf(SessionWipeStep.SESSION_CLOSE)
    }

    override suspend fun clearBrowsingData() {
        clearDataCalls += 1
        events += "engine.data.clear"
        failIf(SessionWipeStep.GECKO_CLEAR)
    }

    override suspend fun shutdown() {
        shutdownCalls += 1
        events += "engine.shutdown"
        failIf(SessionWipeStep.GECKO_SHUTDOWN)
    }

    override fun exitFullScreen() = Unit
    override fun clearContextMenuTarget() = Unit
    override fun applyCookieBlocking(mode: CookieBlockingMode) = Unit
    override fun setAdblockEnabled(enabled: Boolean) = Unit
    override fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) = Unit
    override fun reloadActiveSessions() = Unit
    override fun setTopContentInset(devicePx: Int) = Unit

    private fun failIf(step: SessionWipeStep) {
        if (failedStep == step) error("simulated $step failure")
    }
}

private class RecordingSessionMarker(
    private val events: MutableList<String>,
    private val previousCleanMarker: Boolean?,
) : SessionMarkerRepository {
    override suspend fun wasPreviousSessionClosedCleanly(): Boolean? {
        events += "marker.read"
        return previousCleanMarker
    }

    override suspend fun markSessionOpen() {
        events += "marker.open"
    }

    override suspend fun markSessionClosedCleanly() {
        events += "marker.clean"
    }
}

private class RecordingResidueCleaner(
    private val events: MutableList<String>,
) : SessionResidueCleaner {
    var failedStep: SessionWipeStep? = null
    override suspend fun deleteGeckoProfile() {
        events += "profile.delete"
        if (failedStep == SessionWipeStep.PROFILE_DELETE) error("simulated profile failure")
    }

    override suspend fun deleteTemporaryExports() {
        events += "exports.delete"
        if (failedStep == SessionWipeStep.EXPORT_DELETE) error("simulated export failure")
    }
}

private class RecordingCoordinatorKeyManager(
    private val events: MutableList<String>,
) : SessionKeyManager {
    override fun generateKey(): SecureBytes {
        events += "key.generate"
        return SecureBytes(byteArrayOf(1, 2, 3))
    }

    override fun currentKey(): SecureBytes? = null
    override fun destroyKey() {
        events += "key.destroy"
    }
}

private class RecordingCoordinatorClipboard(
    private val events: MutableList<String>,
) : ClipboardController {
    override fun clearPrimaryClip() {
        events += "clipboard.clear"
    }
}

private class CoordinatorPreferencesRepository : UserPreferencesRepository {
    override suspend fun getSearchEngine(): SearchEngine = SearchEngine.default
    override suspend fun saveSearchEngine(engine: SearchEngine) = Unit
    override suspend fun isAdblockEnabled(): Boolean = true
    override suspend fun setAdblockEnabled(enabled: Boolean) = Unit
    override fun observeAdblockEnabled(): Flow<Boolean> = flowOf(true)
    override suspend fun getCookieBlockingMode(): CookieBlockingMode = CookieBlockingMode.default
    override suspend fun setCookieBlockingMode(mode: CookieBlockingMode) = Unit
    override fun observeCookieBlockingMode(): Flow<CookieBlockingMode> = flowOf(CookieBlockingMode.default)
    override suspend fun isSafeBrowsingEnabled(): Boolean = true
    override suspend fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override suspend fun isUltraJavaScriptEnabled(): Boolean = true
    override suspend fun setUltraJavaScriptEnabled(enabled: Boolean) = Unit
    override suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay? = null
    override suspend fun setBackgroundWipeDelay(level: ProtectionLevel, delay: BackgroundWipeDelay?) = Unit
    override suspend fun isGuideCompleted(): Boolean = true
    override suspend fun markGuideCompleted() = Unit
    override fun observeSafeBrowsingEnabled(): Flow<Boolean> = flowOf(true)
    override suspend fun getProtectionLevel(): ProtectionLevel = ProtectionLevel.default
    override suspend fun setProtectionLevel(level: ProtectionLevel) = Unit
    override fun observeProtectionLevel(): Flow<ProtectionLevel> = flowOf(ProtectionLevel.default)
}
