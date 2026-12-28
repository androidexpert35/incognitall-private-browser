package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.Favourite
import kotlinx.coroutines.flow.StateFlow

/** Keeps the pages the user explicitly saved. They are encrypted on disk and outlive a wipe. */
interface FavouritesRepository {

    /** The saved pages, newest first. Empty until [load] has run. */
    val favourites: StateFlow<List<Favourite>>

    /**
     * Reads the saved pages. Data that can never be decrypted again counts as no favourites.
     *
     * @throws Exception when they cannot be read now but may be later.
     */
    suspend fun load()

    /**
     * Saves a page as the newest one. A page saved before is replaced.
     *
     * @param favourite A page whose address [Favourite.isSupported] accepts.
     * @return `false` when [Favourite.MAX_COUNT] pages are saved already.
     * @throws Exception when it could not be stored; the saved pages are then unchanged.
     */
    suspend fun add(favourite: Favourite): Boolean

    /**
     * Forgets a page.
     *
     * @param url Its exact address.
     * @throws Exception when the change could not be stored; the saved pages are then unchanged.
     */
    suspend fun remove(url: String)
}
