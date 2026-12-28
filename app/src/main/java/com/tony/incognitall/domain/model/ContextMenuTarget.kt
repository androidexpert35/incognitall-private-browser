package com.tony.incognitall.domain.model

/**
 * Represents the element a user long-pressed inside the browser viewport.
 *
 * Emitted by [com.tony.incognitall.domain.repository.BrowserEngine.contextMenuTarget] when
 * GeckoView fires its `onContextMenu` callback. Null on that flow means no context menu
 * is currently active.
 */
sealed class ContextMenuTarget {

    /**
     * A plain hyperlink with no associated image.
     *
     * @property url The `href` of the anchor element.
     */
    data class Link(val url: String) : ContextMenuTarget()

    /**
     * A standalone image that is not wrapped in a hyperlink.
     *
     * @property url The `src` of the image element.
     */
    data class Image(val url: String) : ContextMenuTarget()

    /**
     * An image that is also wrapped inside a hyperlink.
     *
     * @property linkUrl The `href` of the enclosing anchor element.
     * @property imageUrl The `src` of the image element.
     */
    data class LinkAndImage(
        val linkUrl: String,
        val imageUrl: String,
    ) : ContextMenuTarget()
}
