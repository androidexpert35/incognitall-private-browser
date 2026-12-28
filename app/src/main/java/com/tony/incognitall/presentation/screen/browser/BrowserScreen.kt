package com.tony.incognitall.presentation.screen.browser

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.tony.coreui.presentation.components.basescreen.AppBaseScreen
import com.tony.coreui.presentation.components.basescreen.BaseLoadingType
import com.tony.coreui.presentation.components.basescreen.BaseScreenRenderPolicy
import com.tony.coreui.presentation.state.UIState
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.screen.browser.components.BlocklistInitOverlay
import com.tony.incognitall.presentation.screen.browser.components.BrowserBottomChrome
import com.tony.incognitall.presentation.screen.browser.components.BrowserErrorDialog
import com.tony.incognitall.presentation.screen.browser.components.BrowserMenuActions
import com.tony.incognitall.presentation.screen.browser.components.BrowserMenuModel
import com.tony.incognitall.presentation.screen.browser.components.BrowserMenuSheet
import com.tony.incognitall.presentation.screen.browser.components.BrowserPromptDialog
import com.tony.incognitall.presentation.screen.browser.components.BrowserViewport
import com.tony.incognitall.presentation.screen.browser.components.ContextMenuActions
import com.tony.incognitall.presentation.screen.browser.components.ContextMenuBottomSheet
import com.tony.incognitall.presentation.screen.browser.components.FavouritesSheet
import com.tony.incognitall.presentation.screen.browser.components.FindInPageBar
import com.tony.incognitall.presentation.screen.browser.components.NewTabScreen
import com.tony.incognitall.presentation.screen.browser.components.ProtectionSummarySheet
import com.tony.incognitall.presentation.screen.browser.components.rememberBrowserChromeState
import com.tony.incognitall.presentation.screen.browser.components.rememberTouchExploration
import com.tony.incognitall.presentation.ui.theme.MotionTokens
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.mozilla.geckoview.GeckoView

/** Time in which a keyboard no longer needed by the address bar starts to close. */
private const val KEYBOARD_HANDOVER_MS = 300L

/**
 * Renders the primary incognito browsing surface with private navigation controls.
 *
 * @param uiState Screen state produced by the browser ViewModel.
 * @param geckoView Stable GeckoView instance owned outside Compose and attached here.
 * @param onIntent Single dispatcher for all user actions emitted by the screen.
 * @param onShowTabSwitcher Opens the tab-switcher destination.
 * @param onNavigateToSettings Opens a page of the settings.
 * @param onOpenLinkInNewTab Opens the given URL in a new tab.
 * @param onOpenLinkHere Opens the given URL in place of the current page.
 * @param onCopyLink Copies the given URL to the system clipboard.
 * @param onDismissContextMenu Dismisses the context-menu bottom sheet without taking any action.
 * @param modifier Modifier applied to the root layout.
 * @param cover How much of the browser other screens hide. While covered it opens no window of its
 * own, such as a page prompt, and ignores the keyboard, which belongs to the screen above.
 */
@Composable
fun BrowserScreen(
    uiState: UIState<BrowserUiState>,
    geckoView: GeckoView,
    onIntent: (BrowserIntent) -> Unit,
    onShowTabSwitcher: () -> Unit,
    onNavigateToSettings: (SettingsPage) -> Unit,
    onOpenLinkInNewTab: (String) -> Unit,
    onOpenLinkHere: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onDismissContextMenu: () -> Unit,
    modifier: Modifier = Modifier,
    cover: BrowserCover = BrowserCover.NONE,
) {
    AppBaseScreen(
        uiState = uiState,
        containerColor = MaterialTheme.colorScheme.surface,
        renderPolicy = BaseScreenRenderPolicy(applySystemAppearance = false),
        loadingType = BaseLoadingType.NONE,
        errorDialog = { error, dismiss ->
            if (cover == BrowserCover.NONE) BrowserErrorDialog(error, dismiss)
        },
        emptyContent = {
            BrowserContent(
                state = BrowserUiState(),
                geckoView = geckoView,
                onIntent = onIntent,
                onShowTabSwitcher = onShowTabSwitcher,
                onNavigateToSettings = onNavigateToSettings,
                onOpenLinkInNewTab = onOpenLinkInNewTab,
                onOpenLinkHere = onOpenLinkHere,
                onCopyLink = onCopyLink,
                onDismissContextMenu = onDismissContextMenu,
                cover = cover,
            )
        },
    ) { state ->
        BrowserContent(
            state = state,
            geckoView = geckoView,
            onIntent = onIntent,
            onShowTabSwitcher = onShowTabSwitcher,
            onNavigateToSettings = onNavigateToSettings,
            onOpenLinkInNewTab = onOpenLinkInNewTab,
            onOpenLinkHere = onOpenLinkHere,
            onCopyLink = onCopyLink,
            onDismissContextMenu = onDismissContextMenu,
            cover = cover,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowserContent(
    state: BrowserUiState,
    geckoView: GeckoView,
    onIntent: (BrowserIntent) -> Unit,
    onShowTabSwitcher: () -> Unit,
    onNavigateToSettings: (SettingsPage) -> Unit,
    onOpenLinkInNewTab: (String) -> Unit,
    onOpenLinkHere: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onDismissContextMenu: () -> Unit,
    cover: BrowserCover,
) {
    val isCovered = cover != BrowserCover.NONE
    val chrome = rememberBrowserChromeState()
    val density = LocalDensity.current
    var chromeHeightPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var isMenuOpen by rememberSaveable { mutableStateOf(false) }
    var areFavouritesOpen by rememberSaveable { mutableStateOf(false) }
    // Insets that ignore visibility: the page must not be resized on every frame of a system bar
    // animation.
    val steadyInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    val pageInsets = steadyInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val navigationInsetPx = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density)
    val navigationInset = with(density) { navigationInsetPx.toDp() }
    val chromeHeight = with(density) { chromeHeightPx.toDp() }
    // The bar rises with the keyboard only for its own text field. When a page field takes the
    // keyboard over, or it closes, the bar goes back down. Read while drawing, like the offset.
    val keyboardInset = WindowInsets.ime
    val keyboardFollow = animateFloatAsState(
        targetValue = if (state.isAddressBarFocused) 1f else 0f,
        animationSpec = if (state.isAddressBarFocused) snap() else tween(MotionTokens.DurationShort),
        label = "chrome_keyboard_follow",
    )
    val chromeTranslation = {
        val keyboardPx = (keyboardInset.getBottom(density) - navigationInsetPx).coerceAtLeast(0)
        // Whole pixels, as for Gecko: otherwise a line of the page shows through between them.
        (chrome.offsetPx.roundToInt() - keyboardPx * keyboardFollow.value).roundToInt().toFloat()
    }
    // For its own fields the page ends at the keyboard, so that Gecko can scroll them into view. The
    // smaller of the two ends of the keyboard animation resizes the page once, while the keyboard
    // covers the area: after it has opened and before it closes.
    val isKeyboardClosing = WindowInsets.imeAnimationTarget.getBottom(density) == 0
    var isKeyboardForAddress by remember { mutableStateOf(false) }
    LaunchedEffect(state.isAddressBarFocused, isKeyboardClosing) {
        if (!state.isAddressBarFocused && !isKeyboardClosing) {
            // It is about to close, unless a page field has taken it over.
            delay(KEYBOARD_HANDOVER_MS)
        }
        isKeyboardForAddress = state.isAddressBarFocused
    }
    val find = state.findInPage?.takeUnless { state.isFullScreen }
    val isFinding = find != null
    BackHandler(enabled = isFinding) { onIntent(BrowserIntent.CloseFindInPage) }
    var findBarHeightPx by remember { mutableIntStateOf(0) }
    val pageKeyboardPx = if (isCovered || state.isAddressBarFocused || isKeyboardForAddress) {
        0
    } else {
        min(
            WindowInsets.imeAnimationSource.getBottom(density),
            WindowInsets.imeAnimationTarget.getBottom(density),
        )
    }
    // While the find bar is open the page ends above it, so that no match can lie behind it.
    val barPx = if (isFinding) (findBarHeightPx - navigationInsetPx).coerceAtLeast(0) else 0
    val pageBottomPx = barPx + max(pageKeyboardPx, if (state.isFullScreen) 0 else navigationInsetPx)
    val isChromeBehindKeyboard by rememberUpdatedState(pageKeyboardPx > navigationInsetPx)
    // A screen reader's scroll gesture would hide the controls from its user.
    val isTouchExploring by rememberTouchExploration()
    val canChromeMove = !state.isFullScreen && !state.isAddressBarFocused && !isTouchExploring && !isFinding

    // A blank tab has nothing to show but the native screen.
    val isBlankTab = !state.hasPage && state.url.isBlank() && state.title.isBlank()

    LaunchedEffect(chromeHeightPx, navigationInsetPx) {
        chrome.updateCollapsible(chromeHeightPx - navigationInsetPx)
    }

    // A new page, another tab, editing and the end of page fullscreen start with a visible chrome.
    LaunchedEffect(
        state.url,
        state.tabManagerState.activeTabId,
        state.isAddressBarFocused,
        state.isFullScreen,
        isTouchExploring,
        isFinding,
    ) {
        chrome.show()
    }

    // Gecko keeps the page layout stable around the tallest chrome, and moves only the elements
    // fixed to the page bottom. The order matters: setting the maximum resets the clipping to 0.
    // Gecko does not support a toolbar taller than the page, as with a keyboard in landscape.
    val hasToolbar = !state.isFullScreen && !isFinding && viewportHeightPx > chrome.collapsiblePx
    val toolbarHeightPx = if (hasToolbar) chrome.collapsiblePx else 0
    LaunchedEffect(geckoView, toolbarHeightPx) {
        geckoView.setDynamicToolbarMaxHeight(toolbarHeightPx)
        if (toolbarHeightPx > 0) {
            snapshotFlow {
                // Behind the keyboard the chrome covers nothing of the page, as when it is hidden.
                if (isChromeBehindKeyboard) -toolbarHeightPx else chrome.verticalClippingPx
            }.collect(geckoView::setVerticalClipping)
        }
    }

    if (cover != BrowserCover.FULL) OpaqueNavigationAreaEffect()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        BrowserViewport(
            geckoView = geckoView,
            onChromeScroll = { delta -> if (canChromeMove) chrome.scrollBy(delta) },
            onChromeSettle = { fling -> if (canChromeMove) chrome.settle(fling) },
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (state.isFullScreen) Modifier else Modifier.windowInsetsPadding(pageInsets),
                )
                .padding(bottom = with(density) { pageBottomPx.toDp() })
                .onSizeChanged { viewportHeightPx = it.height },
            isCovered = isCovered,
        )

        // Everything drawn over the page keeps clear of the chrome.
        val overlayModifier = Modifier
            .fillMaxSize()
            .padding(bottom = if (state.isFullScreen) 0.dp else chromeHeight)
        if (isBlankTab && !state.isLoading && !state.isInitializing) {
            NewTabScreen(
                policy = state.protectionPolicy,
                onShowProtection = { onIntent(BrowserIntent.OpenProtectionPanel) },
                favourites = state.favourites,
                onOpenFavourite = { onIntent(BrowserIntent.OpenFavourite(it)) },
                modifier = overlayModifier,
            )
        }
        if (state.isInitializing) {
            BlocklistInitOverlay(
                message = state.initializingMessage,
                progress = state.initializingProgress,
                listName = state.initializingListName,
                canSkip = state.canSkipInitialization,
                onSkip = { onIntent(BrowserIntent.SkipBlocklistRefresh) },
                canRetry = state.canRetryInitialization,
                onRetry = { onIntent(BrowserIntent.RetryBlocklistRefresh) },
                modifier = overlayModifier,
            )
        }

        if (!state.isFullScreen) {
            if (find != null) {
                // Not measured as the chrome: Gecko lays out pages around the height of that one.
                FindInPageBar(
                    state = find,
                    navigationInset = navigationInset,
                    sideInsets = steadyInsets.only(WindowInsetsSides.Horizontal),
                    onIntent = onIntent,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .onSizeChanged { findBarHeightPx = it.height }
                        .graphicsLayer {
                            val keyboardPx =
                                if (isCovered) 0 else keyboardInset.getBottom(density) - navigationInsetPx
                            translationY = -keyboardPx.coerceAtLeast(0).toFloat()
                        },
                )
            } else {
                BrowserBottomChrome(
                    state = state,
                    navigationInset = navigationInset,
                    sideInsets = steadyInsets.only(WindowInsetsSides.Horizontal),
                    onIntent = onIntent,
                    onShowTabSwitcher = onShowTabSwitcher,
                    onOpenFavourites = {
                        onIntent(BrowserIntent.AddressBarFocusChanged(false))
                        onIntent(BrowserIntent.FavouritesOpened)
                        areFavouritesOpen = true
                    },
                    onOpenMenu = {
                        onIntent(BrowserIntent.AddressBarFocusChanged(false))
                        isMenuOpen = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .onSizeChanged { chromeHeightPx = it.height }
                        .graphicsLayer { translationY = chromeTranslation() },
                )
            }

            // Drawn over the chrome, which slides behind the navigation area.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(navigationInset)
                    // The hidden chrome lies behind it and must not be tapped.
                    .pointerInput(Unit) {}
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            )

        }
    }

    // What follows opens in windows above the whole app: over another screen it would be out of
    // place, so it waits for the browser to be in front again. The one exception is a sheet that
    // has opened a page of the settings: it slides down while that page rises.
    var isPanelLeaving by remember { mutableStateOf(false) }
    var isMenuLeaving by rememberSaveable { mutableStateOf(false) }
    var isContextMenuLeaving by remember { mutableStateOf(false) }

    val policy = state.protectionPolicy
    if (state.isProtectionPanelVisible && !state.isFullScreen && policy != null &&
        (!isCovered || isPanelLeaving)
    ) {
        ProtectionSummarySheet(
            policy = policy,
            address = state.url,
            onOpenSettings = { page ->
                // A second tap on the way down must not open a second page.
                if (!isPanelLeaving) {
                    isPanelLeaving = true
                    onNavigateToSettings(page)
                }
            },
            onDismiss = {
                isPanelLeaving = false
                onIntent(BrowserIntent.CloseProtectionPanel)
            },
            isLeaving = isPanelLeaving,
        )
    }

    if (isMenuOpen && !state.isFullScreen && (!isCovered || isMenuLeaving)) {
        // An entry that leads away from the menu closes it first.
        fun leaving(action: () -> Unit): () -> Unit = {
            if (!isMenuLeaving) {
                isMenuOpen = false
                action()
            }
        }
        BrowserMenuSheet(
            model = BrowserMenuModel(
                hasPage = !isBlankTab,
                canGoBack = state.canGoBack,
                canGoForward = state.canGoForward,
                isDesktopSite = state.isDesktopSite,
                textSizePercent = state.textSizePercent,
                canReopenClosedTab = state.canReopenClosedTab,
            ),
            actions = BrowserMenuActions(
                onBack = leaving { onIntent(BrowserIntent.GoBack) },
                onForward = leaving { onIntent(BrowserIntent.GoForward) },
                onReload = leaving { onIntent(BrowserIntent.Reload) },
                onFindInPage = leaving { onIntent(BrowserIntent.OpenFindInPage) },
                onDesktopSiteChanged = { onIntent(BrowserIntent.DesktopSiteChanged(it)) },
                onTextSizeStepped = { onIntent(BrowserIntent.TextSizeStepped(it)) },
                onReopenClosedTab = leaving { onIntent(BrowserIntent.ReopenClosedTab) },
                onOpenSettings = {
                    if (!isMenuLeaving) {
                        isMenuLeaving = true
                        onNavigateToSettings(SettingsPage.HOME)
                    }
                },
            ),
            onDismiss = {
                isMenuOpen = false
                isMenuLeaving = false
            },
            isLeaving = isMenuLeaving,
        )
    }

    val contextMenuTarget = state.contextMenuTarget
    if (contextMenuTarget != null && (!isCovered || isContextMenuLeaving)) {
        ContextMenuBottomSheet(
            target = contextMenuTarget,
            isSingleTab = state.isSingleTab,
            areClipboardActionsEnabled = state.areClipboardActionsEnabled,
            actions = ContextMenuActions(
                onOpenLinkInNewTab = onOpenLinkInNewTab,
                onOpenLinkHere = onOpenLinkHere,
                onCopyLink = onCopyLink,
                onChangeLevel = {
                    if (!isContextMenuLeaving) {
                        isContextMenuLeaving = true
                        onNavigateToSettings(SettingsPage.LEVEL)
                    }
                },
            ),
            onDismiss = {
                isContextMenuLeaving = false
                onDismissContextMenu()
            },
            isLeaving = isContextMenuLeaving,
        )
    }

    if (isCovered) return

    if (areFavouritesOpen && !state.isFullScreen) {
        FavouritesSheet(
            favourites = state.favourites,
            isPageSaved = if (state.canBeFavourite) state.isFavourite else null,
            onTogglePage = { onIntent(BrowserIntent.ToggleFavourite) },
            onOpen = {
                areFavouritesOpen = false
                onIntent(BrowserIntent.OpenFavourite(it))
            },
            onRemove = { onIntent(BrowserIntent.RemoveFavourite(it)) },
            onDismiss = { areFavouritesOpen = false },
        )
    }

    state.activePrompt?.let { prompt ->
        BrowserPromptDialog(
            prompt = prompt,
            onResponse = { response ->
                onIntent(BrowserIntent.PromptAnswered(prompt.id, response))
            },
        )
    }
}

/**
 * Stops the system from drawing its own scrim over three-button navigation: the browser colors
 * that area itself.
 */
@Composable
private fun OpaqueNavigationAreaEffect() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val wasEnforced = window.isNavigationBarContrastEnforced
        window.isNavigationBarContrastEnforced = false
        onDispose { window.isNavigationBarContrastEnforced = wasEnforced }
    }
}
