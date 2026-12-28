package com.tony.incognitall.data.policy

import com.google.common.truth.Truth.assertThat
import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import com.tony.incognitall.domain.usecase.SetProtectionLevelUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Exercises the production [ProtectionPolicyProviderImpl] rather than the test fake, including
 * the full level-change path, so a defect in the real provider cannot hide behind the fake.
 */
class ProtectionPolicyProviderImplTest {

    private val resolver = ProtectionPolicyResolver()

    @Test
    fun `given no stored level when hydrated then the default level is published`() = runTest {
        val repository = InMemoryPreferencesRepository()
        val provider = ProtectionPolicyProviderImpl(repository, resolver)

        provider.hydrate()

        assertThat(provider.policy.value.level).isEqualTo(ProtectionLevel.default)
    }

    @Test
    fun `given a stored level when hydrated then that level is published`() = runTest {
        val repository = InMemoryPreferencesRepository(protectionLevel = ProtectionLevel.MAXIMUM)
        val provider = ProtectionPolicyProviderImpl(repository, resolver)

        provider.hydrate()

        assertThat(provider.policy.value.level).isEqualTo(ProtectionLevel.MAXIMUM)
        assertThat(provider.policy.value.javaScriptEnabled).isTrue()
    }

    @Test
    fun `given the background wipe turned off when hydrated then no level wipes`() = runTest {
        for (level in ProtectionLevel.entries) {
            val repository = InMemoryPreferencesRepository(protectionLevel = level)
            repository.backgroundWipeDelay = BackgroundWipeDelay.NEVER
            val provider = ProtectionPolicyProviderImpl(repository, resolver)

            provider.hydrate()

            assertThat(provider.policy.value.backgroundWipePolicy)
                .isEqualTo(BackgroundWipePolicy.Disabled)
        }
    }

    @Test
    fun `given a chosen delay when another level is previewed then it shows its own`() = runTest {
        val repository = InMemoryPreferencesRepository(protectionLevel = ProtectionLevel.PRIVATE)
        repository.backgroundWipeDelay = BackgroundWipeDelay.NEVER
        val provider = ProtectionPolicyProviderImpl(repository, resolver)
        provider.hydrate()

        assertThat(provider.previewPolicy(ProtectionLevel.PRIVATE).backgroundWipePolicy)
            .isEqualTo(BackgroundWipePolicy.Disabled)
        assertThat(provider.previewPolicy(ProtectionLevel.HARDENED).backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.ONE_MINUTE.policy)
    }

    @Test
    fun `given javascript turned off for ultra when hydrated then the policy follows it`() = runTest {
        val repository = InMemoryPreferencesRepository(
            protectionLevel = ProtectionLevel.MAXIMUM,
            ultraJavaScriptEnabled = false,
        )
        val provider = ProtectionPolicyProviderImpl(repository, resolver)

        provider.hydrate()

        assertThat(provider.policy.value.javaScriptEnabled).isFalse()
    }

    @Test
    fun `given ultra when javascript is previewed then nothing is stored or published`() = runTest {
        val repository = InMemoryPreferencesRepository(protectionLevel = ProtectionLevel.MAXIMUM)
        val provider = ProtectionPolicyProviderImpl(repository, resolver)
        provider.hydrate()

        val preview = provider.previewUltraJavaScript(enabled = false)

        assertThat(preview.javaScriptEnabled).isFalse()
        assertThat(provider.policy.value.javaScriptEnabled).isTrue()
        assertThat(repository.ultraJavaScriptEnabled).isTrue()
    }

    @Test
    fun `given ultra when javascript is turned off then it is stored and published`() = runTest {
        val repository = InMemoryPreferencesRepository(protectionLevel = ProtectionLevel.MAXIMUM)
        val provider = ProtectionPolicyProviderImpl(repository, resolver)
        provider.hydrate()

        provider.setUltraJavaScriptEnabled(false, provider.previewUltraJavaScript(false))

        assertThat(repository.ultraJavaScriptEnabled).isFalse()
        assertThat(provider.policy.value.javaScriptEnabled).isFalse()
    }

    @Test
    fun `given a level change through the real provider then it persists and republishes`() = runTest {
        val repository = InMemoryPreferencesRepository()
        val provider = ProtectionPolicyProviderImpl(repository, resolver)
        provider.hydrate()

        val result = setLevelUseCase(provider)(ProtectionLevel.HARDENED)

        assertThat(result).isInstanceOf(Resource.Success::class.java)
        assertThat(repository.protectionLevel).isEqualTo(ProtectionLevel.HARDENED)
        assertThat(provider.policy.value.level).isEqualTo(ProtectionLevel.HARDENED)
    }

    @Test
    fun `given a failing preference write when level changes then the error is reported`() = runTest {
        val repository = InMemoryPreferencesRepository(failWrites = true)
        val provider = ProtectionPolicyProviderImpl(repository, resolver)

        val result = setLevelUseCase(provider)(ProtectionLevel.HARDENED)

        assertThat(result).isInstanceOf(Resource.Error::class.java)
        assertThat(provider.policy.value.level).isEqualTo(ProtectionLevel.default)
    }

    @Test
    fun `given a failing preference read when hydrating then the strictest fallback is used`() = runTest {
        val repository = InMemoryPreferencesRepository(failReads = true)
        val provider = ProtectionPolicyProviderImpl(repository, resolver)

        provider.hydrate()

        // A storage error must degrade toward more protection, never less.
        assertThat(provider.policy.value.cookieBlockingMode).isEqualTo(CookieBlockingMode.STRICT)
    }

    @Test
    fun `given a failing preference read in ultra when hydrating then javascript is off`() = runTest {
        val repository = InMemoryPreferencesRepository(
            protectionLevel = ProtectionLevel.MAXIMUM,
            failReads = true,
        )
        val provider = ProtectionPolicyProviderImpl(repository, resolver)

        provider.hydrate()

        assertThat(provider.policy.value.javaScriptEnabled).isFalse()
    }

    @Test
    fun `given a preference stored during a level change then only the enforced policy is published`() = runTest {
        val repository = InMemoryPreferencesRepository(protectionLevel = ProtectionLevel.HARDENED)
        val provider = ProtectionPolicyProviderImpl(repository, resolver)
        provider.hydrate()

        val accepted = provider.previewPolicy(ProtectionLevel.PRIVATE)
        repository.safeBrowsing = false
        provider.setLevel(accepted)

        assertThat(provider.policy.value).isEqualTo(accepted)
    }

    @Test
    fun `given daily with an unapplied preference when ultra javascript changes then the policy stays`() = runTest {
        val repository = InMemoryPreferencesRepository()
        val provider = ProtectionPolicyProviderImpl(repository, resolver)
        provider.hydrate()
        repository.safeBrowsing = false

        assertThat(provider.previewUltraJavaScript(enabled = false))
            .isEqualTo(provider.policy.value)
    }

    private fun setLevelUseCase(provider: ProtectionPolicyProvider) =
        SetProtectionLevelUseCase(provider, ProtectionPolicyTransition(provider, NoOpEngine()))
}

private class InMemoryPreferencesRepository(
    var protectionLevel: ProtectionLevel = ProtectionLevel.default,
    var ultraJavaScriptEnabled: Boolean = true,
    var safeBrowsing: Boolean = true,
    private val failWrites: Boolean = false,
    private val failReads: Boolean = false,
) : UserPreferencesRepository {

    override suspend fun getSearchEngine(): SearchEngine = SearchEngine.default
    override suspend fun saveSearchEngine(engine: SearchEngine) = Unit

    override suspend fun isAdblockEnabled(): Boolean {
        if (failReads) error("datastore read failed")
        return true
    }

    override suspend fun setAdblockEnabled(enabled: Boolean) = Unit
    override fun observeAdblockEnabled(): Flow<Boolean> = flowOf(true)

    override suspend fun getCookieBlockingMode(): CookieBlockingMode {
        if (failReads) error("datastore read failed")
        return CookieBlockingMode.STANDARD
    }

    override suspend fun setCookieBlockingMode(mode: CookieBlockingMode) = Unit
    override fun observeCookieBlockingMode(): Flow<CookieBlockingMode> =
        flowOf(CookieBlockingMode.STANDARD)

    override suspend fun isSafeBrowsingEnabled(): Boolean = safeBrowsing
    override suspend fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override fun observeSafeBrowsingEnabled(): Flow<Boolean> = flowOf(true)

    var backgroundWipeDelay: BackgroundWipeDelay? = null
    var guideCompleted: Boolean = true

    override suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay? =
        backgroundWipeDelay.takeIf { level == protectionLevel }
    override suspend fun setBackgroundWipeDelay(level: ProtectionLevel, delay: BackgroundWipeDelay?) {
        backgroundWipeDelay = delay
    }

    override suspend fun isGuideCompleted(): Boolean = guideCompleted
    override suspend fun markGuideCompleted() {
        guideCompleted = true
    }

    override suspend fun isUltraJavaScriptEnabled(): Boolean = ultraJavaScriptEnabled
    override suspend fun setUltraJavaScriptEnabled(enabled: Boolean) {
        ultraJavaScriptEnabled = enabled
    }

    override suspend fun getProtectionLevel(): ProtectionLevel = protectionLevel

    override suspend fun setProtectionLevel(level: ProtectionLevel) {
        if (failWrites) error("datastore write failed")
        protectionLevel = level
    }

    override fun observeProtectionLevel(): Flow<ProtectionLevel> = flowOf(protectionLevel)
}

private class NoOpEngine : BrowserEngine {
    override val canGoBack: Boolean = false
    override val pageState: Flow<BrowserTab> = emptyFlow()
    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = MutableStateFlow(null)
    override val isFullScreen: StateFlow<Boolean> = MutableStateFlow(false)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = MutableStateFlow(true)

    override fun initialize() = Unit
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
    override fun applyCookieBlocking(mode: CookieBlockingMode) = Unit
    override fun setAdblockEnabled(enabled: Boolean) = Unit
    override fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) = Unit
    override fun reloadActiveSessions() = Unit
    override fun setTopContentInset(devicePx: Int) = Unit
}
