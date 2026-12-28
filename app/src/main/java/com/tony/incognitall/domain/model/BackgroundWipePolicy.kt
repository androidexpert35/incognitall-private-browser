package com.tony.incognitall.domain.model

/**
 * Describes when the session coordinator performs its terminal wipe after the application
 * leaves the foreground.
 *
 * Modelled as a sealed hierarchy rather than a sentinel `Long` so that "wipe immediately" and
 * "never wipe automatically" can never be confused: a plain `0L` previously meant *disabled*,
 * and [ProtectionLevel.MAXIMUM] needs the opposite meaning.
 */
sealed interface BackgroundWipePolicy {

    /** Wipes as soon as the application is backgrounded, without any timer. */
    data object Immediate : BackgroundWipePolicy

    /**
     * Wipes once the application has stayed outside the foreground for [timeoutMillis].
     *
     * @property timeoutMillis Strictly positive delay before the terminal wipe runs.
     */
    data class After(val timeoutMillis: Long) : BackgroundWipePolicy {
        init {
            require(timeoutMillis > 0L) { "Background wipe timeout must be positive" }
        }
    }

    /** Never wipes on backgrounding. Only the user can choose it. */
    data object Disabled : BackgroundWipePolicy
}
