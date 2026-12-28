package com.tony.incognitall.presentation.viewmodel.browser

import android.content.ContextWrapper
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.coreui.data.strings.StringResolver
import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.presentation.error.UiErrorCode
import com.tony.coreui.presentation.navigation.NavigationCommand
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.incognitall.R
import com.tony.incognitall.presentation.navigation.AppRoutes
import com.tony.incognitall.presentation.navigation.PRIVACY_POLICY_URL
import com.tony.incognitall.data.blocklist.AdblockEngine
import com.tony.incognitall.data.browser.BrowserPromptQueue
import com.tony.incognitall.data.browser.GeckoProfileWiper
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BlocklistFailureReason
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.model.BlocklistUpdateResult
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.domain.model.FindInPageResult
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import com.tony.incognitall.domain.model.TabEvent
import com.tony.incognitall.domain.model.TabManagerState
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.domain.repository.BlocklistRepository
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.ClipboardController
import com.tony.incognitall.domain.repository.FavouritesRepository
import com.tony.incognitall.domain.repository.ProcessController
import com.tony.incognitall.domain.repository.TabRepository
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import com.tony.incognitall.domain.security.SecureBytes
import com.tony.incognitall.domain.security.SessionKeyManager
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.domain.usecase.ApplyPersistedEngineSettingsUseCase
import com.tony.incognitall.domain.usecase.GetBlocklistStartupRequirementUseCase
import com.tony.incognitall.domain.usecase.GetSearchEngineUseCase
import com.tony.incognitall.domain.usecase.LoadBlocklistsFromDiskUseCase
import com.tony.incognitall.domain.usecase.NavigateUseCase
import com.tony.incognitall.domain.usecase.ObserveProtectionPolicyUseCase
import com.tony.incognitall.domain.usecase.ObserveTextSizeUseCase
import com.tony.incognitall.domain.usecase.PanicCloseUseCase
import com.tony.incognitall.domain.usecase.RefreshBlocklistsForStartupUseCase
import com.tony.incognitall.domain.usecase.ResolveNavigationTargetUseCase
import com.tony.incognitall.domain.usecase.RestoreTextSizeUseCase
import com.tony.incognitall.domain.usecase.SetTextSizeUseCase
import com.tony.incognitall.domain.usecase.StartSessionUseCase
import com.tony.incognitall.testing.FakePageTools
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import com.tony.incognitall.testing.FakeTextSizeRepository
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Verifies browser startup behavior and key browser-screen actions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModelTest {

    private val testDispatcher: TestDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given fresh blocklists when view model starts then session starts immediately`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = FakeBrowserBlocklistRepository(
            startupRequirement = BlocklistStartupRequirement.UpToDate,
        )

        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value.data

        assertThat(blocklistRepository.loadFromDiskCalls).isEqualTo(1)
        assertThat(browserEngine.initializeCalls).isEqualTo(1)
        assertThat(browserEngine.navigatedUrls).isEmpty()
        assertThat(state?.sessionActive).isTrue()
        assertThat(state?.isInitializing).isFalse()
    }

    @Test
    fun `given stale persisted lists when view model starts then overlay is skippable until refresh finishes`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = FakeBrowserBlocklistRepository(
            startupRequirement = BlocklistStartupRequirement.RefreshRecommended,
            startupRefreshFlow = flow {
                emit(
                    BlocklistRefreshState.Downloading(
                        listKey = "easylist",
                        currentListIndex = 1,
                        totalLists = 4,
                        progressPercent = 25,
                    )
                )
                awaitCancellation()
            },
        )

        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value.data

        assertThat(blocklistRepository.loadFromDiskCalls).isEqualTo(1)
        assertThat(blocklistRepository.refreshForStartupCalls).isEqualTo(1)
        assertThat(browserEngine.initializeCalls).isEqualTo(0)
        assertThat(state?.isInitializing).isTrue()
        assertThat(state?.canSkipInitialization).isTrue()
        assertThat(state?.initializingProgress).isEqualTo(25)
        assertThat(state?.initializingListName).isEqualTo("string-${R.string.blocklist_name_easylist}")
    }

    @Test
    fun `given skippable startup refresh when skipped then session starts from cached lists`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = FakeBrowserBlocklistRepository(
            startupRequirement = BlocklistStartupRequirement.RefreshRecommended,
            startupRefreshFlow = flow {
                emit(
                    BlocklistRefreshState.Downloading(
                        listKey = "easylist",
                        currentListIndex = 1,
                        totalLists = 4,
                        progressPercent = 25,
                    )
                )
                awaitCancellation()
            },
        )

        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        advanceUntilIdle()

        viewModel.onEvent(BrowserIntent.SkipBlocklistRefresh)
        advanceUntilIdle()

        val state = viewModel.uiState.value.data

        assertThat(browserEngine.initializeCalls).isEqualTo(1)
        assertThat(state?.sessionActive).isTrue()
        assertThat(state?.isInitializing).isFalse()
        assertThat(state?.canSkipInitialization).isFalse()
    }

    @Test
    fun `given optional startup refresh failure when view model starts then browser still opens home`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = FakeBrowserBlocklistRepository(
            startupRequirement = BlocklistStartupRequirement.RefreshRecommended,
            startupRefreshFlow = flow {
                emit(BlocklistRefreshState.Failed(BlocklistFailureReason.DOWNLOAD_FAILED))
            },
        )

        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value.data

        assertThat(browserEngine.initializeCalls).isEqualTo(1)
        assertThat(browserEngine.navigatedUrls).isEmpty()
        assertThat(state?.sessionActive).isTrue()
        assertThat(state?.isInitializing).isFalse()
    }

    @Test
    fun `given required startup refresh when view model starts then overlay blocks skipping`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = FakeBrowserBlocklistRepository(
            startupRequirement = BlocklistStartupRequirement.RefreshRequired,
            startupRefreshFlow = flow {
                emit(
                    BlocklistRefreshState.Downloading(
                        listKey = "easylist",
                        currentListIndex = 1,
                        totalLists = 4,
                        progressPercent = 25,
                    )
                )
                awaitCancellation()
            },
        )

        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        advanceUntilIdle()

        viewModel.onEvent(BrowserIntent.SkipBlocklistRefresh)
        advanceUntilIdle()

        val state = viewModel.uiState.value.data

        assertThat(browserEngine.initializeCalls).isEqualTo(0)
        assertThat(state?.isInitializing).isTrue()
        assertThat(state?.canSkipInitialization).isFalse()
    }

    @Test
    fun `given required startup refresh failure when view model starts then browser waits and offers retry`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = requiredListsRepository { false },
        )
        runCurrent()

        val state = viewModel.uiState.value.data

        assertThat(browserEngine.initializeCalls).isEqualTo(0)
        assertThat(state?.sessionActive).isFalse()
        assertThat(state?.isInitializing).isTrue()
        assertThat(state?.canRetryInitialization).isTrue()
        assertThat(state?.canSkipInitialization).isFalse()

        // The retry loop never ends while offline, and runTest waits for all pending work.
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given required refresh failed when connection returns then session starts without user action`() = runTest {
        var isOnline = false
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = requiredListsRepository { isOnline }
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        advanceTimeBy(6.seconds)
        assertThat(blocklistRepository.refreshForStartupCalls).isEqualTo(2)
        assertThat(browserEngine.initializeCalls).isEqualTo(0)

        isOnline = true
        advanceUntilIdle()

        val state = viewModel.uiState.value.data
        assertThat(blocklistRepository.refreshForStartupCalls).isEqualTo(3)
        assertThat(browserEngine.initializeCalls).isEqualTo(1)
        assertThat(browserEngine.navigatedUrls).isEmpty()
        assertThat(state?.sessionActive).isTrue()
        assertThat(state?.isInitializing).isFalse()
        assertThat(state?.canRetryInitialization).isFalse()
    }

    @Test
    fun `given required refresh failed when user retries then refresh runs at once and only once`() = runTest {
        var isOnline = false
        val browserEngine = RecordingBrowserEngine()
        val blocklistRepository = requiredListsRepository { isOnline }
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            blocklistRepository = blocklistRepository,
        )
        runCurrent()

        isOnline = true
        viewModel.onEvent(BrowserIntent.RetryBlocklistRefresh)
        runCurrent()
        assertThat(blocklistRepository.refreshForStartupCalls).isEqualTo(2)
        assertThat(viewModel.uiState.value.data?.sessionActive).isTrue()

        // The automatic attempt that was waiting must not run after the manual one.
        advanceUntilIdle()
        assertThat(blocklistRepository.refreshForStartupCalls).isEqualTo(2)
        assertThat(browserEngine.initializeCalls).isEqualTo(1)
    }

    @Test
    fun `given session startup is pending when new tab requested then tab creation is rejected`() = runTest {
        val tabRepository = FakeTabRepository()
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            tabRepository = tabRepository,
        )

        viewModel.onNewTab()

        assertThat(tabRepository.addTabCalls).isEqualTo(0)
    }

    @Test
    fun `given fullscreen active when exit fullscreen intent handled then browser engine exits fullscreen`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val viewModel = createBrowserViewModel(browserEngine = browserEngine)
        advanceUntilIdle()

        viewModel.onEvent(BrowserIntent.ExitFullScreen)

        assertThat(browserEngine.exitFullScreenCalls).isEqualTo(1)
    }

    @Test
    fun `given address being edited when user goes elsewhere then editing ends`() = runTest {
        val viewModel = createBrowserViewModel(browserEngine = RecordingBrowserEngine())
        advanceUntilIdle()
        val exits = mapOf<String, () -> Unit>(
            "back" to { viewModel.onEvent(BrowserIntent.GoBack) },
            "forward" to { viewModel.onEvent(BrowserIntent.GoForward) },
            "reload" to { viewModel.onEvent(BrowserIntent.Reload) },
            "protection" to { viewModel.onEvent(BrowserIntent.OpenProtectionPanel) },
            "tabs" to { viewModel.onShowTabSwitcher() },
            "settings" to { viewModel.onNavigateToSettings() },
        )

        for ((name, leave) in exits) {
            viewModel.onEvent(BrowserIntent.AddressBarFocusChanged(true))
            viewModel.onEvent(BrowserIntent.AddressBarTextChanged("draft"))
            leave()
            val state = viewModel.uiState.value.data
            assertWithMessage(name).that(state?.isAddressBarFocused).isFalse()
            assertWithMessage(name).that(state?.addressBarText).isEqualTo(state?.url)
        }
    }

    @Test
    fun `given tab switcher search query when updated then visible tabs are filtered`() = runTest {
        val tabRepository = FakeTabRepository(
            initialState = TabManagerState(
                tabs = listOf(
                    browserTab(title = "DuckDuckGo", url = "https://duckduckgo.com"),
                    browserTab(title = "Brave Search", url = "https://search.brave.com"),
                ),
                activeTabId = null,
            ),
        )
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            tabRepository = tabRepository,
        )
        advanceUntilIdle()

        viewModel.onTabSwitcherSearchChanged("brave")

        val uiModel = viewModel.uiState.value.data?.tabSwitcherUiModel
        assertThat(uiModel?.searchQuery).isEqualTo("brave")
        assertThat(uiModel?.filteredTabsCount).isEqualTo(1)
        assertThat(uiModel?.visibleTabs?.single()?.title).isEqualTo("Brave Search")
    }

    @Test
    fun `given page prompt when the user answers then the answer is delivered and the prompt closes`() = runTest {
        val promptQueue = BrowserPromptQueue()
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            promptQueue = promptQueue,
        )
        val responses = mutableListOf<BrowserPromptResponse>()
        val promptId = promptQueue.enqueue({ BrowserPrompt.LeavePage(it) }) { responses += it }
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.activePrompt)
            .isEqualTo(BrowserPrompt.LeavePage(promptId))

        viewModel.onEvent(BrowserIntent.PromptAnswered(promptId, BrowserPromptResponse.Accepted))
        advanceUntilIdle()

        assertThat(responses).containsExactly(BrowserPromptResponse.Accepted)
        assertThat(viewModel.uiState.value.data?.activePrompt).isNull()
    }

    private fun requiredListsRepository(isOnline: () -> Boolean) = FakeBrowserBlocklistRepository(
        startupRequirement = BlocklistStartupRequirement.RefreshRequired,
        startupRefreshFlow = flow {
            emit(BlocklistRefreshState.Checking)
            emit(
                if (isOnline()) {
                    BlocklistRefreshState.Completed(BlocklistUpdateResult.AlreadyUpToDate)
                } else {
                    BlocklistRefreshState.Failed(BlocklistFailureReason.DOWNLOAD_FAILED)
                }
            )
        },
    )

    @Test
    fun `given any level and preferences when observed then shield reflects the policy`() = runTest {
        for (level in ProtectionLevel.entries) {
            for (adblock in listOf(true, false)) {
                for (cookies in CookieBlockingMode.entries) {
                    for (safeBrowsing in listOf(true, false)) {
                        val provider = FakeProtectionPolicyProvider(
                            initialLevel = level,
                            preferences = UserProtectionPreferences(
                                adblockEnabled = adblock,
                                cookieBlockingMode = cookies,
                                safeBrowsingEnabled = safeBrowsing,
                                ultraJavaScriptEnabled = true,
                                backgroundWipeDelay = null,
                            ),
                        )
                        val viewModel = createBrowserViewModel(
                            browserEngine = RecordingBrowserEngine(),
                            policyProvider = provider,
                        )
                        advanceUntilIdle()

                        // Above Daily the level forces ad blocking and strict cookies.
                        val isDaily = level == ProtectionLevel.PRIVATE
                        val reduced = !safeBrowsing || isDaily &&
                            (!adblock || cookies == CookieBlockingMode.DISABLED)
                        val expected = if (reduced) {
                            BrowserProtectionState.WARNING
                        } else {
                            BrowserProtectionState.ACTIVE
                        }
                        val state = viewModel.uiState.value.data
                        assertWithMessage("$level $adblock $cookies $safeBrowsing")
                            .that(state?.protectionState)
                            .isEqualTo(expected)
                        assertThat(state?.protectionPolicy).isEqualTo(provider.policy.value)
                        viewModel.viewModelScope.cancel()
                    }
                }
            }
        }
    }

    @Test
    fun `given a page when a new tab is opened then a blank tab shows and nothing loads`() = runTest {
        for (level in ProtectionLevel.entries) {
            val browserEngine = RecordingBrowserEngine()
            val tabRepository = FakeTabRepository(
                TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
            )
            val viewModel = createBrowserViewModel(
                browserEngine = browserEngine,
                tabRepository = tabRepository,
                protectionLevel = level,
            )
            advanceUntilIdle()
            browserEngine.pageStates.emit(
                requireNotNull(tabRepository.activeTab)
                    .copy(url = "https://example.org", title = "Example"),
            )
            advanceUntilIdle()
            val pageTabId = tabRepository.activeTab?.id

            viewModel.onNewTab()
            advanceUntilIdle()

            val state = viewModel.uiState.value.data
            assertWithMessage("$level").that(state?.url).isEmpty()
            assertThat(state?.title).isEmpty()
            assertThat(state?.addressBarText).isEmpty()
            assertThat(state?.canGoBack).isFalse()
            assertThat(tabRepository.activeTab?.id).isNotEqualTo(pageTabId)
            // Ultra keeps one tab, so its new tab replaces the page.
            val expectedTabs = if (level == ProtectionLevel.MAXIMUM) 1 else 2
            assertThat(tabRepository.getState().value.tabCount).isEqualTo(expectedTabs)
            assertThat(browserEngine.navigatedUrls).isEmpty()
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `given a late report from another tab when collected then the visible page is unchanged`() =
        runTest {
            val browserEngine = RecordingBrowserEngine()
            val tabRepository = FakeTabRepository(
                TabManagerState(tabs = listOf(browserTab(), browserTab()), activeTabId = null),
            )
            val viewModel = createBrowserViewModel(
                browserEngine = browserEngine,
                tabRepository = tabRepository,
            )
            advanceUntilIdle()
            val (visible, left) = tabRepository.getState().value.tabs
            browserEngine.pageStates.emit(visible.copy(url = "https://visible.example"))
            browserEngine.pageStates.emit(left.copy(url = "https://left.example"))
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.data?.url).isEqualTo("https://visible.example")
            assertThat(tabRepository.getState().value.tabs.map { it.url })
                .containsExactly("https://visible.example", "https://left.example").inOrder()
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `given the last tab when closed then a blank tab replaces it and nothing loads`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val tabRepository = FakeTabRepository(
            TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
        )
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            tabRepository = tabRepository,
        )
        advanceUntilIdle()
        browserEngine.pageStates.emit(
                requireNotNull(tabRepository.activeTab)
                    .copy(url = "https://example.org", title = "Example"),
            )
        advanceUntilIdle()
        val pageTabId = requireNotNull(tabRepository.activeTab?.id)

        viewModel.onCloseTab(pageTabId)
        advanceUntilIdle()

        // Closing all tabs would also forget this one, so it could not be reopened.
        assertThat(tabRepository.closeAllTabsCalls).isEqualTo(0)
        assertThat(tabRepository.activeTab?.id).isNotEqualTo(pageTabId)
        assertThat(viewModel.uiState.value.data?.url).isEmpty()
        assertThat(browserEngine.navigatedUrls).isEmpty()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given a page without a title when the engine reports no address then the tab is not blank`() =
        runTest {
            val browserEngine = RecordingBrowserEngine()
            val tabRepository = FakeTabRepository(
                TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
            )
            val viewModel = createBrowserViewModel(
                browserEngine = browserEngine,
                tabRepository = tabRepository,
            )
            advanceUntilIdle()
            val page = requireNotNull(tabRepository.activeTab)
                .copy(url = "https://example.org/robots.txt")
            browserEngine.pageStates.emit(page)
            advanceUntilIdle()

            // What a tab shown again, or a page that moved to about:blank, looks like.
            browserEngine.pageStates.emit(page.copy(url = ""))
            advanceUntilIdle()

            val state = viewModel.uiState.value.data
            assertThat(state?.hasPage).isTrue()
            // The old address is never put back: the content may no longer be that site's.
            assertThat(state?.url).isEmpty()

            viewModel.onNewTab()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.data?.hasPage).isFalse()
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `given a page when going home then the tab is blank until the page comes back`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val tabRepository = FakeTabRepository(
            TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
        )
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            tabRepository = tabRepository,
        )
        advanceUntilIdle()

        // Nothing to leave yet: no history entry is added.
        viewModel.onEvent(BrowserIntent.GoHome)
        advanceUntilIdle()
        assertThat(browserEngine.navigatedUrls).doesNotContain(BrowserTab.HOME_URL)

        val page = requireNotNull(tabRepository.activeTab)
            .copy(url = "https://example.org/", title = "Example")
        browserEngine.pageStates.emit(page)
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.GoHome)
        advanceUntilIdle()
        assertThat(browserEngine.navigatedUrls.last()).isEqualTo(BrowserTab.HOME_URL)

        browserEngine.pageStates.emit(page.copy(url = "", title = "", isHome = true, canGoBack = true))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.hasPage).isFalse()
        assertThat(viewModel.uiState.value.data?.addressBarText).isEmpty()
        assertThat(viewModel.uiState.value.data?.canGoBack).isTrue()

        browserEngine.pageStates.emit(page)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.hasPage).isTrue()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given a page when saved and forgotten then the state follows the page shown`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val tabRepository = FakeTabRepository(
            TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
        )
        val favourites = FakeFavouritesRepository()
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            tabRepository = tabRepository,
            favouritesRepository = favourites,
        )
        advanceUntilIdle()
        assertThat(favourites.loads).isEqualTo(1)

        // Nothing to save on a blank tab.
        viewModel.onEvent(BrowserIntent.ToggleFavourite)
        advanceUntilIdle()
        assertThat(favourites.favourites.value).isEmpty()

        val page = requireNotNull(tabRepository.activeTab)
            .copy(url = "https://example.org/lamp?family=A|B&x={1}", title = "Lamp")
        browserEngine.pageStates.emit(page)
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.ToggleFavourite)
        advanceUntilIdle()
        assertThat(favourites.favourites.value).containsExactly(Favourite(page.url, "Lamp"))
        assertThat(viewModel.uiState.value.data?.isFavourite).isTrue()

        browserEngine.pageStates.emit(page.copy(url = "https://example.org/chair"))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.isFavourite).isFalse()

        viewModel.onEvent(BrowserIntent.OpenFavourite(page.url))
        advanceUntilIdle()
        assertThat(browserEngine.navigatedUrls.last()).isEqualTo(page.url)
        browserEngine.pageStates.emit(page)
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.ToggleFavourite)
        advanceUntilIdle()
        assertThat(favourites.favourites.value).isEmpty()
        assertThat(viewModel.uiState.value.data?.isFavourite).isFalse()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given favourites that fail or are full when used then the user is told and the browser works`() =
        runTest {
            val browserEngine = RecordingBrowserEngine()
            val tabRepository = FakeTabRepository(
                TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
            )
            val favourites = FakeFavouritesRepository(isBroken = true, isFull = true)
            val viewModel = createBrowserViewModel(
                browserEngine = browserEngine,
                tabRepository = tabRepository,
                favouritesRepository = favourites,
            )
            val errors = mutableListOf<String>()
            val collector = launch {
                viewModel.uiEffect.collect { if (it is BrowserEvent.ShowError) errors += it.message }
            }
            advanceUntilIdle()
            assertThat(errors).isEmpty()
            viewModel.onEvent(BrowserIntent.FavouritesOpened)
            advanceUntilIdle()
            viewModel.onEvent(BrowserIntent.RemoveFavourite("https://example.org/lamp"))
            advanceUntilIdle()
            browserEngine.pageStates.emit(
                requireNotNull(tabRepository.activeTab).copy(url = "https://example.org/lamp"),
            )
            advanceUntilIdle()
            viewModel.onEvent(BrowserIntent.ToggleFavourite)
            advanceUntilIdle()

            assertThat(errors).containsExactly(
                "string-${R.string.favourites_error_read}",
                "string-${R.string.favourites_error_save}",
                "string-${R.string.favourites_error_full}",
            ).inOrder()
            collector.cancel()
            assertThat(viewModel.uiState.value.data?.sessionActive).isTrue()
            assertThat(viewModel.uiState.value.data?.isFavourite).isFalse()
            viewModel.viewModelScope.cancel()
        }

    /** Opens a page in the first of two tabs, looks for "lamp" in it and runs [then]. */
    private fun whileFinding(
        pageTools: FakePageTools = FakePageTools(),
        then: suspend TestScope.(BrowserViewModel, RecordingBrowserEngine, FakeTabRepository) -> Unit,
    ) = runTest {
        val browserEngine = RecordingBrowserEngine()
        val tabRepository = FakeTabRepository(
            TabManagerState(tabs = listOf(browserTab(), browserTab()), activeTabId = null),
        )
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            tabRepository = tabRepository,
            pageTools = pageTools,
        )
        advanceUntilIdle()
        pageTools.calls.clear()
        val page = requireNotNull(tabRepository.activeTab).copy(url = "https://example.org")
        browserEngine.pageStates.emit(page)
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.OpenFindInPage)
        viewModel.onEvent(BrowserIntent.FindInPageQueryChanged("la"))
        viewModel.onEvent(BrowserIntent.FindInPageQueryChanged("lamp"))
        advanceUntilIdle()
        then(viewModel, browserEngine, tabRepository)
        viewModel.viewModelScope.cancel()
    }

    private val BrowserViewModel.find get() = uiState.value.data?.findInPage

    @Test
    fun `given the find bar when typing and moving then the page is searched and the match shown`() {
        val pageTools = FakePageTools()
        whileFinding(pageTools) { viewModel, _, _ ->
            assertThat(viewModel.find).isEqualTo(FindInPageUiState("lamp", FindInPageResult(1, 3)))
            pageTools.result = FindInPageResult(2, 3)
            viewModel.onEvent(BrowserIntent.FindInPageMoved(backwards = false))
            advanceUntilIdle()
            assertThat(viewModel.find?.result).isEqualTo(FindInPageResult(2, 3))
            viewModel.onEvent(BrowserIntent.FindInPageMoved(backwards = true))
            advanceUntilIdle()
            viewModel.onEvent(BrowserIntent.FindInPageQueryChanged(""))
            advanceUntilIdle()
            assertThat(viewModel.find).isEqualTo(FindInPageUiState())
            // Only the text at the end of the typing is looked for.
            assertThat(pageTools.calls)
                .containsExactly("next lamp", "next lamp", "previous lamp", "clear").inOrder()
        }
    }

    @Test
    fun `given the find bar when the page rewrites its own address then it stays`() {
        val pageTools = FakePageTools()
        whileFinding(pageTools) { viewModel, engine, tabs ->
            for (address in listOf("https://example.org#two", "https://example.org/next?page=2")) {
                engine.pageStates.emit(requireNotNull(tabs.activeTab).copy(url = address))
                advanceUntilIdle()
                assertThat(viewModel.find?.query).isEqualTo("lamp")
            }
            assertThat(pageTools.calls).doesNotContain("clear")
        }
    }

    @Test
    fun `given the find bar when the screen goes away for good then the page is cleared`() {
        val pageTools = FakePageTools()
        whileFinding(pageTools) { viewModel, _, _ ->
            val store = ViewModelStore()
            val factory = viewModelFactory { initializer { viewModel } }
            ViewModelProvider.create(store, factory)[BrowserViewModel::class]
            store.clear()
            assertThat(pageTools.calls.last()).isEqualTo("clear")
        }
    }

    @Test
    fun `given the find bar when closed or left then it goes away and the page is cleared`() {
        val waysToLeave =
            mapOf<String, suspend (BrowserViewModel, RecordingBrowserEngine, FakeTabRepository) -> Unit>(
                "close" to { viewModel, _, _ -> viewModel.onEvent(BrowserIntent.CloseFindInPage) },
                "navigation" to { _, engine, tabs ->
                    engine.pageStates.emit(
                        requireNotNull(tabs.activeTab).copy(url = "https://b.example", isLoading = true),
                    )
                },
                "reload" to { _, engine, tabs ->
                    engine.pageStates.emit(requireNotNull(tabs.activeTab).copy(isLoading = true))
                },
                "tab change" to { _, _, tabs -> tabs.switchToTab(tabs.getState().value.tabs[1].id) },
                "tab closed" to { _, _, tabs -> tabs.closeTab(requireNotNull(tabs.activeTab).id) },
                "all tabs closed" to { _, _, tabs -> tabs.closeAllTabs() },
                "wipe" to { viewModel, _, _ -> viewModel.onEvent(BrowserIntent.PanicClose) },
            )
        for ((name, leave) in waysToLeave) {
            val pageTools = FakePageTools()
            whileFinding(pageTools) { viewModel, engine, tabs ->
                pageTools.calls.clear()
                leave(viewModel, engine, tabs)
                advanceUntilIdle()
                assertWithMessage(name).that(viewModel.find).isNull()
                assertWithMessage(name).that(pageTools.calls).containsExactly("clear")
            }
        }
    }

    @Test
    fun `given a search in flight when the bar closes then its result is dropped`() {
        val pageTools = FakePageTools()
        whileFinding(pageTools) { viewModel, _, _ ->
            viewModel.onEvent(BrowserIntent.FindInPageQueryChanged("lamps"))
            viewModel.onEvent(BrowserIntent.CloseFindInPage)
            advanceUntilIdle()
            assertThat(viewModel.find).isNull()
            assertThat(pageTools.calls).doesNotContain("next lamps")
        }
    }

    @Test
    fun `given a page that cannot be searched when moving then the count disappears`() {
        val pageTools = FakePageTools()
        whileFinding(pageTools) { viewModel, _, _ ->
            pageTools.failure = IllegalStateException("No finder")
            viewModel.onEvent(BrowserIntent.FindInPageMoved(backwards = false))
            advanceUntilIdle()
            assertThat(viewModel.find).isEqualTo(FindInPageUiState("lamp"))
        }
    }

    @Test
    fun `given a closed tab when it is reopened then the entry follows what is remembered`() =
        runTest {
            val tabRepository = FakeTabRepository(
                TabManagerState(
                    tabs = listOf(browserTab()),
                    activeTabId = null,
                    canReopenClosedTab = true,
                ),
            )
            val viewModel = createBrowserViewModel(
                browserEngine = RecordingBrowserEngine(),
                tabRepository = tabRepository,
                protectionLevel = ProtectionLevel.HARDENED,
            )
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.data?.canReopenClosedTab).isTrue()

            viewModel.onEvent(BrowserIntent.ReopenClosedTab)
            advanceUntilIdle()

            assertThat(tabRepository.reopenCalls).isEqualTo(1)
            assertThat(viewModel.uiState.value.data?.canReopenClosedTab).isFalse()
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `given the tab limit when a closed tab is remembered then it cannot be reopened`() = runTest {
        val maxTabs = ProtectionPolicyResolver().resolve(
            ProtectionLevel.HARDENED,
            UserProtectionPreferences(true, CookieBlockingMode.default, true, true, null),
        ).maxTabs
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            tabRepository = FakeTabRepository(
                TabManagerState(
                    tabs = List(maxTabs) { browserTab() },
                    activeTabId = null,
                    canReopenClosedTab = true,
                ),
            ),
            protectionLevel = ProtectionLevel.HARDENED,
        )
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.canReopenClosedTab).isFalse()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given the tab limit when a tab or a link is opened then the page stays and a message shows`() =
        runTest {
            val browserEngine = RecordingBrowserEngine()
            val tabs = List(TabManagerState.MAX_TABS) { browserTab() }
            val tabRepository = FakeTabRepository(TabManagerState(tabs = tabs, activeTabId = tabs[0].id))
            val viewModel = createBrowserViewModel(
                browserEngine = browserEngine,
                tabRepository = tabRepository,
                protectionLevel = ProtectionLevel.HARDENED,
            )
            val messages = mutableListOf<BrowserEvent>()
            val collection = launch { viewModel.uiEffect.collect { messages += it } }
            advanceUntilIdle()

            viewModel.onOpenLinkInNewTab("https://link.example")
            advanceUntilIdle()
            viewModel.onNewTab()
            advanceUntilIdle()

            assertThat(browserEngine.navigatedUrls).isEmpty()
            assertThat(tabRepository.getState().value.tabs).isEqualTo(tabs)
            val limitReached = BrowserEvent.ShowError("string-${R.string.browser_error_tab_limit}")
            assertThat(messages).containsExactly(limitReached, limitReached)
            collection.cancel()
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `given the maximum level when a link is opened then only the current tab is used`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val tab = browserTab()
        val tabRepository = FakeTabRepository(TabManagerState(tabs = listOf(tab), activeTabId = tab.id))
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            tabRepository = tabRepository,
            protectionLevel = ProtectionLevel.MAXIMUM,
        )
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.isSingleTab).isTrue()

        viewModel.onOpenLinkInNewTab("https://link.example")
        assertThat(browserEngine.navigatedUrls).isEmpty()

        browserEngine.contextMenuTarget.value = ContextMenuTarget.Link("https://link.example")
        advanceUntilIdle()
        viewModel.onOpenLinkHere("https://link.example")
        advanceUntilIdle()
        assertThat(browserEngine.navigatedUrls).containsExactly("https://link.example")
        assertThat(viewModel.uiState.value.data?.contextMenuTarget).isNull()
        assertThat(tabRepository.getState().value.tabCount).isEqualTo(1)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given any level when the privacy policy is opened then it loads and the settings close`() = runTest {
        val page = "https://page.example"
        listOf(
            Triple(ProtectionLevel.HARDENED, page, 2),
            Triple(ProtectionLevel.HARDENED, "", 1),
            Triple(ProtectionLevel.MAXIMUM, page, 1),
        ).forEach { (level, url, expectedTabs) ->
            val browserEngine = RecordingBrowserEngine()
            val navigationManager = FakeBrowserNavigationManager()
            val tab = browserTab(url = url)
            val tabRepository = FakeTabRepository(TabManagerState(tabs = listOf(tab), activeTabId = tab.id))
            val viewModel = createBrowserViewModel(
                browserEngine = browserEngine,
                tabRepository = tabRepository,
                navigationManager = navigationManager,
                protectionLevel = level,
            )
            advanceUntilIdle()

            viewModel.onOpenPrivacyPolicy()
            advanceUntilIdle()

            assertThat(browserEngine.navigatedUrls).containsExactly(PRIVACY_POLICY_URL)
            assertThat(tabRepository.getState().value.tabCount).isEqualTo(expectedTabs)
            assertThat(navigationManager.poppedTo).containsExactly(AppRoutes.browser.createRoute() to false)
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `given a link that is not a web address when opened then nothing loads`() = runTest {
        val browserEngine = RecordingBrowserEngine()
        val tabRepository = FakeTabRepository()
        val viewModel = createBrowserViewModel(
            browserEngine = browserEngine,
            tabRepository = tabRepository,
            protectionLevel = ProtectionLevel.HARDENED,
        )
        advanceUntilIdle()
        val tabCount = tabRepository.getState().value.tabCount
        listOf("javascript:alert(1)", "file:///data", "about:config", "data:text/html,x", "").forEach {
            viewModel.onOpenLinkHere(it)
            viewModel.onOpenLinkInNewTab(it)
        }
        advanceUntilIdle()
        assertThat(tabRepository.getState().value.tabCount).isEqualTo(tabCount)
        assertThat(browserEngine.navigatedUrls).isEmpty()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given an image when it is pressed then its menu opens only where copying is allowed`() = runTest {
        val image = ContextMenuTarget.Image("https://images.example/a.png")
        for (level in listOf(ProtectionLevel.HARDENED, ProtectionLevel.MAXIMUM)) {
            val browserEngine = RecordingBrowserEngine()
            val viewModel = createBrowserViewModel(browserEngine = browserEngine, protectionLevel = level)
            advanceUntilIdle()
            browserEngine.contextMenuTarget.value = image
            advanceUntilIdle()
            val expected = image.takeIf { level == ProtectionLevel.HARDENED }
            assertWithMessage("$level").that(viewModel.uiState.value.data?.contextMenuTarget)
                .isEqualTo(expected)
            assertWithMessage("$level").that(browserEngine.contextMenuTarget.value).isEqualTo(expected)
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `given the maximum level when the menu is shown then reopening is not offered`() = runTest {
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            protectionLevel = ProtectionLevel.MAXIMUM,
        )
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.canReopenClosedTab).isNull()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given a desktop tab when another one opens then only the first is a desktop tab`() = runTest {
        val pageTools = FakePageTools()
        val tabRepository = FakeTabRepository(
            TabManagerState(tabs = listOf(browserTab()), activeTabId = null),
        )
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            tabRepository = tabRepository,
            pageTools = pageTools,
        )
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.DesktopSiteChanged(true))
        assertThat(pageTools.calls).contains("desktop true")
        tabRepository.updateTab(requireNotNull(tabRepository.activeTab).copy(isDesktopSite = true))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.isDesktopSite).isTrue()

        viewModel.onNewTab()
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.isDesktopSite).isFalse()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given a stored text size when the session starts then pages get it and steps change it`() =
        runTest {
            val pageTools = FakePageTools()
            val textSize = FakeTextSizeRepository(stored = 180)
            val viewModel = createBrowserViewModel(
                browserEngine = RecordingBrowserEngine(),
                pageTools = pageTools,
                textSizeRepository = textSize,
            )
            advanceUntilIdle()
            assertThat(pageTools.calls).containsExactly("text 180")
            assertThat(viewModel.uiState.value.data?.textSizePercent).isEqualTo(180)

            // Quick taps, past the end of the range.
            repeat(3) { viewModel.onEvent(BrowserIntent.TextSizeStepped(larger = true)) }
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.data?.textSizePercent).isEqualTo(200)
            assertThat(textSize.stored).isEqualTo(200)
            viewModel.onEvent(BrowserIntent.TextSizeStepped(larger = false))
            advanceUntilIdle()
            assertThat(textSize.stored).isEqualTo(190)
            assertThat(pageTools.calls.last()).isEqualTo("text 190")
            viewModel.viewModelScope.cancel()
        }

    @Test
    fun `given a full disk when the text size changes then pages still get it`() = runTest {
        val pageTools = FakePageTools()
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            pageTools = pageTools,
            textSizeRepository = FakeTextSizeRepository().apply { canSave = false },
        )
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.TextSizeStepped(larger = true))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.data?.textSizePercent).isEqualTo(110)
        assertThat(pageTools.calls.last()).isEqualTo("text 110")
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given a blank tab when find in page is requested then nothing opens`() = runTest {
        val viewModel = createBrowserViewModel(browserEngine = RecordingBrowserEngine())
        advanceUntilIdle()
        viewModel.onEvent(BrowserIntent.OpenFindInPage)
        assertThat(viewModel.find).isNull()
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `given an unexpected failure when shown then its private details are left out`() = runTest {
        val privateAddress = "https://private.example/secret"
        val viewModel = createBrowserViewModel(
            browserEngine = RecordingBrowserEngine(),
            blocklistRepository = FakeBrowserBlocklistRepository(
                loadFailure = IllegalStateException("Cannot open $privateAddress"),
            ),
        )
        advanceUntilIdle()

        val error = checkNotNull(viewModel.uiState.value.error)
        assertThat(viewModel.uiState.value.showErrorDialog).isTrue()
        assertThat(error.type).isEqualTo(UiErrorCode.UNEXPECTED)
        assertThat(error.toString()).doesNotContain(privateAddress)
        viewModel.viewModelScope.cancel()
    }

    private fun createBrowserViewModel(
        browserEngine: RecordingBrowserEngine,
        tabRepository: FakeTabRepository = FakeTabRepository(),
        blocklistRepository: FakeBrowserBlocklistRepository = FakeBrowserBlocklistRepository(),
        navigationManager: FakeBrowserNavigationManager = FakeBrowserNavigationManager(),
        protectionLevel: ProtectionLevel = ProtectionLevel.default,
        promptQueue: BrowserPromptQueue = BrowserPromptQueue(),
        pageTools: FakePageTools = FakePageTools(),
        textSizeRepository: FakeTextSizeRepository = FakeTextSizeRepository(),
        favouritesRepository: FakeFavouritesRepository = FakeFavouritesRepository(),
        policyProvider: FakeProtectionPolicyProvider =
            FakeProtectionPolicyProvider(initialLevel = protectionLevel),
    ): BrowserViewModel {
        val preferencesRepository = FakeBrowserPreferencesRepository()
        val sessionCoordinator = FakeBrowserSessionCoordinator(
            startSessionUseCase = StartSessionUseCase(
                sessionKeyManager = RecordingSessionKeyManager(),
                browserEngine = browserEngine,
                protectionPolicyProvider = policyProvider,
            ),
        )
        return BrowserViewModel(
            sessionCoordinator = sessionCoordinator,
            applyPersistedEngineSettingsUseCase = ApplyPersistedEngineSettingsUseCase(
                ProtectionPolicyTransition(policyProvider, browserEngine),
            ),
            observeProtectionPolicyUseCase = ObserveProtectionPolicyUseCase(policyProvider),
            getBlocklistStartupRequirementUseCase = GetBlocklistStartupRequirementUseCase(blocklistRepository),
            loadBlocklistsFromDiskUseCase = LoadBlocklistsFromDiskUseCase(blocklistRepository),
            refreshBlocklistsForStartupUseCase = RefreshBlocklistsForStartupUseCase(blocklistRepository),
            navigateUseCase = NavigateUseCase(
                resolveNavigationTargetUseCase = ResolveNavigationTargetUseCase(
                    getSearchEngineUseCase = GetSearchEngineUseCase(preferencesRepository),
                ),
                browserEngine = browserEngine,
            ),
            panicCloseUseCase = PanicCloseUseCase(sessionCoordinator),
            observeTextSizeUseCase = ObserveTextSizeUseCase(textSizeRepository),
            restoreTextSizeUseCase = RestoreTextSizeUseCase(textSizeRepository, pageTools),
            setTextSizeUseCase = SetTextSizeUseCase(textSizeRepository, pageTools),
            browserEngine = browserEngine,
            browserPromptRepository = promptQueue,
            pageTools = pageTools,
            tabRepository = tabRepository,
            favouritesRepository = favouritesRepository,
            adblockEngine = AdblockEngine(),
            navigationManager = navigationManager,
            stringResolver = FakeBrowserStringResolver(),
            appContext = ContextWrapper(null),
        )
    }
}

private class FakeFavouritesRepository(
    private val isBroken: Boolean = false,
    private val isFull: Boolean = false,
) : FavouritesRepository {
    override val favourites = MutableStateFlow<List<Favourite>>(emptyList())
    var loads = 0

    override suspend fun load() {
        if (isBroken) throw IOException("unreadable")
        loads++
    }

    override suspend fun add(favourite: Favourite): Boolean {
        if (isFull) return false
        favourites.value = listOf(favourite) + favourites.value
        return true
    }

    override suspend fun remove(url: String) {
        if (isBroken) throw IOException("unwritable")
        favourites.value = favourites.value.filterNot { it.url == url }
    }
}

private class FakeBrowserSessionCoordinator(
    private val startSessionUseCase: StartSessionUseCase,
) : SessionCoordinator {
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Idle)
    private val mutablePreviousMarker = MutableStateFlow<Boolean?>(null)
    private val mutableTerminationRequests = MutableSharedFlow<SessionTerminationReason>()

    override val state: StateFlow<SessionState> = mutableState
    override val previousSessionClosedCleanly: StateFlow<Boolean?> = mutablePreviousMarker
    override val terminationRequests: SharedFlow<SessionTerminationReason> = mutableTerminationRequests

    override val scheduledWipeAtEpochMillis: StateFlow<Long?> = MutableStateFlow(null)
    override suspend fun prepareForStartup(): Resource<Unit> {
        mutableState.value = SessionState.Starting(previousSessionClosedCleanly = null)
        return Resource.Success(Unit)
    }

    override suspend fun activate(): Resource<SessionState.Active> {
        val active = startSessionUseCase()
        mutableState.value = active
        return Resource.Success(active)
    }

    override fun onAppBackgrounded() = Unit

    override fun onAppForegrounded() = Unit

    override suspend fun secureExit(reason: SessionTerminationReason): SessionWipeResult =
        SessionWipeResult()
}

private class RecordingBrowserEngine : BrowserEngine {
    override var canGoBack: Boolean = false
    val pageStates = MutableSharedFlow<BrowserTab>(replay = 1)
    override val pageState: Flow<BrowserTab> = pageStates
    override val contextMenuTarget = MutableStateFlow<ContextMenuTarget?>(null)
    override val isFullScreen: StateFlow<Boolean> = MutableStateFlow(false)
    private val dynamicToolbarVisibleFlow = MutableStateFlow(true)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = dynamicToolbarVisibleFlow

    var initializeCalls: Int = 0
    var exitFullScreenCalls: Int = 0
    val navigatedUrls = mutableListOf<String>()

    override fun initialize() {
        initializeCalls += 1
    }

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

    override fun exitFullScreen() {
        exitFullScreenCalls += 1
    }

    override fun clearContextMenuTarget() {
        contextMenuTarget.value = null
    }

    override fun applyCookieBlocking(mode: CookieBlockingMode) = Unit

    override fun setAdblockEnabled(enabled: Boolean) = Unit

    override fun setSafeBrowsingEnabled(enabled: Boolean) = Unit

    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) = Unit
    override fun reloadActiveSessions() = Unit
    override fun setTopContentInset(devicePx: Int) = Unit
}

private class FakeBrowserPreferencesRepository : UserPreferencesRepository {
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

private class FakeBrowserBlocklistRepository(
    private val startupRequirement: BlocklistStartupRequirement = BlocklistStartupRequirement.UpToDate,
    private val startupRefreshFlow: Flow<BlocklistRefreshState> = flow {
        emit(BlocklistRefreshState.Completed(BlocklistUpdateResult.AlreadyUpToDate))
    },
    private val loadFailure: Throwable? = null,
) : BlocklistRepository {
    var loadFromDiskCalls: Int = 0
    var refreshForStartupCalls: Int = 0

    override suspend fun getStartupRefreshRequirement(): BlocklistStartupRequirement = startupRequirement

    override suspend fun downloadAndSave(): BlocklistUpdateResult = BlocklistUpdateResult.AlreadyUpToDate

    override suspend fun loadFromDisk(): List<String> {
        loadFromDiskCalls += 1
        loadFailure?.let { throw it }
        return emptyList()
    }

    override suspend fun checkForUpdates(): BlocklistUpdateResult = BlocklistUpdateResult.AlreadyUpToDate

    override fun refreshForStartup(): Flow<BlocklistRefreshState> = flow {
        refreshForStartupCalls += 1
        startupRefreshFlow.collect { emit(it) }
    }

    override fun reloadRuntime() = Unit

    override fun isReady(): Boolean = true

    override fun getMetadata(): List<BlocklistMeta> = emptyList()

    override fun observeMetadata(): Flow<List<BlocklistMeta>> = emptyFlow()
}

private class RecordingSessionKeyManager : SessionKeyManager {
    override fun generateKey(): SecureBytes = SecureBytes(byteArrayOf(1, 2, 3))

    override fun currentKey(): SecureBytes? = null

    override fun destroyKey() = Unit
}

private class FakeTabRepository : TabRepository {
    constructor() : this(TabManagerState(tabs = emptyList(), activeTabId = null))

    constructor(initialState: TabManagerState) {
        state.value = if (initialState.tabs.isEmpty()) {
            TabManagerState(
                tabs = listOf(browserTab()),
                activeTabId = null,
            )
        } else {
            initialState.copy(activeTabId = initialState.activeTabId ?: initialState.tabs.first().id)
        }
    }

    private val state = MutableStateFlow(TabManagerState(tabs = emptyList(), activeTabId = null))

    override val tabEvents: SharedFlow<TabEvent> = MutableSharedFlow()

    var addTabCalls: Int = 0
    var reopenCalls: Int = 0
    var closeAllTabsCalls: Int = 0

    override fun getState(): StateFlow<TabManagerState> = state

    override fun addTab(): UUID {
        addTabCalls += 1
        val newTab = browserTab()
        state.value = state.value.copy(
            tabs = state.value.tabs + newTab,
            activeTabId = newTab.id,
            tabCount = state.value.tabs.size + 1,
        )
        return newTab.id
    }

    override fun closeTab(id: UUID) {
        val remainingTabs = state.value.tabs.filterNot { it.id == id }
        val resolvedTabs = if (remainingTabs.isEmpty()) listOf(browserTab()) else remainingTabs
        state.value = TabManagerState(
            tabs = resolvedTabs,
            activeTabId = resolvedTabs.first().id,
        )
    }

    override fun switchToTab(id: UUID) {
        if (state.value.tabs.any { it.id == id }) {
            state.value = state.value.copy(activeTabId = id)
        }
    }

    override fun updateTab(tab: BrowserTab) {
        state.value = state.value.copy(
            tabs = state.value.tabs.map { existing -> if (existing.id == tab.id) tab else existing },
        )
    }

    override fun updateThumbnail(id: UUID, pngBytes: ByteArray) = Unit

    override fun reopenClosedTab() {
        reopenCalls += 1
        addTab()
        state.value = state.value.copy(canReopenClosedTab = false)
    }

    override fun closeAllTabs() {
        closeAllTabsCalls += 1
        val newTab = browserTab()
        state.value = TabManagerState(
            tabs = listOf(newTab),
            activeTabId = newTab.id,
        )
    }

    override val activeTab: BrowserTab?
        get() = state.value.tabs.firstOrNull { it.id == state.value.activeTabId }
}

private class FakeClipboardController : ClipboardController {
    override fun clearPrimaryClip() = Unit
}

private class FakeProcessController : ProcessController {
    override fun killCurrentProcess() = Unit
}

private class FakeBrowserNavigationManager : NavigationManager {
    override val navigationCommands: SharedFlow<NavigationCommand> = MutableSharedFlow()
    override val currentRoute: StateFlow<String?> = MutableStateFlow(null)
    val poppedTo = mutableListOf<Pair<String?, Boolean>>()

    override fun navigate(
        route: String,
        options: com.tony.coreui.presentation.navigation.NavigationOptions,
    ) = Unit

    override fun navigateUp() = Unit

    override fun popBackStack(route: String?, inclusive: Boolean) {
        poppedTo += route to inclusive
    }

    override fun navigateAndClearBackStack(route: String, popUpToRoute: String?, inclusive: Boolean) = Unit

    override fun onRouteChanged(route: String?) = Unit
}

private class FakeBrowserStringResolver : StringResolver {
    override fun get(@StringRes id: Int, vararg formatArgs: Any): String = when (id) {
        R.string.browser_error_empty_navigation_input -> "Enter a web address or search term."
        R.string.browser_error_session_start -> "Unable to start a private browsing session."
        R.string.browser_error_panic_close -> "Unable to complete panic close."
        R.string.browser_initializing_protection -> "Setting up protection..."
        R.string.browser_initializing_protection_refreshing -> "Refreshing protection lists..."
        R.string.browser_initializing_protection_applying -> "Applying updated rules..."
        else -> "string-$id"
    }

    override fun getPlural(id: Int, quantity: Int, vararg formatArgs: Any): String =
        "plural-$id-$quantity"
}

private fun createGeckoProfileWiper(): GeckoProfileWiper {
    val cacheDir = File(System.getProperty("java.io.tmpdir"), "incognitall-browser-test").apply {
        mkdirs()
    }
    val context = object : ContextWrapper(null) {
        override fun getCacheDir(): File = cacheDir
    }
    return GeckoProfileWiper(context)
}

private fun browserTab(
    id: UUID = UUID.randomUUID(),
    title: String = "",
    url: String = "",
): BrowserTab = BrowserTab(
    id = id,
    url = url,
    title = title,
    isLoading = false,
    progress = 100,
    canGoBack = false,
    canGoForward = false,
)
