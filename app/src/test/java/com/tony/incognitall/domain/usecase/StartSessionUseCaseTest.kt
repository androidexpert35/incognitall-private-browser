package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.repository.BlocklistRepository
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import com.tony.incognitall.domain.security.SecureBytes
import com.tony.incognitall.domain.security.SessionKeyManager
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * Verifies private session startup behavior.
 */
class StartSessionUseCaseTest {

    @Test
    fun `given saved protection level when session starts then policy is applied before gecko initializes`() = runBlocking {
        val sessionKeyManager = FakeSessionKeyManager()
        val browserEngine = FakeBrowserEngine()
        val policyProvider = FakeProtectionPolicyProvider(
            initialLevel = ProtectionLevel.HARDENED,
        )

        val result = StartSessionUseCase(
            sessionKeyManager = sessionKeyManager,
            browserEngine = browserEngine,
            protectionPolicyProvider = policyProvider,
        ).invoke()

        assertThat(result).isInstanceOf(SessionState.Active::class.java)
        assertThat(result.sessionId).isNotNull()
        assertThat(sessionKeyManager.generateKeyCalls).isEqualTo(1)
        assertThat(policyProvider.hydrateCount).isEqualTo(1)
        // The policy must reach the runtime before the session exists, so the first page load
        // already runs under the selected level rather than a default corrected moments later.
        assertThat(browserEngine.events).containsExactly(
            "applyProtectionPolicy:HARDENED",
            "initialize",
            "applyProtectionPolicy:HARDENED",
        ).inOrder()
    }

    @Test
    fun `given maximum level without javascript when session starts then both reach the applied policy`() = runBlocking {
        val browserEngine = FakeBrowserEngine()

        StartSessionUseCase(
            sessionKeyManager = FakeSessionKeyManager(),
            browserEngine = browserEngine,
            protectionPolicyProvider = FakeProtectionPolicyProvider(
                initialLevel = ProtectionLevel.MAXIMUM,
                preferences = UserProtectionPreferences(
                    adblockEnabled = true,
                    cookieBlockingMode = CookieBlockingMode.STRICT,
                    safeBrowsingEnabled = true,
                    ultraJavaScriptEnabled = false,
                    backgroundWipeDelay = null,
                ),
            ),
        ).invoke()

        val applied = browserEngine.appliedPolicies.first()
        assertThat(applied.javaScriptEnabled).isFalse()
        assertThat(applied.maxTabs).isEqualTo(1)
    }
}
private class FakeSessionKeyManager : SessionKeyManager {
    var generateKeyCalls: Int = 0
    private val generatedCopy = SecureBytes(byteArrayOf(1, 2, 3))

    override fun generateKey(): SecureBytes {
        generateKeyCalls += 1
        return generatedCopy
    }

    override fun currentKey(): SecureBytes? = null

    override fun destroyKey() = Unit
}

private class FakeBrowserEngine : BrowserEngine {
    override val canGoBack: Boolean = false
    override val pageState: Flow<BrowserTab> = emptyFlow()
    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = MutableStateFlow(null)
    override val isFullScreen: StateFlow<Boolean> = MutableStateFlow(false)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = MutableStateFlow(true)

    val events = mutableListOf<String>()

    override fun initialize() {
        events += "initialize"
    }

    override fun navigate(url: String) = Unit

    override fun goBack() = Unit

    override fun goForward() = Unit

    override fun reload() = Unit

    override fun stopLoading() = Unit

    override suspend fun closeSessions() = Unit

    override suspend fun clearBrowsingData() = Unit

    override suspend fun shutdown() = Unit

    override fun exitFullScreen() = Unit

    override fun clearContextMenuTarget() = Unit

    override fun applyCookieBlocking(mode: CookieBlockingMode) {
        events += "applyCookieBlocking:${mode.name}"
    }

    override fun setAdblockEnabled(enabled: Boolean) {
        events += "setAdblockEnabled:$enabled"
    }

    override fun setSafeBrowsingEnabled(enabled: Boolean) {
        events += "setSafeBrowsingEnabled:$enabled"
    }

    val appliedPolicies = mutableListOf<ProtectionPolicy>()

    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) {
        appliedPolicies += policy
        events += "applyProtectionPolicy:${policy.level.name}"
    }

    override fun reloadActiveSessions() = Unit
    override fun setTopContentInset(devicePx: Int) = Unit
}

private class FakeBlocklistRepository : BlocklistRepository {
    override suspend fun getStartupRefreshRequirement(): BlocklistStartupRequirement =
        BlocklistStartupRequirement.UpToDate

    override suspend fun downloadAndSave() = error("Not needed in this test")

    override suspend fun loadFromDisk(): List<String> = emptyList()

    override suspend fun checkForUpdates() = error("Not needed in this test")

    override fun refreshForStartup(): Flow<BlocklistRefreshState> = emptyFlow()

    override fun reloadRuntime() = Unit

    override fun isReady(): Boolean = true

    override fun getMetadata(): List<BlocklistMeta> = emptyList()

    override fun observeMetadata(): Flow<List<BlocklistMeta>> = emptyFlow()
}

private class FakeUserPreferencesRepository(
    private val adblockEnabled: Boolean,
    private val cookieBlockingMode: CookieBlockingMode,
    private val safeBrowsingEnabled: Boolean,
) : UserPreferencesRepository {
    override suspend fun getSearchEngine() = error("Not needed in this test")

    override suspend fun saveSearchEngine(engine: com.tony.incognitall.domain.model.SearchEngine) = Unit

    override suspend fun isAdblockEnabled(): Boolean = adblockEnabled

    override suspend fun setAdblockEnabled(enabled: Boolean) = Unit

    override fun observeAdblockEnabled() = emptyFlow<Boolean>()

    override suspend fun getCookieBlockingMode(): CookieBlockingMode = cookieBlockingMode

    override suspend fun setCookieBlockingMode(mode: CookieBlockingMode) = Unit

    override fun observeCookieBlockingMode(): Flow<CookieBlockingMode> = flowOf(cookieBlockingMode)

    override suspend fun isSafeBrowsingEnabled(): Boolean = safeBrowsingEnabled

    override suspend fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override suspend fun isUltraJavaScriptEnabled(): Boolean = true
    override suspend fun setUltraJavaScriptEnabled(enabled: Boolean) = Unit
    override suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay? = null
    override suspend fun setBackgroundWipeDelay(level: ProtectionLevel, delay: BackgroundWipeDelay?) = Unit
    override suspend fun isGuideCompleted(): Boolean = true
    override suspend fun markGuideCompleted() = Unit

    override fun observeSafeBrowsingEnabled(): Flow<Boolean> = flowOf(safeBrowsingEnabled)

    override suspend fun getProtectionLevel(): ProtectionLevel = ProtectionLevel.default
    override suspend fun setProtectionLevel(level: ProtectionLevel) = Unit
    override fun observeProtectionLevel(): Flow<ProtectionLevel> = flowOf(ProtectionLevel.default)
}
