package com.tony.incognitall.presentation.navigation

import com.tony.coreui.presentation.navigation.route.route

/**
 * Defines the app's typed navigation routes.
 */
object AppRoutes {

    /**
     * Browser destination shown when the app launches.
     */
    val browser = route("browser")

    /**
     * Settings destination reachable from any screen that surfaces a settings entry point.
     */
    val settings = route("settings")

    val settingsLevel = route("settings_level")

    val settingsCookies = route("settings_cookies")

    val settingsWipe = route("settings_wipe")

    val settingsAdblock = route("settings_adblock")

    val settingsSearch = route("settings_search")

    val settingsText = route("settings_text")

    val settingsAbout = route("settings_about")

    /** Introductory guide opened again from the settings. */
    val settingsGuide = route("settings_guide")

    /**
     * Full-screen tab-switcher pushed on top of the browser destination.
     * Back navigation always returns to [browser].
     */
    val tabSwitcher = route("tab_switcher")
}

/** The pages of the settings, each with its own destination. */
enum class SettingsPage {
    HOME, LEVEL, WIPE, COOKIES, ADBLOCK, SEARCH, TEXT, ABOUT, GUIDE;

    /** Destination of this page. */
    val route
        get() = when (this) {
            HOME -> AppRoutes.settings
            LEVEL -> AppRoutes.settingsLevel
            WIPE -> AppRoutes.settingsWipe
            COOKIES -> AppRoutes.settingsCookies
            ADBLOCK -> AppRoutes.settingsAdblock
            SEARCH -> AppRoutes.settingsSearch
            TEXT -> AppRoutes.settingsText
            ABOUT -> AppRoutes.settingsAbout
            GUIDE -> AppRoutes.settingsGuide
        }
}
