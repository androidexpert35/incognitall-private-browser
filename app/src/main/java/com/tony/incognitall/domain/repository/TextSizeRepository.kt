package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.TextSize
import kotlinx.coroutines.flow.StateFlow

/** Holds the text size of pages and keeps it across sessions. It says nothing about browsing. */
interface TextSizeRepository {

    /** Current size in percent; [TextSize.DEFAULT] until [load] has run. */
    val textSize: StateFlow<Int>

    /** Reads the stored size into [textSize]. An unreadable one leaves the default. */
    suspend fun load()

    /**
     * Makes [percent] the current size at once and then stores it.
     *
     * @param percent One of the sizes [TextSize] allows.
     */
    suspend fun save(percent: Int)
}
