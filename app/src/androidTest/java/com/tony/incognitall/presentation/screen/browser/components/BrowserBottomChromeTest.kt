package com.tony.incognitall.presentation.screen.browser.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.ProportionalDensity
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserProtectionState
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import com.tony.incognitall.testing.saveCapture
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val BAR = "bar"

/** A 360 dp wide bar at this density is as wide as on a 1080 px phone. */
private const val SCREEN_DENSITY = 2.5f

@RunWith(AndroidJUnit4::class)
class BrowserBottomChromeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val intents = mutableListOf<BrowserIntent>()

    private val page = BrowserUiState(
        url = "https://quaderni.example/camera-oscura",
        addressBarText = "https://quaderni.example/camera-oscura",
        canGoBack = true,
        protectionState = BrowserProtectionState.ACTIVE,
    )

    @Test
    fun captures() {
        show(page)
        composeRule.onNodeWithTag(BAR).saveCapture("chrome_page")
    }

    @Test
    fun captureOfAnEmptyTab() {
        show(BrowserUiState(protectionState = BrowserProtectionState.ACTIVE))
        composeRule.onNodeWithTag(BAR).saveCapture("chrome_empty")
    }

    @Test
    fun controlsFitAt320() = assertControlsFit(320, 1f)

    @Test
    fun controlsFitAt320WithTheLargestFont() = assertControlsFit(320, 2f)

    @Test
    fun controlsFitAt360WithLargeFont() = assertControlsFit(360, 1.3f)

    @Test
    fun controlsFitAt411() = assertControlsFit(411, 1f)

    @Test
    fun theHeightIsTheSameWhileLoadingAndEditing() {
        show(page.copy(isLoading = true, progress = 40, isAddressBarFocused = true))
        val height = composeRule.onNodeWithTag(BAR).fetchSemanticsNode().size.height
        // 140 mockup units, the height of the bar on the mockup.
        assertThat(height.toFloat()).isWithin(2f).of(140 * SCREEN_DENSITY * 360 / 390)
    }

    @Test
    fun theButtonsStayAboveTheSystemNavigationButtons() {
        show(page, navigationInset = 52.dp)
        val bar = composeRule.onNodeWithTag(BAR).fetchSemanticsNode().boundsInRoot
        val wipe = composeRule.onNodeWithText("Wipe").fetchSemanticsNode().boundsInRoot
        val scale = SCREEN_DENSITY * 360 / 390
        assertThat(bar.bottom - wipe.bottom).isWithin(1.5f).of((52 + 4) * scale)
        assertThat(wipe.height).isWithin(1.5f).of(48 * scale)
    }

    @Test
    fun theButtonsSendTheirIntents() {
        show(page)
        composeRule.onNodeWithContentDescription("Home").performClick()
        composeRule.onNodeWithContentDescription("Favourites").performClick()
        assertThat(favouritesOpened).isEqualTo(1)
        composeRule.onNodeWithContentDescription("Reload page").performClick()
        composeRule.onNodeWithContentDescription("Open protection details").performClick()
        assertThat(intents).containsExactly(
            BrowserIntent.GoHome,
            BrowserIntent.Reload,
            BrowserIntent.OpenProtectionPanel,
        ).inOrder()
    }

    @Test
    fun loadingOffersStop() {
        show(page.copy(isLoading = true, progress = 40))
        composeRule.onNodeWithContentDescription("Stop loading").performClick()
        assertThat(intents).containsExactly(BrowserIntent.StopLoading)
    }

    @Test
    fun wipeAsksFirst() {
        show(page)
        composeRule.onNodeWithText("Wipe").performClick()
        composeRule.onNodeWithText("Wipe this session?").assertIsDisplayed()
        assertThat(intents).isEmpty()
        composeRule.onNodeWithText("Cancel").performClick()
        assertThat(intents).isEmpty()

        composeRule.onNodeWithText("Wipe").performClick()
        composeRule.onAllNodesWithText("Wipe")[1].performClick()
        assertThat(intents).containsExactly(BrowserIntent.PanicClose)
    }

    @Test
    fun aLongPressWipesAtOnce() {
        show(page)
        composeRule.onNodeWithText("Wipe").performTouchInput { longClick() }
        assertThat(intents).containsExactly(BrowserIntent.PanicClose)
    }

    @Test
    fun theAddressCanBeReplaced() {
        show(page)
        composeRule.onNodeWithText("quaderni.example").performClick()
        composeRule.waitForIdle()
        val field = composeRule.onNodeWithText("https://quaderni.example/camera-oscura")
        field.performTextReplacement("example.org")
        composeRule.onNodeWithText("example.org").performImeAction()
        assertThat(intents).containsAtLeast(
            BrowserIntent.AddressBarFocusChanged(true),
            BrowserIntent.AddressBarTextChanged("example.org"),
            BrowserIntent.NavigationRequested("example.org"),
            BrowserIntent.AddressBarFocusChanged(false),
        ).inOrder()
    }

    @Test
    fun theStarTellsThatThePageIsSaved() {
        show(page.copy(favourites = persistentListOf(Favourite(page.url, "Quaderni"))))
        composeRule.onNodeWithTag(BAR).saveCapture("chrome_saved")
        composeRule.onNodeWithContentDescription("Favourites. This page is saved").performClick()
        assertThat(favouritesOpened).isEqualTo(1)
    }

    private var favouritesOpened = 0

    private fun assertControlsFit(widthDp: Int, fontScale: Float) {
        show(page, widthDp, fontScale)
        val bar = composeRule.onNodeWithTag(BAR).fetchSemanticsNode().boundsInRoot
        val controls = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        // Shield, address, reload; home, favourites, wipe, tabs, menu.
        assertThat(controls).hasSize(8)
        val minimum = 48 * SCREEN_DENSITY - 1f
        for (control in controls) {
            val name = control.config.toString()
            assertWithMessage("width of $name").that(control.touchBoundsInRoot.width).isAtLeast(minimum)
            assertWithMessage("height of $name").that(control.touchBoundsInRoot.height).isAtLeast(minimum)
            assertWithMessage("$name inside").that(control.boundsInRoot.left).isAtLeast(bar.left)
            assertWithMessage("$name inside").that(control.boundsInRoot.right).isAtMost(bar.right)
        }
        for ((index, first) in controls.withIndex()) {
            for (second in controls.drop(index + 1)) {
                assertWithMessage("${first.config} overlaps ${second.config}")
                    .that(first.boundsInRoot.overlaps(second.boundsInRoot)).isFalse()
            }
        }
        for (label in listOf("quaderni.example", "Wipe")) {
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(label).fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            assertWithMessage("$label is cut").that(layouts.single().isLineEllipsized(0)).isFalse()
        }
    }

    private fun show(
        state: BrowserUiState,
        widthDp: Int = 360,
        fontScale: Float = 1f,
        navigationInset: Dp = 0.dp,
    ) {
        composeRule.setContent {
            SimulatedPhone(widthDp, fontScale) {
                BrowserBottomChrome(
                    state = state,
                    navigationInset = navigationInset,
                    onIntent = intents::add,
                    onShowTabSwitcher = {},
                    onOpenFavourites = { favouritesOpened++ },
                    onOpenMenu = {},
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Composable
    private fun SimulatedPhone(widthDp: Int, fontScale: Float, content: @Composable () -> Unit) {
        val configuration = Configuration(LocalConfiguration.current).apply {
            smallestScreenWidthDp = widthDp
        }
        CompositionLocalProvider(
            LocalConfiguration provides configuration,
            LocalDensity provides Density(SCREEN_DENSITY, fontScale),
        ) {
            Box(Modifier.requiredWidth(widthDp.dp).testTag(BAR)) {
                ProportionalDensity { IncognitAllPrivateBrowserTheme(content) }
            }
        }
    }
}
