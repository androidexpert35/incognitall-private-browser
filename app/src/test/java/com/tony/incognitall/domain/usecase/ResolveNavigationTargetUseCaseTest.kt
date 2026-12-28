package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.NavigationTarget
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * Verifies address-bar input resolution for direct URLs and DuckDuckGo searches.
 */
class ResolveNavigationTargetUseCaseTest {

    private val useCase = ResolveNavigationTargetUseCase(
        getSearchEngineUseCase = GetSearchEngineUseCase(FakeResolvePreferencesRepository()),
    )

    @Test
    fun `given https url when resolved then direct url target is returned`() = runBlocking {
        val result = useCase("https://example.com/private")

        assertThat(result).isEqualTo(
            NavigationTarget.Url("https://example.com/private")
        )
    }

    @Test
    fun `given bare domain when resolved then https url target is returned`() = runBlocking {
        val result = useCase("example.com/path")

        assertThat(result).isEqualTo(
            NavigationTarget.Url("https://example.com/path")
        )
    }

    @Test
    fun `given free text query when resolved then duckduckgo search target is returned`() = runBlocking {
        val result = useCase("privacy browser")

        assertThat(result).isEqualTo(
            NavigationTarget.Search(
                query = "privacy browser",
                resolvedUrl = "https://duckduckgo.com/?q=privacy+browser"
            )
        )
    }
}

private class FakeResolvePreferencesRepository : UserPreferencesRepository {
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
