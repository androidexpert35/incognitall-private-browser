package com.tony.incognitall.domain.model

/**
 * Discriminates between navigation intents so the browser layer can handle each correctly
 * without exposing URL-construction logic to the presentation layer.
 *
 * Use cases resolve a [NavigationTarget] to a concrete URL before passing it to
 * [com.tony.incognitall.domain.repository.BrowserEngine.navigate].
 */
sealed class NavigationTarget {

    /**
     * Absolute URL that the browser engine must load for this target.
     *
     * URL targets expose their original address directly; search targets expose the
     * fully constructed search URL derived from the raw query text.
     */
    abstract val resolvedUrl: String

    /**
     * A fully-formed URL that the engine should load directly.
     *
     * @property url Absolute URL including scheme (e.g. `https://example.com`).
     */
    data class Url(val url: String) : NavigationTarget() {
        override val resolvedUrl: String = url
    }

    /**
     * A free-text query resolved to a concrete search URL by the domain layer.
     *
     * @property query Raw user input, not yet URL-encoded.
     * @property resolvedUrl Full DuckDuckGo search URL with the query percent-encoded.
     */
    data class Search(
        val query: String,
        override val resolvedUrl: String
    ) : NavigationTarget()
}
