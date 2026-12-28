package com.tony.incognitall.domain.model

/**
 * Cookie-blocking policy mapped to the underlying GeckoView cookie behavior constants.
 *
 * @property geckoCookieBehavior Integer constant understood by
 *           [org.mozilla.geckoview.ContentBlocking.Settings.cookieBehavior].
 */
enum class CookieBlockingMode(val geckoCookieBehavior: Int) {

    /**
     * Blocks all third-party cookies, including non-tracking ones.
     *
     * Maps to `ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY` (value 1).
     */
    STRICT(geckoCookieBehavior = 1),

    /**
     * Blocks only third-party cookies from known trackers while allowing the rest.
     *
     * Maps to `ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS` (value 4).
     */
    STANDARD(geckoCookieBehavior = 4),

    /**
     * Allows all cookies.
     *
     * Maps to `ContentBlocking.CookieBehavior.ACCEPT_ALL` (value 0).
     */
    DISABLED(geckoCookieBehavior = 0);

    companion object {

        /** Returns [STANDARD] when [key] cannot be resolved (for example after migration). */
        val default: CookieBlockingMode = STANDARD

        /** @return The mode whose [name] matches [key], or [default] if not found. */
        fun fromKey(key: String): CookieBlockingMode =
            entries.firstOrNull { it.name == key } ?: default
    }
}
