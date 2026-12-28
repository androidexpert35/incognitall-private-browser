package com.tony.incognitall.presentation.viewmodel.browser

import com.tony.incognitall.domain.model.BrowserPromptResponse

/**
 * Lists all user-driven actions that can change the browser screen state.
 */
sealed interface BrowserIntent {

    /**
     * Updates the in-progress address-bar text while the user is typing.
     *
     * @property text Current raw text inside the address bar.
     */
    data class AddressBarTextChanged(val text: String) : BrowserIntent

    /**
     * Requests navigation using the user's current address-bar input.
     *
     * @property input Raw address-bar text to resolve into either a URL or search.
     */
    data class NavigationRequested(val input: String) : BrowserIntent

    /** Shows the New tab screen in the active tab, one step after the page in its history. */
    data object GoHome : BrowserIntent

    /** The list of favourites is opened. If it could not be read before, it is read again. */
    data object FavouritesOpened : BrowserIntent

    /** Saves the visible page as a favourite, or forgets it if it is one. */
    data object ToggleFavourite : BrowserIntent

    /**
     * Forgets a favourite.
     *
     * @property url Its exact address.
     */
    data class RemoveFavourite(val url: String) : BrowserIntent

    /**
     * Opens a favourite in the active tab.
     *
     * @property url Its exact address.
     */
    data class OpenFavourite(val url: String) : BrowserIntent

    /** Requests backward navigation in the active session history. */
    data object GoBack : BrowserIntent

    /** Requests forward navigation in the active session history. */
    data object GoForward : BrowserIntent

    /** Requests a reload of the current page. */
    data object Reload : BrowserIntent

    /** Requests cancellation of the current in-flight page load. */
    data object StopLoading : BrowserIntent

    /** Requests that the attached protection panel be shown from the shield button. */
    data object OpenProtectionPanel : BrowserIntent

    /** Requests that the attached protection panel be dismissed. */
    data object CloseProtectionPanel : BrowserIntent

    /** Signals that the host activity moved to the background and should pause non-essential work. */
    data object AppBackgrounded : BrowserIntent

    /** Requests an emergency privacy teardown of the running session. */
    data object PanicClose : BrowserIntent

    /**
     * Requests that the optional startup blocklist refresh be interrupted and skipped.
     */
    data object SkipBlocklistRefresh : BrowserIntent

    /**
     * Requests an immediate new attempt after the required startup blocklist download failed.
     */
    data object RetryBlocklistRefresh : BrowserIntent

    /**
     * Requests leaving page-driven full-screen mode after a host configuration change.
     *
     * Used when device rotation should restore the normal browser chrome instead of
     * keeping immersive content active across the new configuration.
     */
    data object ExitFullScreen : BrowserIntent

    /**
     * Updates whether the address bar currently owns input focus.
     *
     * @property focused `true` when the address bar has focus.
     */
    data class AddressBarFocusChanged(val focused: Boolean) : BrowserIntent

    /** Opens the bar that looks for text in the page. */
    data object OpenFindInPage : BrowserIntent

    /** Closes that bar and removes its highlights from the page. */
    data object CloseFindInPage : BrowserIntent

    /**
     * Looks for another text in the page.
     *
     * @property query Text typed so far.
     */
    data class FindInPageQueryChanged(val query: String) : BrowserIntent

    /**
     * Moves to another match of the same text.
     *
     * @property backwards `true` for the previous match.
     */
    data class FindInPageMoved(val backwards: Boolean) : BrowserIntent

    /**
     * Switches the visible tab between the desktop and the mobile version of sites.
     *
     * @property enabled `true` for the desktop version.
     */
    data class DesktopSiteChanged(val enabled: Boolean) : BrowserIntent

    /**
     * Makes the text of pages one step larger or smaller.
     *
     * @property larger `true` for larger text.
     */
    data class TextSizeStepped(val larger: Boolean) : BrowserIntent

    /** Opens the page of the tab closed last again. */
    data object ReopenClosedTab : BrowserIntent

    /**
     * Returns the user's answer to a page prompt.
     *
     * @property promptId Identifier of the prompt being answered.
     * @property response The user's answer.
     */
    data class PromptAnswered(
        val promptId: Long,
        val response: BrowserPromptResponse,
    ) : BrowserIntent
}
