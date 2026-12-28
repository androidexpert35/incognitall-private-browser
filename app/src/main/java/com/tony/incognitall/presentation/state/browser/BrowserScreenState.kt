package com.tony.incognitall.presentation.state.browser

import com.tony.coreui.presentation.state.UIState
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import java.util.UUID
import org.mozilla.geckoview.GeckoView

/**
 * Bundles Activity-owned browser screen dependencies passed into the navigation graph.
 *
 * Tab callbacks are surfaced here so that [com.tony.incognitall.presentation.screen.tabswitcher.TabSwitcherScreen]
 * can bind to [com.tony.incognitall.presentation.viewmodel.browser.BrowserViewModel]'s public
 * functions without obtaining a separate ViewModel instance from a different back-stack entry.
 *
 * @property uiState Current browser UI state collected from the ViewModel.
 * @property geckoView Stable GeckoView instance attached inside Compose.
 * @property onIntent Single dispatcher for browser UI events.
 * @property onShowTabSwitcher Navigates to the tab-switcher destination.
 * @property onHideTabSwitcher Pops the tab-switcher destination and returns to the browser.
 * @property onNewTab Opens a blank tab and returns to the browser.
 * @property onCloseTab Closes the tab with the given ID.
 * @property onTabSwitcherSearchChanged Updates the search query used to filter visible tabs.
 * @property onSwitchToTab Activates the tab with the given ID and returns to the browser.
 * @property onNavigateToSettings Navigates to a page of the settings.
 * @property onOpenPrivacyPolicy Shows the privacy policy in the browser.
 * @property onOpenLinkInNewTab Opens the given link URL in a new tab.
 * @property onOpenLinkHere Opens the given link URL in place of the current page.
 * @property onCopyLink Copies the given URL to the system clipboard.
 * @property onDismissContextMenu Closes the context-menu bottom sheet without any action.
 */
data class BrowserScreenState(
    val uiState: UIState<BrowserUiState>,
    val geckoView: GeckoView,
    val onIntent: (BrowserIntent) -> Unit,
    val onShowTabSwitcher: () -> Unit,
    val onHideTabSwitcher: () -> Unit,
    val onNewTab: () -> Unit,
    val onCloseTab: (UUID) -> Unit,
    val onTabSwitcherSearchChanged: (String) -> Unit,
    val onSwitchToTab: (UUID) -> Unit,
    val onNavigateToSettings: (SettingsPage) -> Unit,
    val onOpenPrivacyPolicy: () -> Unit,
    val onOpenLinkInNewTab: (String) -> Unit,
    val onOpenLinkHere: (String) -> Unit,
    val onCopyLink: (String) -> Unit,
    val onDismissContextMenu: () -> Unit,
)
