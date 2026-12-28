package com.tony.incognitall.domain.model

/**
 * A page the user chose to keep across sessions.
 *
 * @property url Exact address of the page, which also identifies the favourite.
 * @property title Title the page had when it was saved; may be blank.
 */
data class Favourite(
    val url: String,
    val title: String,
) {
    companion object {
        /** Most favourites that can be kept. */
        const val MAX_COUNT = 200

        /**
         * @param url Address of a page.
         * @return `true` for web pages. Other addresses mean nothing in a later session.
         */
        fun isSupported(url: String): Boolean =
            url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
    }
}
