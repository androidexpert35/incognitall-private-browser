package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.BrowserEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * Verifies that navigation requests are forwarded to the browser engine as absolute URLs.
 */
class NavigateUseCaseTest {

    @Test
    fun `given free text input when invoked then browser navigates to duckduckgo search url`(): Unit = runBlocking {
        val browserEngine = RecordingBrowserEngine(isFullScreen = MutableStateFlow(false))
        val preferencesRepository = FakeNavigatePreferencesRepository()

        NavigateUseCase(
            resolveNavigationTargetUseCase = ResolveNavigationTargetUseCase(
                getSearchEngineUseCase = GetSearchEngineUseCase(preferencesRepository),
            ),
            browserEngine = browserEngine
        ).invoke("stealth mode")

        assertThat(browserEngine.navigatedUrls).containsExactly(
            "https://duckduckgo.com/?q=stealth+mode"
        )
    }
}

private class RecordingBrowserEngine(override val isFullScreen: StateFlow<Boolean>) : BrowserEngine {
    override var canGoBack: Boolean = false
    val navigatedUrls = mutableListOf<String>()

    override val pageState: Flow<BrowserTab> = emptyFlow()
    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = MutableStateFlow(null)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = MutableStateFlow(true)
    override fun exitFullScreen() {
        TODO("Not yet implemented")
    }

    override fun initialize() = Unit

    override fun navigate(url: String) {
        navigatedUrls += url
    }

    override fun goBack() = Unit

    override fun goForward() = Unit

    override fun reload() = Unit

    override fun stopLoading() = Unit

    override suspend fun closeSessions() = Unit

    override suspend fun clearBrowsingData() = Unit

    override suspend fun shutdown() = Unit

    override fun clearContextMenuTarget() = Unit

    override fun applyCookieBlocking(mode: CookieBlockingMode) = Unit

    override fun setAdblockEnabled(enabled: Boolean) = Unit

    override fun setSafeBrowsingEnabled(enabled: Boolean) = Unit

    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) = Unit
    override fun reloadActiveSessions() = Unit
    override fun setTopContentInset(devicePx: Int) = Unit
}

private class FakeNavigatePreferencesRepository : com.tony.incognitall.domain.repository.UserPreferencesRepository {
    override suspend fun getSearchEngine(): SearchEngine = SearchEngine.default

    override suspend fun saveSearchEngine(engine: SearchEngine) = Unit

    override suspend fun isAdblockEnabled(): Boolean = true

    override suspend fun setAdblockEnabled(enabled: Boolean) = Unit

    override fun observeAdblockEnabled(): Flow<Boolean> = emptyFlow()

    override suspend fun getCookieBlockingMode(): CookieBlockingMode = CookieBlockingMode.default

    override suspend fun setCookieBlockingMode(mode: CookieBlockingMode) = Unit

    override fun observeCookieBlockingMode(): Flow<CookieBlockingMode> = emptyFlow()

    override suspend fun isSafeBrowsingEnabled(): Boolean = true

    override suspend fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override suspend fun isUltraJavaScriptEnabled(): Boolean = true
    override suspend fun setUltraJavaScriptEnabled(enabled: Boolean) = Unit
    override suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay? = null
    override suspend fun setBackgroundWipeDelay(level: ProtectionLevel, delay: BackgroundWipeDelay?) = Unit
    override suspend fun isGuideCompleted(): Boolean = true
    override suspend fun markGuideCompleted() = Unit

    override fun observeSafeBrowsingEnabled(): Flow<Boolean> = emptyFlow()

    override suspend fun getProtectionLevel(): ProtectionLevel = ProtectionLevel.default
    override suspend fun setProtectionLevel(level: ProtectionLevel) = Unit
    override fun observeProtectionLevel(): Flow<ProtectionLevel> = flowOf(ProtectionLevel.default)
}
