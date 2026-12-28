package com.tony.incognitall.presentation.ui.theme

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.FontScaling
import androidx.compose.ui.unit.dp

/** Width of the mockup: inside [ProportionalDensity] one mockup px is one dp or sp. */
private const val REFERENCE_WIDTH_DP = 390f

/** Scale of a 320 dp screen; the UI does not shrink further. */
private const val MIN_SCALE = 0.82f

/** Tablets and unfolded foldables keep the system density. */
private const val LARGE_SCREEN_WIDTH_DP = 600

private val MinimumTouchTarget = 48.dp

/** The density installed by the closest [ProportionalDensity], so it is never applied twice. */
private val LocalProportionalDensity = staticCompositionLocalOf<Density?> { null }

/**
 * Factor applied to the system density.
 *
 * @param smallestWidthDp the smallest screen width, so that landscape does not enlarge the UI.
 */
internal fun proportionalScale(smallestWidthDp: Int): Float =
    if (smallestWidthDp <= 0 || smallestWidthDp >= LARGE_SCREEN_WIDTH_DP) {
        1f
    } else {
        (smallestWidthDp / REFERENCE_WIDTH_DP).coerceAtLeast(MIN_SCALE)
    }

/**
 * Lays out [content] as on the 390 dp wide mockup, whatever the screen's dp width.
 *
 * The font size chosen by the user is kept. Material's minimum touch target stays at 48 real dp
 * when the UI shrinks. Dialogs, popups and sheets open their own window with the system density,
 * so their content must be wrapped again. Inside an already scaled composition this does nothing,
 * also when only the font scale was changed there (a bar capping it, for example).
 *
 * @param maxScale upper bound for content whose container has a fixed real size.
 * @param content UI written in mockup units.
 */
@Composable
fun ProportionalDensity(
    maxScale: Float = Float.MAX_VALUE,
    content: @Composable () -> Unit,
) {
    val current = LocalDensity.current
    if (current.density == LocalProportionalDensity.current?.density) {
        content()
        return
    }
    val scale = proportionalScale(LocalConfiguration.current.smallestScreenWidthDp)
        .coerceAtMost(maxScale)
    val scaled = ScaledDensity(current.density * scale, current)
    val minimumTarget = if (scale < 1f) {
        MinimumTouchTarget / scale
    } else {
        LocalMinimumInteractiveComponentSize.current
    }
    val viewConfiguration = LocalViewConfiguration.current
    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalProportionalDensity provides scaled,
        LocalMinimumInteractiveComponentSize provides minimumTarget,
        LocalViewConfiguration provides ScaledViewConfiguration(minimumTarget, viewConfiguration),
        content = content,
    )
}

/** Largest font scale a bar with a fixed height can show. */
private const val MAX_BAR_FONT_SCALE = 1.3f

/** Limits the user's font size to 1.3 for [content] in a bar with a fixed height. */
@Composable
fun CappedFontScale(content: @Composable () -> Unit) {
    val current = LocalDensity.current
    if (current.fontScale <= MAX_BAR_FONT_SCALE) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides Density(current.density, MAX_BAR_FONT_SCALE),
            content = content,
        )
    }
}

/**
 * Keeps a row at least 48 real dp high. For rows with a smaller minimum of their own, such as
 * menu items: stacked rows cannot rely on an enlarged touch area, which their neighbour wins.
 */
@Composable
fun Modifier.minimumTouchHeight(): Modifier =
    heightIn(min = LocalMinimumInteractiveComponentSize.current)

/**
 * [base] with another [density]. Font scaling stays delegated to [base], which keeps the
 * non-linear curve Android applies to large font sizes.
 */
private data class ScaledDensity(
    override val density: Float,
    private val base: Density,
) : Density, FontScaling by base

/** [base] with the touch area of small clickables kept at 48 real dp. */
private data class ScaledViewConfiguration(
    private val minimumTarget: Dp,
    private val base: ViewConfiguration,
) : ViewConfiguration by base {
    override val minimumTouchTargetSize: DpSize
        get() = DpSize(minimumTarget, minimumTarget)
}
