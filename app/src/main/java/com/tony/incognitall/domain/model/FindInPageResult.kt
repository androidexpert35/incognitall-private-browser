package com.tony.incognitall.domain.model

/**
 * Where a search in the visible page stands.
 *
 * @property currentMatch Position of the selected match, starting at 1; 0 when nothing matches.
 * @property matchCount Number of matches, or `null` when the page has too many to count.
 */
data class FindInPageResult(val currentMatch: Int, val matchCount: Int?) {
    /** `true` when the page does not contain the text. */
    val isEmpty: Boolean get() = currentMatch == 0
}
