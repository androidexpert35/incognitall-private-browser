package com.tony.incognitall.presentation.viewmodel.settings

import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.presentation.navigation.SettingsPage

/**
 * Describes every user intent and screen lifecycle action handled by [SettingsViewModel].
 */
sealed interface SettingsUiEvent {

    /** Triggers the initial settings-state hydration when the screen starts. */
    data object Initialize : SettingsUiEvent

    /**
     * Persists a newly selected default [engine].
     *
     * @property engine Search engine chosen by the user.
     */
    data class SearchEngineSelected(val engine: SearchEngine) : SettingsUiEvent

    /** Requests back navigation away from the settings screen. */
    data object NavigateBack : SettingsUiEvent

    /** Starts a manual blocklist refresh. */
    data object UpdateListsRequested : SettingsUiEvent

    /** The pending failure message has been shown. */
    data object FailureShown : SettingsUiEvent

    /** Forgets the result of the last list update. */
    data object ListsStatusDismissed : SettingsUiEvent

    /** Enables or disables the adblock engine. */
    data object AdblockToggled : SettingsUiEvent

    /**
     * Persists the selected cookie-blocking [mode].
     *
     * @property mode Cookie policy chosen by the user.
     */
    data class CookieBlockingModeSelected(val mode: CookieBlockingMode) : SettingsUiEvent

    /** Enables or disables Gecko Safe Browsing. */
    data object SafeBrowsingToggled : SettingsUiEvent

    /** Chooses when the session is wiped after leaving the app. */
    data class BackgroundWipeDelaySelected(val delay: BackgroundWipeDelay) : SettingsUiEvent

    /**
     * Shows what [level] would enforce. Applying it is a separate event, because it clears
     * browsing data and reloads every open page.
     *
     * @property level The level the user tapped.
     */
    data class ProtectionLevelSelected(val level: ProtectionLevel) : SettingsUiEvent

    /** Applies the previewed level to the running engine. */
    data object ProtectionLevelChangeConfirmed : SettingsUiEvent

    /** Forgets the previewed level without altering the one in use. */
    data object ProtectionLevelChangeDismissed : SettingsUiEvent

    /**
     * Opens one page of the settings.
     *
     * @property page The page to open.
     */
    data class PageRequested(val page: SettingsPage) : SettingsUiEvent

    /**
     * Applies a size of page text.
     *
     * @property percent The chosen size.
     */
    data class TextSizeSelected(val percent: Int) : SettingsUiEvent

    /** Flips the JavaScript choice of Ultra. */
    data object JavaScriptToggled : SettingsUiEvent

    /** Confirms the pending JavaScript change. */
    data object JavaScriptChangeConfirmed : SettingsUiEvent

    /** Drops the pending JavaScript change. */
    data object JavaScriptChangeDismissed : SettingsUiEvent
}
