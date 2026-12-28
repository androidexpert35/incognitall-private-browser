package com.tony.incognitall.presentation.viewmodel.settings

import com.google.common.truth.Truth.assertThat
import com.tony.coreui.data.strings.StringResolver
import com.tony.coreui.presentation.navigation.NavigationCommand
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.model.BlocklistUpdateResult
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.BlocklistRepository
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.usecase.ApplyPersistedEngineSettingsUseCase
import com.tony.incognitall.domain.usecase.GetAdblockEnabledUseCase
import com.tony.incognitall.domain.usecase.GetCookieBlockingModeUseCase
import com.tony.incognitall.domain.usecase.GetSafeBrowsingEnabledUseCase
import com.tony.incognitall.domain.usecase.GetSearchEngineUseCase
import com.tony.incognitall.domain.usecase.ObserveProtectionPolicyUseCase
import com.tony.incognitall.domain.usecase.ObserveTextSizeUseCase
import com.tony.incognitall.domain.usecase.PreviewProtectionLevelsUseCase
import com.tony.incognitall.domain.usecase.SaveSearchEngineUseCase
import com.tony.incognitall.domain.usecase.SetAdblockEnabledUseCase
import com.tony.incognitall.domain.usecase.SetCookieBlockingModeUseCase
import com.tony.incognitall.domain.usecase.SetProtectionLevelUseCase
import com.tony.incognitall.domain.usecase.SetSafeBrowsingEnabledUseCase
import com.tony.incognitall.domain.usecase.SetTextSizeUseCase
import com.tony.incognitall.domain.usecase.SetBackgroundWipeDelayUseCase
import com.tony.incognitall.domain.usecase.SetUltraJavaScriptEnabledUseCase
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.testing.FakePageTools
import com.tony.incognitall.testing.FakeTextSizeRepository
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException

/**
 * Verifies what the settings show, change and open.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private lateinit var testDispatcher: TestDispatcher

    @Before
    fun setUp() {
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given stored safe browsing preference when view model starts then state reflects persisted value`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository(safeBrowsingEnabled = false)
        val browserEngine = RecordingSettingsBrowserEngine()

        val viewModel = createViewModel(
            preferencesRepository = preferencesRepository,
            browserEngine = browserEngine,
        )
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.data?.isSafeBrowsingEnabled).isFalse()
    }

    @Test
    fun `given safe browsing enabled when toggled then preference persists and browser engine updates`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository(safeBrowsingEnabled = true)
        val browserEngine = RecordingSettingsBrowserEngine()

        val viewModel = createViewModel(
            preferencesRepository = preferencesRepository,
            browserEngine = browserEngine,
        )
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.SafeBrowsingToggled)
        advanceUntilIdle()

        assertThat(preferencesRepository.safeBrowsingEnabled).isFalse()
        // Safe Browsing reaches the engine inside the resolved policy, like every other setting.
        assertThat(browserEngine.appliedPolicies.last().safeBrowsingEnabled).isFalse()
        assertThat(viewModel.uiState.value.data?.isSafeBrowsingEnabled).isFalse()
    }

    @Test
    fun `given the background wipe when a delay is chosen then it is stored and no page reloads`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository()
        val browserEngine = RecordingSettingsBrowserEngine()
        val viewModel = createViewModel(preferencesRepository, browserEngine)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.BackgroundWipeDelaySelected(BackgroundWipeDelay.NEVER))
        advanceUntilIdle()

        assertThat(preferencesRepository.backgroundWipeDelay).isEqualTo(BackgroundWipeDelay.NEVER)
        assertThat(viewModel.state.backgroundWipePolicy).isEqualTo(BackgroundWipePolicy.Disabled)
        assertThat(browserEngine.reloadCalls).isEqualTo(0)

        viewModel.onEvent(SettingsUiEvent.BackgroundWipeDelaySelected(BackgroundWipeDelay.THIRTY_MINUTES))
        advanceUntilIdle()

        assertThat(viewModel.state.backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.THIRTY_MINUTES.policy)
    }

    @Test
    fun `given a wrong tap when corrected at once then the last choice wins`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository()
        val viewModel = createViewModel(preferencesRepository, RecordingSettingsBrowserEngine())
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.BackgroundWipeDelaySelected(BackgroundWipeDelay.NEVER))
        viewModel.onEvent(SettingsUiEvent.BackgroundWipeDelaySelected(BackgroundWipeDelay.FIVE_MINUTES))
        advanceUntilIdle()

        assertThat(preferencesRepository.backgroundWipeDelay)
            .isEqualTo(BackgroundWipeDelay.FIVE_MINUTES)
        assertThat(viewModel.state.backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.FIVE_MINUTES.policy)
    }

    @Test
    fun `given ultra when a wipe delay is chosen then it is stored and applied`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository()
        val viewModel = createViewModel(
            preferencesRepository = preferencesRepository,
            policyProvider = FakeProtectionPolicyProvider(
                initialLevel = ProtectionLevel.MAXIMUM,
                repository = preferencesRepository,
            ),
        )
        advanceUntilIdle()
        assertThat(viewModel.state.backgroundWipePolicy).isEqualTo(BackgroundWipePolicy.Immediate)

        viewModel.onEvent(
            SettingsUiEvent.BackgroundWipeDelaySelected(BackgroundWipeDelay.FIVE_MINUTES),
        )
        advanceUntilIdle()

        assertThat(preferencesRepository.backgroundWipeDelay)
            .isEqualTo(BackgroundWipeDelay.FIVE_MINUTES)
        assertThat(viewModel.state.backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.FIVE_MINUTES.policy)
    }

    @Test
    fun `given an engine is selected then the selection is shown and persisted`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository()
        val viewModel = createViewModel(preferencesRepository)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.SearchEngineSelected(SearchEngine.Startpage))
        advanceUntilIdle()

        assertThat(preferencesRepository.getSearchEngine()).isEqualTo(SearchEngine.Startpage)
        assertThat(viewModel.state.selectedSearchEngine).isEqualTo(SearchEngine.Startpage)
    }

    @Test
    fun `given a level is previewed then nothing is applied until confirmed`() = runTest {
        val browserEngine = RecordingSettingsBrowserEngine()
        val viewModel = createViewModel(browserEngine = browserEngine)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.ProtectionLevelSelected(ProtectionLevel.HARDENED))
        advanceUntilIdle()

        assertThat(viewModel.state.shownProtectionLevel).isEqualTo(ProtectionLevel.HARDENED)
        assertThat(viewModel.state.protectionLevel).isEqualTo(ProtectionLevel.PRIVATE)
        assertThat(browserEngine.appliedPolicies).isEmpty()

        viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed)
        advanceUntilIdle()

        assertThat(viewModel.state.protectionLevel).isEqualTo(ProtectionLevel.HARDENED)
        assertThat(viewModel.state.previewedProtectionLevel).isNull()
        assertThat(viewModel.state.isAdblockLocked).isTrue()
        assertThat(viewModel.state.isCookieBlockingLocked).isTrue()
        assertThat(browserEngine.appliedPolicies.last().level).isEqualTo(ProtectionLevel.HARDENED)
    }

    @Test
    fun `given a previewed level is dismissed then the level in use stays`() = runTest {
        val browserEngine = RecordingSettingsBrowserEngine()
        val viewModel = createViewModel(browserEngine = browserEngine)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.ProtectionLevelSelected(ProtectionLevel.MAXIMUM))
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeDismissed)
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed)
        advanceUntilIdle()

        assertThat(viewModel.state.shownProtectionLevel).isEqualTo(ProtectionLevel.PRIVATE)
        assertThat(browserEngine.appliedPolicies).isEmpty()
    }

    @Test
    fun `given the engine refuses a level then the previous level is selected again`() = runTest {
        val browserEngine = RecordingSettingsBrowserEngine()
        val viewModel = createViewModel(browserEngine = browserEngine)
        advanceUntilIdle()
        browserEngine.refusedLevel = ProtectionLevel.HARDENED

        viewModel.onEvent(SettingsUiEvent.ProtectionLevelSelected(ProtectionLevel.HARDENED))
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed)
        advanceUntilIdle()

        assertThat(viewModel.state.shownProtectionLevel).isEqualTo(ProtectionLevel.PRIVATE)
        assertThat(viewModel.state.isApplyingProtectionLevel).isFalse()
        assertThat(viewModel.state.isAdblockLocked).isFalse()
    }

    @Test
    fun `given a locked level when locked topics are changed then nothing happens`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository()
        val viewModel = createViewModel(preferencesRepository)
        advanceUntilIdle()
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelSelected(ProtectionLevel.HARDENED))
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.AdblockToggled)
        viewModel.onEvent(SettingsUiEvent.CookieBlockingModeSelected(CookieBlockingMode.DISABLED))
        advanceUntilIdle()

        assertThat(viewModel.state.isAdblockEnabled).isTrue()
        assertThat(viewModel.state.cookieBlockingMode).isEqualTo(CookieBlockingMode.STRICT)
        assertThat(preferencesRepository.isAdblockEnabled()).isTrue()
        assertThat(preferencesRepository.getCookieBlockingMode())
            .isEqualTo(CookieBlockingMode.default)
    }

    @Test
    fun `given each level then the preview lists what that level would enforce`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val previews = viewModel.state.levelPreviews

        assertThat(previews.getValue(ProtectionLevel.PRIVATE).webRtcEnabled).isTrue()
        assertThat(previews.getValue(ProtectionLevel.HARDENED).webRtcEnabled).isFalse()
        assertThat(previews.getValue(ProtectionLevel.MAXIMUM).maxTabs).isEqualTo(1)
    }

    @Test
    fun `given Ultra is not in use when JavaScript is switched then the choice is only stored`() =
        runTest {
            val preferencesRepository = FakeSettingsPreferencesRepository()
            val viewModel = createViewModel(preferencesRepository)
            advanceUntilIdle()

            viewModel.onEvent(SettingsUiEvent.JavaScriptToggled)
            advanceUntilIdle()

            assertThat(viewModel.state.pendingJavaScriptEnabled).isNull()
            assertThat(preferencesRepository.isUltraJavaScriptEnabled()).isFalse()
            assertThat(viewModel.state.isUltraJavaScriptEnabled).isFalse()
        }

    @Test
    fun `given Ultra is in use when JavaScript is switched then it is confirmed first`() = runTest {
        val preferencesRepository = FakeSettingsPreferencesRepository()
        val viewModel = createViewModel(preferencesRepository)
        advanceUntilIdle()
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelSelected(ProtectionLevel.MAXIMUM))
        viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.JavaScriptToggled)
        viewModel.onEvent(SettingsUiEvent.JavaScriptChangeDismissed)
        advanceUntilIdle()
        assertThat(preferencesRepository.isUltraJavaScriptEnabled()).isTrue()

        viewModel.onEvent(SettingsUiEvent.JavaScriptToggled)
        viewModel.onEvent(SettingsUiEvent.JavaScriptChangeConfirmed)
        advanceUntilIdle()

        assertThat(preferencesRepository.isUltraJavaScriptEnabled()).isFalse()
        assertThat(viewModel.state.isUltraJavaScriptEnabled).isFalse()
    }

    @Test
    fun `given a text size is selected then it reaches pages and the screen`() = runTest {
        val pageTools = FakePageTools()
        val viewModel = createViewModel(pageTools = pageTools)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.TextSizeSelected(130))
        advanceUntilIdle()

        assertThat(pageTools.calls).containsExactly("text 130")
        assertThat(viewModel.state.textSizePercent).isEqualTo(130)
    }

    @Test
    fun `given a page is requested then its route is opened`() = runTest {
        val navigationManager = FakeNavigationManager()
        val viewModel = createViewModel(navigationManager = navigationManager)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.PageRequested(SettingsPage.COOKIES))
        advanceUntilIdle()

        assertThat(navigationManager.routes)
            .containsExactly(SettingsPage.COOKIES.route.createRoute())
    }

    @Test
    fun `given back is requested then the page is left`() = runTest {
        val navigationManager = FakeNavigationManager()
        val viewModel = createViewModel(navigationManager = navigationManager)
        advanceUntilIdle()

        viewModel.onEvent(SettingsUiEvent.NavigateBack)
        advanceUntilIdle()

        assertThat(navigationManager.backCount).isEqualTo(1)
    }

    @Test
    fun `given storing the lists throws then the update ends and can be retried`() = runTest {
        val blocklists = FakeSettingsBlocklistRepository()
        val viewModel = createViewModel(blocklistRepository = blocklists)
        advanceUntilIdle()
        blocklists.failure = IOException("disk full")

        viewModel.onEvent(SettingsUiEvent.UpdateListsRequested)
        advanceUntilIdle()

        assertThat(viewModel.state.isUpdatingLists).isFalse()
        assertThat(viewModel.state.listsStatus).isNotNull()
    }

    @Test
    fun `given a setting cannot be saved then the stored value comes back and it is said`() =
        runTest {
            val preferencesRepository = FakeSettingsPreferencesRepository()
            val viewModel = createViewModel(preferencesRepository)
            advanceUntilIdle()
            preferencesRepository.canSave = false

            viewModel.onEvent(SettingsUiEvent.SafeBrowsingToggled)
            advanceUntilIdle()

            assertThat(viewModel.state.isSafeBrowsingEnabled).isTrue()
            assertThat(viewModel.state.failureMessage).isNotNull()

            viewModel.onEvent(SettingsUiEvent.FailureShown)
            assertThat(viewModel.state.failureMessage).isNull()
        }

    @Test
    fun `given the engine refuses a JavaScript change then the choice stays and it is said`() =
        runTest {
            val browserEngine = RecordingSettingsBrowserEngine()
            val viewModel = createViewModel(browserEngine = browserEngine)
            advanceUntilIdle()
            viewModel.onEvent(SettingsUiEvent.ProtectionLevelSelected(ProtectionLevel.MAXIMUM))
            viewModel.onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed)
            advanceUntilIdle()
            browserEngine.refusedLevel = ProtectionLevel.MAXIMUM

            viewModel.onEvent(SettingsUiEvent.JavaScriptToggled)
            viewModel.onEvent(SettingsUiEvent.JavaScriptChangeConfirmed)
            advanceUntilIdle()

            assertThat(viewModel.state.isUltraJavaScriptEnabled).isTrue()
            assertThat(viewModel.state.isApplyingProtectionLevel).isFalse()
            assertThat(viewModel.state.failureMessage).isNotNull()
        }

    private val SettingsViewModel.state: SettingsUiState
        get() = checkNotNull(uiState.value.data)

    private fun createViewModel(
        preferencesRepository: FakeSettingsPreferencesRepository =
            FakeSettingsPreferencesRepository(),
        browserEngine: RecordingSettingsBrowserEngine = RecordingSettingsBrowserEngine(),
        pageTools: FakePageTools = FakePageTools(),
        blocklistRepository: FakeSettingsBlocklistRepository = FakeSettingsBlocklistRepository(),
        navigationManager: FakeNavigationManager = FakeNavigationManager(),
        policyProvider: FakeProtectionPolicyProvider =
            FakeProtectionPolicyProvider(repository = preferencesRepository),
    ): SettingsViewModel {
        val policyTransition = ProtectionPolicyTransition(policyProvider, browserEngine)
        val textSizeRepository = FakeTextSizeRepository()
        return SettingsViewModel(
            getSearchEngineUseCase = GetSearchEngineUseCase(preferencesRepository),
            saveSearchEngineUseCase = SaveSearchEngineUseCase(preferencesRepository),
            blocklistRepository = blocklistRepository,
            browserEngine = browserEngine,
            getAdblockEnabledUseCase = GetAdblockEnabledUseCase(preferencesRepository),
            setAdblockEnabledUseCase = SetAdblockEnabledUseCase(preferencesRepository),
            getCookieBlockingModeUseCase = GetCookieBlockingModeUseCase(preferencesRepository),
            setCookieBlockingModeUseCase = SetCookieBlockingModeUseCase(preferencesRepository),
            getSafeBrowsingEnabledUseCase = GetSafeBrowsingEnabledUseCase(preferencesRepository),
            setSafeBrowsingEnabledUseCase = SetSafeBrowsingEnabledUseCase(preferencesRepository),
            observeProtectionPolicyUseCase = ObserveProtectionPolicyUseCase(policyProvider),
            setProtectionLevelUseCase = SetProtectionLevelUseCase(policyProvider, policyTransition),
            applyPersistedEngineSettingsUseCase = ApplyPersistedEngineSettingsUseCase(policyTransition),
            previewProtectionLevelsUseCase = PreviewProtectionLevelsUseCase(policyProvider),
            setBackgroundWipeDelayUseCase = SetBackgroundWipeDelayUseCase(
                preferencesRepository,
                policyTransition,
            ),
            setUltraJavaScriptEnabledUseCase = SetUltraJavaScriptEnabledUseCase(
                policyProvider,
                policyTransition,
            ),
            observeTextSizeUseCase = ObserveTextSizeUseCase(textSizeRepository),
            setTextSizeUseCase = SetTextSizeUseCase(textSizeRepository, pageTools),
            navigationManager = navigationManager,
            stringResolver = FakeSettingsStringResolver(),
        )
    }
}

internal class FakeSettingsPreferencesRepository(
    private var searchEngine: SearchEngine = SearchEngine.default,
    private var adblockEnabled: Boolean = true,
    private var cookieBlockingMode: CookieBlockingMode = CookieBlockingMode.default,
    var safeBrowsingEnabled: Boolean = true,
) : com.tony.incognitall.domain.repository.UserPreferencesRepository {

    override suspend fun getSearchEngine(): SearchEngine = searchEngine

    override suspend fun saveSearchEngine(engine: SearchEngine) {
        searchEngine = engine
    }

    override suspend fun isAdblockEnabled(): Boolean = adblockEnabled

    override suspend fun setAdblockEnabled(enabled: Boolean) {
        adblockEnabled = enabled
    }

    override fun observeAdblockEnabled(): Flow<Boolean> = emptyFlow()

    override suspend fun getCookieBlockingMode(): CookieBlockingMode = cookieBlockingMode

    override suspend fun setCookieBlockingMode(mode: CookieBlockingMode) {
        cookieBlockingMode = mode
    }

    override fun observeCookieBlockingMode(): Flow<CookieBlockingMode> = emptyFlow()

    override suspend fun isSafeBrowsingEnabled(): Boolean = safeBrowsingEnabled

    private var ultraJavaScriptEnabled = true

    var backgroundWipeDelay: BackgroundWipeDelay? = null
    var guideCompleted: Boolean = true

    override suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay? = backgroundWipeDelay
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

    var canSave = true

    override suspend fun setSafeBrowsingEnabled(enabled: Boolean) {
        if (!canSave) throw IOException("disk full")
        safeBrowsingEnabled = enabled
    }

    override fun observeSafeBrowsingEnabled(): Flow<Boolean> = emptyFlow()

    var storedLevel: ProtectionLevel = ProtectionLevel.default

    override suspend fun getProtectionLevel(): ProtectionLevel = storedLevel
    override suspend fun setProtectionLevel(level: ProtectionLevel) = Unit
    override fun observeProtectionLevel(): Flow<ProtectionLevel> = flowOf(ProtectionLevel.default)
}

private class RecordingSettingsBrowserEngine : BrowserEngine {
    override val canGoBack: Boolean = false
    override val pageState: Flow<BrowserTab> = emptyFlow()
    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = MutableStateFlow(null)
    override val isFullScreen: StateFlow<Boolean> = MutableStateFlow(false)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = MutableStateFlow(true)

    val safeBrowsingEnabledValues = mutableListOf<Boolean>()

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

    override fun setSafeBrowsingEnabled(enabled: Boolean) {
        safeBrowsingEnabledValues += enabled
    }

    val appliedPolicies = mutableListOf<ProtectionPolicy>()
    var refusedLevel: ProtectionLevel? = null
    var reloadCalls: Int = 0

    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) {
        check(policy.level != refusedLevel) { "refused" }
        appliedPolicies += policy
    }

    override fun reloadActiveSessions() {
        reloadCalls++
    }
    override fun setTopContentInset(devicePx: Int) = Unit
}

private class FakeSettingsBlocklistRepository : BlocklistRepository {
    override suspend fun getStartupRefreshRequirement(): BlocklistStartupRequirement =
        BlocklistStartupRequirement.UpToDate

    var failure: Exception? = null

    override suspend fun downloadAndSave(): BlocklistUpdateResult {
        failure?.let { throw it }
        return BlocklistUpdateResult.AlreadyUpToDate
    }

    override suspend fun loadFromDisk(): List<String> = emptyList()

    override suspend fun checkForUpdates(): BlocklistUpdateResult = BlocklistUpdateResult.AlreadyUpToDate

    override fun refreshForStartup() = emptyFlow<BlocklistRefreshState>()

    override fun reloadRuntime() = Unit

    override fun isReady(): Boolean = true

    override fun getMetadata(): List<BlocklistMeta> = emptyList()

    override fun observeMetadata(): Flow<List<BlocklistMeta>> = emptyFlow()
}

internal class FakeNavigationManager : NavigationManager {
    override val navigationCommands: SharedFlow<NavigationCommand> = MutableSharedFlow()
    override val currentRoute: StateFlow<String?> = MutableStateFlow(null)

    val routes = mutableListOf<String>()
    var backCount = 0

    override fun navigate(route: String, options: com.tony.coreui.presentation.navigation.NavigationOptions) {
        routes += route
    }

    override fun navigateUp() {
        backCount++
    }

    override fun popBackStack(route: String?, inclusive: Boolean) = Unit

    override fun navigateAndClearBackStack(route: String, popUpToRoute: String?, inclusive: Boolean) = Unit

    override fun onRouteChanged(route: String?) = Unit
}

internal class FakeSettingsStringResolver : StringResolver {
    override fun get(id: Int, vararg formatArgs: Any): String = "string-$id"

    override fun getPlural(id: Int, quantity: Int, vararg formatArgs: Any): String = "plural-$id-$quantity"
}
