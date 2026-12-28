package com.tony.incognitall.presentation.screen.settings.components

import androidx.annotation.StringRes
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.SearchEngine

/** Name of a cookie policy. */
@StringRes
internal fun CookieBlockingMode.cookieModeRes(): Int = when (this) {
    CookieBlockingMode.STRICT -> R.string.settings_cookie_mode_strict
    CookieBlockingMode.STANDARD -> R.string.settings_cookie_mode_standard
    CookieBlockingMode.DISABLED -> R.string.settings_cookie_mode_disabled
}

/** Name of a search engine. */
@StringRes
internal fun SearchEngine.searchEngineRes(): Int = when (this) {
    SearchEngine.DuckDuckGo -> R.string.settings_search_engine_duckduckgo
    SearchEngine.BraveSearch -> R.string.settings_search_engine_brave
    SearchEngine.Startpage -> R.string.settings_search_engine_startpage
    SearchEngine.Google -> R.string.settings_search_engine_google
    SearchEngine.Yahoo -> R.string.settings_search_engine_yahoo
    SearchEngine.Bing -> R.string.settings_search_engine_bing
}
