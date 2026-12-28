package com.tony.incognitall.domain.model

import java.util.UUID

/**
 * Represents a single browser tab with its current navigation, loading, and visual state.
 *
 * Instances are immutable snapshots. The presentation layer renders them and never mutates them
 * directly. Blank tabs are represented by empty [url] and [title] strings, not nulls.
 *
 * @property id Unique, stable identifier for this tab across its lifetime.
 * @property url Current URL, or an empty string for a new blank tab.
 * @property title Page title reported by the browser engine, or an empty string before first load.
 * @property isLoading `true` while the engine is actively fetching or rendering a page.
 * @property progress Load progress in the range 0–100, where 100 means fully loaded.
 * @property canGoBack `true` when at least one entry exists behind the current position in history,
 *   or when the tab that opened this one is still there to return to.
 * @property canGoForward `true` when at least one entry exists ahead of the current position in history.
 * @property thumbnailBytes PNG-encoded snapshot of the tab's last visible state, or `null` until
 *   first capture. The Data layer encodes `Bitmap → ByteArray`; the presentation layer decodes
 *   `ByteArray → ImageBitmap` when rendering the tab switcher.
 * @property isHome `true` while the tab shows the New tab screen because the user went Home. The
 *   pages opened before stay in its history.
 */
data class BrowserTab(
    val id: UUID,
    val url: String,
    val title: String,
    val isLoading: Boolean,
    val progress: Int,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val thumbnailBytes: ByteArray? = null,
    val isDesktopSite: Boolean = false,
    val isHome: Boolean = false,
) {
    // ByteArray breaks structural equality — provide explicit implementations.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BrowserTab) return false
        return id == other.id &&
            url == other.url &&
            title == other.title &&
            isLoading == other.isLoading &&
            progress == other.progress &&
            canGoBack == other.canGoBack &&
            canGoForward == other.canGoForward &&
            isDesktopSite == other.isDesktopSite &&
            isHome == other.isHome &&
            thumbnailBytes.contentEquals(other.thumbnailBytes)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + url.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + isLoading.hashCode()
        result = 31 * result + progress
        result = 31 * result + canGoBack.hashCode()
        result = 31 * result + canGoForward.hashCode()
        result = 31 * result + isDesktopSite.hashCode()
        result = 31 * result + isHome.hashCode()
        result = 31 * result + (thumbnailBytes?.contentHashCode() ?: 0)
        return result
    }

    companion object {
        /**
         * Address of the empty document behind the New tab screen. It differs from plain
         * `about:blank`, where a site can move by itself and which must not look like Home.
         */
        const val HOME_URL = "about:blank#home"
    }
}
