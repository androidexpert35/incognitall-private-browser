package com.tony.incognitall.presentation.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.coreui.presentation.navigation.compose.NavigationCommandBridge
import com.tony.coreui.presentation.navigation.graph.NavigationDestination
import com.tony.coreui.presentation.navigation.graph.destinationNode
import com.tony.coreui.presentation.navigation.graph.rootNode
import com.tony.incognitall.presentation.screen.browser.BrowserCover
import com.tony.incognitall.presentation.screen.browser.BrowserLayer
import com.tony.incognitall.presentation.screen.browser.BrowserScreen
import com.tony.incognitall.presentation.screen.settings.AboutPage
import com.tony.incognitall.presentation.screen.settings.AdblockPage
import com.tony.incognitall.presentation.screen.settings.CookiesPage
import com.tony.incognitall.presentation.screen.settings.LevelPage
import com.tony.incognitall.presentation.screen.settings.SearchPage
import com.tony.incognitall.presentation.screen.settings.SettingsHomePage
import com.tony.incognitall.presentation.screen.settings.TextSizePage
import com.tony.incognitall.presentation.screen.settings.WipePage
import com.tony.incognitall.presentation.screen.tabswitcher.TabSwitcherScreen
import com.tony.incognitall.presentation.state.browser.BrowserScreenState
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.screen.guide.GuideScreen
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiEvent
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState
import com.tony.incognitall.presentation.viewmodel.guide.GuideViewModel
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState
import com.tony.incognitall.presentation.viewmodel.settings.SettingsViewModel

/**
 * Hosts the application's navigation graph, driven by CoreUI navigation commands and moved by
 * [ScreenTransitions].
 *
 * The browser is composed once, below the host, and never leaves: its page would otherwise be blank
 * at every return.
 *
 * The tab-switcher destination reuses [BrowserScreenState] callbacks so that
 * [com.tony.incognitall.presentation.viewmodel.browser.BrowserViewModel] remains the single
 * source of truth for tab state — no secondary ViewModel instance is needed.
 *
 * @param navigationManager Shared command bus used by the navigator and ViewModels.
 * @param browserScreenState Browser dependencies and callbacks owned by the Activity.
 * @param modifier Modifier applied to the root navigator.
 * @param guideState State of the guide of the first run. It lies above every screen, browser
 * included, until it is completed; while it is not known whether it is due, nothing shows.
 * @param onGuideEvent Sends an intent of that guide.
 */
@Composable
fun AppNavigation(
    navigationManager: NavigationManager,
    browserScreenState: BrowserScreenState,
    modifier: Modifier = Modifier,
    guideState: GuideUiState = GuideUiState(isFirstRun = false),
    onGuideEvent: (GuideUiEvent) -> Unit = {},
) {
    val browserDestination     = destinationNode(AppRoutes.browser)
    val settingsDestination    = destinationNode(AppRoutes.settings)
    val levelDestination       = destinationNode(AppRoutes.settingsLevel)
    val wipeDestination        = destinationNode(AppRoutes.settingsWipe)
    val cookiesDestination     = destinationNode(AppRoutes.settingsCookies)
    val adblockDestination     = destinationNode(AppRoutes.settingsAdblock)
    val searchDestination      = destinationNode(AppRoutes.settingsSearch)
    val textSizeDestination    = destinationNode(AppRoutes.settingsText)
    val aboutDestination       = destinationNode(AppRoutes.settingsAbout)
    val guideDestination       = destinationNode(AppRoutes.settingsGuide)
    val tabSwitcherDestination = destinationNode(AppRoutes.tabSwitcher)

    // Every settings page shows the same state, so they share one ViewModel, owned by the
    // Activity rather than by one page.
    val settingsOwner = checkNotNull(LocalViewModelStoreOwner.current)

    val root = rootNode(
        startDestination = browserDestination,
        route = "root",
    )

    val navController = rememberNavController()
    val transitions = remember { ScreenTransitions() }

    NavigationCommandBridge(navigationManager = navigationManager, navController = navController)

    val visibleEntries by navController.visibleEntries.collectAsState()
    // A back gesture that is let go leaves the browser listed among the visible entries although
    // its destination is gone again, so what is on screen is asked too.
    var isBrowserDestinationShown by remember { mutableStateOf(false) }
    val isFirstRunGuideShown = guideState.coversBrowser
    val cover = if (isFirstRunGuideShown) {
        BrowserCover.FULL
    } else {
        browserCover(visibleEntries.map { it.destination.route }, isBrowserDestinationShown)
    }

    Box(modifier) {
        BrowserLayer(cover) {
            BrowserScreen(
                uiState = browserScreenState.uiState,
                geckoView = browserScreenState.geckoView,
                onIntent = browserScreenState.onIntent,
                onShowTabSwitcher = browserScreenState.onShowTabSwitcher,
                onNavigateToSettings = browserScreenState.onNavigateToSettings,
                onOpenLinkInNewTab = browserScreenState.onOpenLinkInNewTab,
                onOpenLinkHere = browserScreenState.onOpenLinkHere,
                onCopyLink = browserScreenState.onCopyLink,
                onDismissContextMenu = browserScreenState.onDismissContextMenu,
                cover = cover,
            )
        }

        NavHost(
            navController = navController,
            startDestination = root.startDestination.route,
            route = root.route,
            enterTransition = { transitions.enter(this) },
            exitTransition = { transitions.exit(this) },
            popEnterTransition = { transitions.popEnter(this) },
            popExitTransition = { transitions.popExit(this) },
            predictivePopEnterTransition = { transitions.popEnter(this) },
            predictivePopExitTransition = { transitions.popExit(this) },
        ) {
            // Empty: the browser itself lies below this host, and the dimming of this destination falls
            // on it.
            screen(transitions, browserDestination) {
                DisposableEffect(Unit) {
                    isBrowserDestinationShown = true
                    onDispose { isBrowserDestinationShown = false }
                }
            }

            screen(transitions, settingsDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    SettingsHomePage(state, onEvent)
                }
            }

            screen(transitions, levelDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    LevelPage(
                        state = state,
                        onEvent = onEvent,
                        openTabs = browserScreenState.uiState.data?.tabManagerState?.tabCount ?: 1,
                    )
                }
            }

            screen(transitions, wipeDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    WipePage(state, onEvent)
                }
            }

            screen(transitions, cookiesDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    CookiesPage(state, onEvent)
                }
            }

            screen(transitions, adblockDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    AdblockPage(state, onEvent)
                }
            }

            screen(transitions, searchDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    SearchPage(state, onEvent)
                }
            }

            screen(transitions, textSizeDestination) {
                SettingsDestination(settingsOwner) { state, onEvent ->
                    TextSizePage(state, onEvent)
                }
            }

            screen(transitions, aboutDestination) {
                SettingsDestination(settingsOwner) { _, onEvent ->
                    AboutPage(onEvent, browserScreenState.onOpenPrivacyPolicy)
                }
            }

            screen(transitions, guideDestination) {
                // A ViewModel of its own, so that every visit starts from the first page.
                val viewModel: GuideViewModel = hiltViewModel()
                val state by viewModel.guideState.collectAsStateWithLifecycle()
                LeaveFinishedGuide(state.hasFinished, navigationManager)
                GuideScreen(state, viewModel::onEvent)
            }

            screen(transitions, tabSwitcherDestination) { entryId ->
                val uiModel = browserScreenState.uiState.data?.tabSwitcherUiModel
                    ?: com.tony.incognitall.presentation.viewmodel.browser.TabSwitcherUiModel()
                TabSwitcherScreen(
                    uiModel = uiModel,
                    onSearchQueryChange = browserScreenState.onTabSwitcherSearchChanged,
                    onBack = browserScreenState.onHideTabSwitcher,
                    onNewTab = browserScreenState.onNewTab,
                    onCloseTab = browserScreenState.onCloseTab,
                    onSwitchToTab = browserScreenState.onSwitchToTab,
                    onWipe = { browserScreenState.onIntent(BrowserIntent.PanicClose) },
                    isSingleTab = browserScreenState.uiState.data?.isSingleTab == true,
                    onChangeLevel = { browserScreenState.onNavigateToSettings(SettingsPage.LEVEL) },
                    motion = transitions.tabsMotion(this, entryId),
                    onBarHeightChange = { transitions.tabsBarHeightPx = it },
                )
            }
        }

        if (isFirstRunGuideShown) GuideScreen(guideState, onGuideEvent)
    }
}

/**
 * Tells how much of the browser, which lies below the navigation host, the destinations hide.
 *
 * @param visibleRoutes Route patterns on display, with those still arriving or leaving.
 * @param isBrowserShown Whether the browser destination is composed in the host.
 * @return The cover, [BrowserCover.FULL] before the graph has any destination: a recreated activity
 * may be about to restore another screen.
 */
internal fun browserCover(visibleRoutes: List<String?>, isBrowserShown: Boolean): BrowserCover {
    val browserRoute = AppRoutes.browser.routePattern
    return when {
        browserRoute !in visibleRoutes -> BrowserCover.FULL
        visibleRoutes.all { it == browserRoute } -> BrowserCover.NONE
        isBrowserShown -> BrowserCover.PARTIAL
        else -> BrowserCover.FULL
    }
}

private fun NavGraphBuilder.screen(
    transitions: ScreenTransitions,
    destination: NavigationDestination,
    content: @Composable AnimatedVisibilityScope.(entryId: String) -> Unit,
) {
    composable(
        route = destination.route,
        arguments = destination.routeDefinition.navArguments,
    ) { entry ->
        val scope: AnimatedVisibilityScope = this
        transitions.Screen(scope, entry.id) { scope.content(entry.id) }
    }
}

/**
 * Leaves the guide of the settings once its choices are applied. They can end while the user is in
 * another app, for longer than CoreUI keeps a command, so the command is sent only when the guide is
 * in front, and again at every return. It names its destination: repeated, it does nothing.
 */
@Composable
private fun LeaveFinishedGuide(hasFinished: Boolean, navigationManager: NavigationManager) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(hasFinished, lifecycleOwner, navigationManager) {
        if (!hasFinished) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            navigationManager.popBackStack(AppRoutes.settingsGuide.routePattern, inclusive = true)
        }
    }
}

@Composable
private fun SettingsDestination(
    owner: ViewModelStoreOwner,
    page: @Composable (SettingsUiState, (SettingsUiEvent) -> Unit) -> Unit,
) {
    val viewModel: SettingsViewModel = hiltViewModel(owner)
    val state by viewModel.settingsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    state.failureMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            viewModel.onEvent(SettingsUiEvent.FailureShown)
        }
    }

    Box {
        page(state, viewModel::onEvent)
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars),
        )
    }
}
