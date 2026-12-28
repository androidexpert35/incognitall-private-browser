package com.tony.incognitall.domain.model

/** Sizes the user can give the text of pages, in percent of the size a site asks for. */
object TextSize {
    const val DEFAULT = 100
    const val MIN = 50
    const val MAX = 200
    const val STEP = 10

    /**
     * Returns the allowed size closest to [percent].
     *
     * @param percent Any number, for example one stored by another version.
     */
    fun nearest(percent: Int): Int =
        (percent.coerceIn(MIN, MAX) + STEP / 2) / STEP * STEP
}
