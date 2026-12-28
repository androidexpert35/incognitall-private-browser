package com.tony.incognitall.domain.repository

/**
 * Clears sensitive clipboard contents without exposing Android framework types to domain code.
 */
interface ClipboardController {

    /** Removes the current primary clipboard entry, if one exists. */
    fun clearPrimaryClip()
}
