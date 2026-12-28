package com.tony.incognitall.presentation.screen.browser.components

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController

/** Finger travel after which a drag counts as scrolling, again after each change of direction. */
private val ScrollSlop = 12.dp

/** Finger speed per second from which a release counts as a fling. */
private val FlingSpeed = 300.dp

/**
 * Hosts the page and reports the scroll gestures that move the bottom chrome.
 *
 * @param geckoView Stable GeckoView instance owned outside Compose and attached here.
 * @param onChromeScroll Called with the finger movement in pixels, negative when it moves up.
 * @param onChromeSettle Called when the gesture ends, with the sign of its fling or 0.
 * @param isCovered Whether another screen covers the page. The view then takes no focus and is hidden
 * from screen readers: Compose cannot do either for a view that it hosts.
 */
// The listener only watches gestures for the bar; GeckoView keeps its own click handling.
@SuppressLint("ClickableViewAccessibility")
@Composable
internal fun BrowserViewport(
    geckoView: GeckoView,
    onChromeScroll: (Float) -> Unit,
    onChromeSettle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isCovered: Boolean = false,
) {
    val currentGeckoView by rememberUpdatedState(geckoView)
    val attachedGeckoView = remember(geckoView) { geckoView }
    val currentOnScroll by rememberUpdatedState(onChromeScroll)
    val currentOnSettle by rememberUpdatedState(onChromeSettle)
    val density = LocalDensity.current

    DisposableEffect(attachedGeckoView, density) {
        val listener = PageTouchListener(
            geckoView = attachedGeckoView,
            slopPx = with(density) { ScrollSlop.toPx() },
            flingSpeedPx = with(density) { FlingSpeed.toPx() },
            onScroll = { currentOnScroll(it) },
            onSettle = { currentOnSettle(it) },
        )
        attachedGeckoView.setOnTouchListener(listener)
        onDispose {
            attachedGeckoView.setOnTouchListener(null)
            listener.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            attachedGeckoView.detachFromParent()
            attachedGeckoView
        },
        update = { view ->
            if (view !== currentGeckoView) {
                currentGeckoView.detachFromParent()
            }
            view.isFocusable = !isCovered
            view.isFocusableInTouchMode = !isCovered
            view.importantForAccessibility = if (isCovered) {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }
        },
    )
}

/**
 * Passes touches on to Gecko and turns one-finger drags into chrome movements.
 *
 * The chrome hides only while the page itself scrolls. On a page that fits the screen, or inside a
 * map or a scrolling box, hiding it would uncover an area that the page does not fill. Pulling
 * down always brings it back, so it can never be lost.
 */
// The listener only watches gestures for the bar; GeckoView keeps its own click handling.
@SuppressLint("ClickableViewAccessibility")
private class PageTouchListener(
    private val geckoView: GeckoView,
    private val slopPx: Float,
    private val flingSpeedPx: Float,
    private val onScroll: (Float) -> Unit,
    private val onSettle: (Int) -> Unit,
) : View.OnTouchListener {

    private var gesture = 0
    private var isPageScrolling = false
    private var isTracking = false
    private var hasMoved = false
    private var lastY = 0f
    private var initialViewTop = 0f
    private var lastDirection = 0f
    private var remainingSlopPx = slopPx
    private var velocityTracker: VelocityTracker? = null

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                start(event)
                return true
            }

            // A second finger zooms: leave the chrome where it is.
            MotionEvent.ACTION_POINTER_DOWN -> finish(flingDirection = 0)
            MotionEvent.ACTION_MOVE -> if (isTracking) move(event)
            MotionEvent.ACTION_UP -> if (isTracking) {
                track(event)
                finish(flingDirection())
            }

            MotionEvent.ACTION_CANCEL -> finish(flingDirection = 0)
        }
        // GeckoView handles every touch but the first itself.
        return false
    }

    fun release() {
        velocityTracker?.recycle()
        velocityTracker = null
        isTracking = false
        gesture++
    }

    private fun start(event: MotionEvent) {
        release()
        velocityTracker = VelocityTracker.obtain()
        initialViewTop = event.rawY - event.y
        track(event)
        isTracking = true
        isPageScrolling = false
        hasMoved = false
        lastY = event.rawY
        lastDirection = 0f
        remainingSlopPx = slopPx

        // Same as GeckoView's own handling, but it also tells what the drag will scroll.
        val current = gesture
        geckoView.onTouchEventForDetailResult(event).accept { result ->
            if (current == gesture && result != null) {
                isPageScrolling = result.scrollsPageVertically()
            }
        }
    }

    private fun move(event: MotionEvent) {
        track(event)
        val y = event.rawY
        val delta = y - lastY
        lastY = y
        if (delta == 0f) return
        if (delta.sign != lastDirection) {
            lastDirection = delta.sign
            remainingSlopPx = slopPx
        }
        val consumed = min(abs(delta), remainingSlopPx)
        remainingSlopPx -= consumed
        val travel = abs(delta) - consumed
        if (travel > 0f && canMoveChrome(delta.sign)) {
            hasMoved = true
            onScroll(delta.sign * travel)
        }
    }

    private fun finish(flingDirection: Int) {
        if (!isTracking) return
        release()
        if (hasMoved) onSettle(flingDirection)
    }

    private fun flingDirection(): Int {
        val tracker = velocityTracker ?: return 0
        tracker.computeCurrentVelocity(1000)
        val speed = tracker.yVelocity
        return if (abs(speed) >= flingSpeedPx && canMoveChrome(speed.sign)) speed.sign.toInt() else 0
    }

    private fun canMoveChrome(direction: Float): Boolean = direction > 0f || isPageScrolling

    /** A constant origin preserves velocity. Only copy if the viewport moved since touch-down. */
    private fun track(event: MotionEvent) {
        val tracker = velocityTracker ?: return
        val y = event.rawY - initialViewTop
        if (y == event.y) {
            tracker.addMovement(event)
            return
        }
        val adjusted = MotionEvent.obtain(event)
        try {
            adjusted.setLocation(event.x, y)
            tracker.addMovement(adjusted)
        } finally {
            adjusted.recycle()
        }
    }
}

private fun PanZoomController.InputResultDetail.scrollsPageVertically(): Boolean {
    val vertical = PanZoomController.SCROLLABLE_FLAG_TOP or PanZoomController.SCROLLABLE_FLAG_BOTTOM
    return handledResult() == PanZoomController.INPUT_RESULT_HANDLED &&
        scrollableDirections() and vertical != 0
}

private fun GeckoView.detachFromParent() {
    (parent as? ViewGroup)?.removeView(this)
}
