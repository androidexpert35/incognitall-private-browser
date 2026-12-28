package com.tony.incognitall.presentation.viewmodel.browser

import androidx.compose.runtime.Immutable
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.TabManagerState
import com.tony.incognitall.domain.model.TextSize
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Represents the complete render state for the main private browser screen.
 *
 * @property url URL currently displayed by the browser engine, or empty before navigation starts.
 * @property title Page title reported by the engine, or empty before a title is available.
 * @property hasPage `true` once the active tab has held a page, which the New tab screen must not
 *           cover even without an address or a title.
 * @property isLoading `true` while the engine is loading the current page.
 * @property progress Current page-load progress in the inclusive range 0..100.
 * @property canGoBack `true` when backward navigation is currently possible.
 * @property canGoForward `true` when forward navigation is currently possible.
 * @property addressBarText Current address-bar text shown to the user.
 * @property isAddressBarFocused `true` while the address bar is actively being edited.
 * @property sessionActive `true` after the incognito session has been started successfully.
 * @property tabManagerState Snapshot of all open tabs and the active tab ID.
 * @property isTabSwitcherVisible `true` while the tab-switcher destination is on the back stack.
 * @property activePrompt Question the current page is asking, or `null` when there is none.
 * @property contextMenuTarget The element the user long-pressed, or `null` when no context menu
 *           is active. Setting this to non-null causes the context-menu bottom sheet to appear.
 * @property isInitializing `true` during the first-launch blocklist download that must complete
 *           before the browser session can start, or during an optional stale-list refresh.
 * @property initializingMessage Human-readable status message shown below the progress indicator
 *           during initialisation.
 * @property initializingProgress Approximate whole-sequence completion percentage, or `null`
 *           when the startup refresh is still indeterminate.
 * @property initializingListName Human-readable name of the list currently being refreshed.
 * @property canSkipInitialization `true` when cached lists are already available and the user
 *           may skip the refresh without weakening baseline protection.
 * @property canRetryInitialization `true` while startup is waiting after a failed download of
 *           lists the browser cannot run without, so the user may start a new attempt.
 * @property protectionState Shield posture derived from [protectionPolicy].
 * @property blockedRequestsCount Number of network requests blocked on the current page.
 *           Shown in the shield tooltip on long-press. Reset to 0 on every new navigation.
 * @property protectionLevel Active user-selected protection level, shown in the shield panel.
 * @property protectionPolicy Policy the protection summary describes; `null` until it is known.
 * @property areClipboardActionsEnabled `true` when the active level permits copy actions. `false`
 *           hides the context-menu copy entries and makes the copy handler a no-op.
 * @property isProtectionPanelVisible `true` while the attached shield panel is visible.
 * @property isFullScreen `true` while the active page occupies the full screen (e.g. a video
 *           player in full-screen mode). When `true` the browser chrome is hidden and the host
 *           Activity hides the system status and navigation bars.
 * @property isDynamicToolbarVisible `true` while Gecko requests the browser chrome to remain
 *           expanded. `false` means the top and bottom bars should collapse their height to zero
 *           during downward page scrolling.
 * @property textSizePercent Text size of all pages.
 * @property findInPage State of the find bar, or `null` while it is closed.
 * @property favourites Pages the user saved, newest first.
 * @property tabSwitcherSearchQuery Current query typed into the tab switcher's search field.
 * @property tabSwitcherUiModel Fully derived render state for the tab switcher screen.
 */
@Immutable
data class BrowserUiState(
    val url: String = "",
    val title: String = "",
    val hasPage: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val addressBarText: String = "",
    val isAddressBarFocused: Boolean = false,
    val sessionActive: Boolean = false,
    val tabManagerState: TabManagerState = TabManagerState(
        tabs = emptyList(),
        activeTabId = null,
    ),
    val isTabSwitcherVisible: Boolean = false,
    val contextMenuTarget: ContextMenuTarget? = null,
    val activePrompt: BrowserPrompt? = null,
    val isInitializing: Boolean = false,
    val initializingMessage: String = "",
    val initializingProgress: Int? = null,
    val initializingListName: String = "",
    val canSkipInitialization: Boolean = false,
    val canRetryInitialization: Boolean = false,
    val protectionState: BrowserProtectionState? = null,
    val blockedRequestsCount: Int = 0,
    val protectionLevel: ProtectionLevel = ProtectionLevel.default,
    val protectionPolicy: ProtectionPolicy? = null,
    val areClipboardActionsEnabled: Boolean = true,
    val isProtectionPanelVisible: Boolean = false,
    val isFullScreen: Boolean = false,
    val isDynamicToolbarVisible: Boolean = true,
    val textSizePercent: Int = TextSize.DEFAULT,
    val findInPage: FindInPageUiState? = null,
    val favourites: ImmutableList<Favourite> = persistentListOf(),
    val tabSwitcherSearchQuery: String = "",
    val tabSwitcherUiModel: TabSwitcherUiModel = TabSwitcherUiModel(),
) {
    /** Whether a closed tab can be opened again now; `null` at a level that remembers none. */
    val canReopenClosedTab: Boolean?
        get() = protectionPolicy?.takeIf { it.closedTabMemoryEnabled }?.let { policy ->
            tabManagerState.canReopenClosedTab && tabManagerState.tabCount < policy.maxTabs
        }

    /** Whether the active level keeps a single tab, so that nothing opens in another one. */
    val isSingleTab: Boolean
        get() = protectionPolicy?.maxTabs == 1

    /** Whether the visible page can be saved. */
    val canBeFavourite: Boolean
        get() = Favourite.isSupported(url)

    /** `true` while the visible page is one of the [favourites]. */
    val isFavourite: Boolean
        get() = favourites.any { it.url == url }

    /** `true` while the visible tab asks sites for their desktop version. */
    val isDesktopSite: Boolean
        get() = tabManagerState.tabs.any { it.id == tabManagerState.activeTabId && it.isDesktopSite }
}
