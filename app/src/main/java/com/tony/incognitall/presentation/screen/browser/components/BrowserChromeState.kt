package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.tony.incognitall.presentation.ui.theme.MotionTokens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Position of the bottom chrome, which slides down while the page scrolls. The page never moves.
 *
 * [offsetPx] changes on every frame of a scroll: read it only while drawing or in a snapshot flow,
 * never during composition.
 */
@Stable
internal class BrowserChromeState(private val scope: CoroutineScope) {

    /** Distance the chrome travels to disappear: its height above the navigation area. */
    var collapsiblePx by mutableIntStateOf(0)
        private set

    /** How far the chrome has moved down: 0 is fully visible, [collapsiblePx] fully hidden. */
    var offsetPx by mutableFloatStateOf(0f)
        private set

    private var animation: Job? = null

    /**
     * Space at the bottom of the page that the chrome no longer covers, as Gecko expects it: its
     * baseline is the fully visible toolbar, so the value goes from 0 down to -[collapsiblePx].
     */
    val verticalClippingPx: Int
        get() = -offsetPx.roundToInt()

    /** Updates the travel after a layout change. A hidden chrome stays hidden. */
    fun updateCollapsible(heightPx: Int) {
        if (heightPx == collapsiblePx) return
        val wasHidden = collapsiblePx > 0 && offsetPx >= collapsiblePx
        collapsiblePx = heightPx.coerceAtLeast(0)
        moveTo(if (wasHidden) collapsiblePx.toFloat() else offsetPx)
    }

    /** Follows a finger that moved by [fingerDeltaPx]; upwards (negative) hides the chrome. */
    fun scrollBy(fingerDeltaPx: Float) {
        animation?.cancel()
        animation = null
        val current = offsetPx
        if (fingerDeltaPx >= 0f && current == 0f) return
        if (fingerDeltaPx <= 0f && current == collapsiblePx.toFloat()) return
        moveTo(current - fingerDeltaPx)
    }

    /**
     * Completes a gesture, so that the chrome never rests half way.
     *
     * @param flingDirection sign of a fast finger movement at release, 0 without one.
     */
    fun settle(flingDirection: Int) {
        animateTo(settleTarget(flingDirection))
    }

    /** Brings the chrome back. */
    fun show() {
        animateTo(0f)
    }

    internal fun settleTarget(flingDirection: Int): Float {
        val isHiding = when {
            flingDirection != 0 -> flingDirection < 0
            else -> offsetPx > collapsiblePx / 2f
        }
        return if (isHiding) collapsiblePx.toFloat() else 0f
    }

    private fun animateTo(targetPx: Float) {
        animation?.cancel()
        if (abs(offsetPx - targetPx) < 0.5f) {
            moveTo(targetPx)
            return
        }
        animation = scope.launch {
            animate(
                initialValue = offsetPx,
                targetValue = targetPx,
                animationSpec = tween(MotionTokens.DurationShort),
            ) { value, _ -> moveTo(value) }
        }
    }

    private fun moveTo(valuePx: Float) {
        offsetPx = valuePx.coerceIn(0f, collapsiblePx.toFloat())
    }
}

/** Remembers the chrome position for the lifetime of the browser screen. */
@Composable
internal fun rememberBrowserChromeState(): BrowserChromeState {
    val scope = rememberCoroutineScope()
    return remember(scope) { BrowserChromeState(scope) }
}
