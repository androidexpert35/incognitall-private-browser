package com.tony.incognitall.presentation.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * Centralizes shared motion durations and curves used across the browser UI.
 */
object MotionTokens {
    const val DurationShort = 180
    const val DurationMedium = 300
    const val DurationLong = 420

    /** A screen arriving over another one. */
    const val DurationScreenEnter = 400

    /** A screen leaving the one below. */
    const val DurationScreenExit = 300

    /** Fast start and long settle of an arriving screen. */
    val EasingScreenEnter: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Curve of a leaving screen. */
    val EasingScreenExit: Easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)
}
