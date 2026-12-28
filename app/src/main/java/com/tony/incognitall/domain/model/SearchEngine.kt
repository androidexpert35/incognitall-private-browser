package com.tony.incognitall.domain.model

/**
 * A supported search engine that the user can select as their default.
 *
 * Each subobject is a singleton; use [SearchEngine.all] for the ordered list shown in settings
 * and [SearchEngine.fromKey] to deserialize a persisted preference key.
 *
 * @property queryUrl Base URL to which a percent-encoded search query is appended.
 * @property key Stable, lowercase ASCII identifier stored in DataStore.
 */
sealed class SearchEngine(
    val queryUrl: String,
) {
    abstract val key: String

    /**
     * Privacy-first default. Does not build a search profile or track queries across sessions,
     * aligning with the app's incognito-by-default guarantee.
     */
    data object DuckDuckGo : SearchEngine(
        queryUrl = "https://duckduckgo.com/?q=",
    ) {
        override val key: String = "duckduckgo"
    }

    /** Privacy-preserving search from Brave Software with no personalized results. */
    data object BraveSearch : SearchEngine(
        queryUrl = "https://search.brave.com/search?q=",
    ) {
        override val key: String = "brave_search"
    }

    /** Startpage proxies Google results without exposing the user's identity to Google. */
    data object Startpage : SearchEngine(
        queryUrl = "https://www.startpage.com/search?q=",
    ) {
        override val key: String = "startpage"
    }

    /** Google web search. */
    data object Google : SearchEngine(
        queryUrl = "https://www.google.com/search?q=",
    ) {
        override val key: String = "google"
    }

    /** Yahoo web search. */
    data object Yahoo : SearchEngine(
        queryUrl = "https://search.yahoo.com/search?p=",
    ) {
        override val key: String = "yahoo"
    }

    /** Bing web search from Microsoft. */
    data object Bing : SearchEngine(
        queryUrl = "https://www.bing.com/search?q=",
    ) {
        override val key: String = "bing"
    }

    companion object {
        /** Engine used when no preference has been saved yet. */
        val default: SearchEngine = DuckDuckGo

        /** Ordered list of all supported engines for display in the settings UI. */
        val all: List<SearchEngine> = listOf(DuckDuckGo, BraveSearch, Startpage, Google, Yahoo, Bing)

        /**
         * Restores a [SearchEngine] from a persisted [key].
         *
         * Falls back to [default] when [key] is unknown, preventing a crash on data migration.
         */
        fun fromKey(key: String): SearchEngine = all.firstOrNull { it.key == key } ?: default
    }
}
