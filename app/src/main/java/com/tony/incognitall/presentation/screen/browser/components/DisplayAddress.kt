package com.tony.incognitall.presentation.screen.browser.components

/**
 * What the address bar shows while it is not being edited.
 *
 * @property text the site for web pages, otherwise the address or search text as it is.
 * @property isSite `true` when [text] is a site. The end of a site says whose it is, so that is the
 *   part to keep when space is short; any other text could imitate a site there.
 * @property isInsecure `true` for a page loaded without encryption, which the bar must point out.
 */
internal data class DisplayAddress(
    val text: String,
    val isSite: Boolean = false,
    val isInsecure: Boolean = false,
)

private val WebAddress = Regex("^(?:blob:)?(https?)://([^/?#\\\\]*)", RegexOption.IGNORE_CASE)

/**
 * Reduces a web address to its site, so that a long path or a user name in front of the host
 * cannot pass for another site.
 */
internal fun displayAddress(address: String): DisplayAddress {
    val match = WebAddress.find(address) ?: return DisplayAddress(address)
    val (scheme, authority) = match.destructured
    val site = authority.substringAfterLast('@').removePrefix("www.")
    if (site.isEmpty()) return DisplayAddress(address)
    return DisplayAddress(
        text = site,
        isSite = true,
        isInsecure = scheme.equals("http", ignoreCase = true),
    )
}
