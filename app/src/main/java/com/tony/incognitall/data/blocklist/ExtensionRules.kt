package com.tony.incognitall.data.blocklist

/**
 * The filter lists as the built-in extension reads them: one rule on each line.
 *
 * Ads and cookie notices stay apart because each has its own switch, and because cookie notices
 * stay visible on the sites of the allowlist.
 *
 * @property adNetwork Rules that refuse requests to advertisers and trackers.
 * @property cookieNetwork Rules that refuse requests of cookie notices.
 * @property adCosmetic Rules that hide ads in a page.
 * @property cookieCosmetic Rules that hide cookie notices in a page.
 */
data class ExtensionRules(
    val adNetwork: String,
    val cookieNetwork: String,
    val adCosmetic: String,
    val cookieCosmetic: String,
)
