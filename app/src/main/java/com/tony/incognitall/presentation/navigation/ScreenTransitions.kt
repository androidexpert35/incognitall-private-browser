package com.tony.incognitall.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import com.tony.incognitall.presentation.screen.tabswitcher.TabsMotion
import com.tony.incognitall.presentation.ui.theme.MotionTokens
import com.tony.incognitall.presentation.ui.theme.ScreenDim

/** How two screens move when one takes the place of the other. */
enum class ScreenMovement {
    /** The upper screen comes from the bottom edge and goes back down. */
    RISE,

    /** The upper screen comes from the end edge and pushes the one below a little to the start. */
    SLIDE,

    /** Only the list of the tab switcher moves, rising from behind the bottom bar. */
    TABS,

    /** The screens change without moving. */
    NONE,
}

private val browserRoute = AppRoutes.browser.routePattern
private val tabSwitcherRoute = AppRoutes.tabSwitcher.routePattern
private val settingsRoutes = SettingsPage.entries.map { it.route.routePattern }.toSet()

/**
 * Chooses the movement between two destinations, so that every screen comes from where it was
 * called. The answer is the same in both directions.
 *
 * @param initialRoute Route pattern of the destination being left.
 * @param targetRoute Route pattern of the destination being reached.
 * @return The movement, [ScreenMovement.NONE] for a missing or unknown route.
 */
fun screenMovement(initialRoute: String?, targetRoute: String?): ScreenMovement {
    val routes = setOf(initialRoute, targetRoute)
    return when {
        initialRoute == targetRoute -> ScreenMovement.NONE
        browserRoute in routes && tabSwitcherRoute in routes -> ScreenMovement.TABS
        (browserRoute in routes || tabSwitcherRoute in routes) && routes.any { it in settingsRoutes } ->
            ScreenMovement.RISE
        settingsRoutes.containsAll(routes) -> ScreenMovement.SLIDE
        else -> ScreenMovement.NONE
    }
}

/** Share of its size that the screen below travels under a sliding one. */
private const val PARALLAX_DIVISOR = 4

private val MovingCorner = 28.dp

private fun <T> enterSpec() =
    tween<T>(MotionTokens.DurationScreenEnter, easing = MotionTokens.EasingScreenEnter)

private fun <T> exitSpec() =
    tween<T>(MotionTokens.DurationScreenExit, easing = MotionTokens.EasingScreenExit)

/**
 * Which screens lie above and which below in the navigations on display.
 *
 * Kept screen by screen: a navigation that interrupts another one leaves the role of a third
 * screen, still on its way out, as it was.
 */
internal class ScreenRoles {

    private data class Role(val movement: ScreenMovement, val upper: Boolean)

    private val roles = mutableStateMapOf<String, Role>()

    /**
     * Notes the two screens of a navigation that is starting.
     *
     * @param movement How they move.
     * @param upperId Entry id of the screen on top.
     * @param lowerId Entry id of the screen below.
     */
    fun note(movement: ScreenMovement, upperId: String, lowerId: String) {
        roles[upperId] = Role(movement, upper = true)
        roles[lowerId] = Role(movement, upper = false)
    }

    /**
     * Tells whether a screen is the lower one of a movement.
     *
     * @param entryId Entry id of the screen.
     * @return Whether it dims while away from rest.
     */
    fun isCovered(entryId: String): Boolean =
        roles[entryId]?.let { !it.upper && it.movement != ScreenMovement.NONE } ?: false

    /**
     * Gives the movement of a screen that travels over another one.
     *
     * @param entryId Entry id of the screen.
     * @return Its movement, [ScreenMovement.NONE] for a lower or unknown screen.
     */
    fun upperMovement(entryId: String): ScreenMovement =
        roles[entryId]?.takeIf { it.upper }?.movement ?: ScreenMovement.NONE

    /**
     * Gives the movement of the screen that covers another one.
     *
     * @param entryId Entry id of the screen below.
     * @return Its movement, [ScreenMovement.NONE] for an upper or unknown screen.
     */
    fun coveringMovement(entryId: String): ScreenMovement =
        roles[entryId]?.takeIf { !it.upper }?.movement ?: ScreenMovement.NONE

    /**
     * Drops a screen that is no longer on display.
     *
     * @param entryId Entry id of the screen.
     */
    fun forget(entryId: String) {
        roles.remove(entryId)
    }
}

/**
 * Transitions of the navigation graph, and the dimming and corners that go with them.
 *
 * A destination only knows whether it is coming or going, not whether it lies above or below the
 * other one. The transitions note that when the navigation starts, and [Screen] reads it.
 */
internal class ScreenTransitions {

    private val roles = ScreenRoles()

    /**
     * Height of the tab list's bar without a keyboard, as tall as the browser's one. That part of
     * the browser is not dimmed, or the bar fading in over it would seem to flicker.
     */
    var tabsBarHeightPx by mutableIntStateOf(0)

    /**
     * Brings in the screen opened by a forward navigation.
     *
     * @param scope The navigation that is starting.
     * @return Entrance of the target screen.
     */
    fun enter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition =
        with(scope) {
            when (start(upper = targetState)) {
                ScreenMovement.RISE -> slideInVertically(enterSpec<IntOffset>()) { it }
                ScreenMovement.SLIDE -> slideIntoContainer(SlideDirection.Start, enterSpec())
                ScreenMovement.TABS, ScreenMovement.NONE -> EnterTransition.None
            }
        }

    /**
     * Holds or shifts the screen that a forward navigation covers.
     *
     * @param scope The navigation that is starting.
     * @return Exit of the initial screen.
     */
    fun exit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition =
        with(scope) {
            when (start(upper = targetState)) {
                ScreenMovement.RISE, ScreenMovement.TABS ->
                    ExitTransition.KeepUntilTransitionsFinished
                ScreenMovement.SLIDE -> slideOutOfContainer(SlideDirection.Start, enterSpec()) {
                    it / PARALLAX_DIVISOR
                }
                ScreenMovement.NONE -> ExitTransition.None
            }
        }

    /**
     * Brings back the screen that a back navigation uncovers.
     *
     * @param scope The navigation that is starting.
     * @return Entrance of the target screen.
     */
    fun popEnter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition =
        with(scope) {
            when (start(upper = initialState)) {
                ScreenMovement.SLIDE -> slideIntoContainer(SlideDirection.End, exitSpec()) {
                    it / PARALLAX_DIVISOR
                }
                ScreenMovement.RISE, ScreenMovement.TABS, ScreenMovement.NONE ->
                    EnterTransition.None
            }
        }

    /**
     * Takes away the screen closed by a back navigation.
     *
     * @param scope The navigation that is starting.
     * @return Exit of the initial screen.
     */
    fun popExit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition =
        with(scope) {
            when (start(upper = initialState)) {
                ScreenMovement.RISE -> slideOutVertically(exitSpec<IntOffset>()) { it }
                ScreenMovement.SLIDE -> slideOutOfContainer(SlideDirection.End, exitSpec())
                // The screen stays put: its list moves by itself, see [tabsMotion].
                ScreenMovement.TABS -> ExitTransition.KeepUntilTransitionsFinished
                ScreenMovement.NONE -> ExitTransition.None
            }
        }

    /**
     * Movements inside the tab switcher, which does not travel as a whole. Both follow the
     * destination's own transition. Below a settings page that rises over them they stay still.
     *
     * @param scope Animation scope of the tab switcher destination.
     * @param entryId Id of the destination's back stack entry.
     * @return The rise of its list and the crossfade of its bar.
     */
    @Composable
    fun tabsMotion(scope: AnimatedVisibilityScope, entryId: String): TabsMotion {
        fun position(state: EnterExitState): Float {
            val isShown = state == EnterExitState.Visible ||
                roles.coveringMovement(entryId) == ScreenMovement.RISE
            return if (isShown) 1f else 0f
        }
        val list = scope.transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.PostExit) exitSpec() else enterSpec()
            },
            label = "tabsList",
        ) { state -> position(state) }
        // Linear, so that the crossfade lasts as long as the movement.
        val bar = scope.transition.animateFloat(
            transitionSpec = {
                val duration = if (targetState == EnterExitState.PostExit) {
                    MotionTokens.DurationScreenExit
                } else {
                    MotionTokens.DurationScreenEnter
                }
                tween(duration, easing = LinearEasing)
            },
            label = "tabsBar",
        ) { state -> position(state) }
        return remember(list, bar) { TabsMotion({ list.value }, { bar.value }) }
    }

    /**
     * Draws one destination: dimmed while another screen covers it, with round leading corners
     * while it moves over another one. Both follow the destination's own transition and are read
     * only while drawing.
     *
     * @param scope Animation scope of the destination.
     * @param entryId Id of the destination's back stack entry.
     * @param content The screen itself.
     */
    @Composable
    fun Screen(scope: AnimatedVisibilityScope, entryId: String, content: @Composable () -> Unit) {
        val transition = scope.transition
        val dim = transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.PostExit) enterSpec() else exitSpec()
            },
            label = "screenDim",
        ) { state ->
            if (state != EnterExitState.Visible && roles.isCovered(entryId)) 1f else 0f
        }

        DisposableEffect(entryId) {
            onDispose { roles.forget(entryId) }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val moving = transition.currentState != transition.targetState
                    shape = when (if (moving) roles.upperMovement(entryId) else ScreenMovement.NONE) {
                        ScreenMovement.RISE ->
                            RoundedCornerShape(topStart = MovingCorner, topEnd = MovingCorner)
                        ScreenMovement.SLIDE ->
                            RoundedCornerShape(topStart = MovingCorner, bottomStart = MovingCorner)
                        ScreenMovement.TABS, ScreenMovement.NONE -> RectangleShape
                    }
                    clip = shape != RectangleShape
                }
                .drawWithContent {
                    drawContent()
                    if (dim.value > 0f) {
                        // The still bar must look the same below the dimming and above it.
                        val stillBar =
                            if (roles.coveringMovement(entryId) == ScreenMovement.TABS) {
                                tabsBarHeightPx
                            } else {
                                0
                            }
                        drawRect(
                            color = ScreenDim,
                            size = size.copy(height = size.height - stillBar),
                            alpha = dim.value,
                        )
                    }
                },
        ) {
            content()
        }
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.start(
        upper: NavBackStackEntry,
    ): ScreenMovement {
        val movement = screenMovement(initialState.destination.route, targetState.destination.route)
        val lower = if (upper.id == targetState.id) initialState else targetState
        roles.note(movement, upperId = upper.id, lowerId = lower.id)
        return movement
    }
}
