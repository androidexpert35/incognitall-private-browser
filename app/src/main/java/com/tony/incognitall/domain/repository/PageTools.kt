package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.FindInPageResult

/** Tools the user applies to the visible page. All calls must happen on the main thread. */
interface PageTools {

    /**
     * Selects a match of [query] in the visible page, scrolls to it and highlights all others.
     * The same query again moves on to the following match.
     *
     * @param query Text to look for; not blank.
     * @param backwards `true` to look towards the start of the page.
     * @return The match reached, or `null` when no page can be searched.
     */
    suspend fun findInPage(query: String, backwards: Boolean): FindInPageResult?

    /**
     * Asks sites for their desktop version in the visible tab, or for the mobile one again, and
     * reloads its page. The choice belongs to that tab: other tabs and new ones, also those the
     * page opens, stay mobile.
     *
     * @param enabled `true` for the desktop version.
     */
    fun setDesktopSite(enabled: Boolean)

    /**
     * Scales the text of every page, open or not.
     *
     * @param percent Size in percent of the size a site asks for.
     */
    fun setTextSize(percent: Int)

    /** Removes selection and highlights from the page searched last, visible or not. */
    fun clearFindInPage()
}
