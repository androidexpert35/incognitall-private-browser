package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.domain.model.FindInPageResult
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.FindInPageUiState
import com.tony.incognitall.testing.PHONE_DENSITY
import com.tony.incognitall.testing.PHONE_TAG
import com.tony.incognitall.testing.SimulatedPhone
import com.tony.incognitall.testing.saveCapture
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The find bar: its capture, sizes, touch areas and actions. */
@RunWith(AndroidJUnit4::class)
class FindInPageBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var width by mutableStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var state by mutableStateOf(FindInPageUiState("camera", FindInPageResult(2, 7)))
    private val intents = mutableListOf<BrowserIntent>()

    private fun show() {
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                Box(Modifier.fillMaxSize()) {
                    FindInPageBar(
                        state = state,
                        navigationInset = 0.dp,
                        onIntent = { intents += it },
                        modifier = Modifier.align(Alignment.BottomStart).testTag(BAR),
                    )
                }
            }
        }
    }

    @Test
    fun controlsFitOnEveryPhone() {
        state = state.copy(result = FindInPageResult(999, 1000))
        show()
        for ((phoneWidth, scale) in listOf(320 to 1f, 360 to 1f, 411 to 1f, 320 to 1.3f, 360 to 2f)) {
            width = phoneWidth
            fontScale = scale
            composeRule.waitForIdle()
            val screen = "$phoneWidth dp, font $scale"
            val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot
            val minimum = 48 * PHONE_DENSITY - 1f
            val controls = CONTROLS.map {
                composeRule.onNodeWithContentDescription(it).fetchSemanticsNode()
            }
            for (control in controls) {
                assertWithMessage("$screen: width").that(control.touchBoundsInRoot.width)
                    .isAtLeast(minimum)
                assertWithMessage("$screen: height").that(control.touchBoundsInRoot.height)
                    .isAtLeast(minimum)
                assertWithMessage("$screen: right").that(control.boundsInRoot.right)
                    .isAtMost(phone.right)
            }
            controls.zipWithNext().forEach { (left, right) ->
                assertWithMessage("$screen: overlap").that(left.boundsInRoot.right)
                    .isAtMost(right.boundsInRoot.left + 1f)
            }
            assertWithMessage("$screen: room for the text").that(controls[0].boundsInRoot.width)
                .isAtLeast(120 * PHONE_DENSITY)
        }
    }

    @Test
    fun actionsAreSent() {
        show()
        composeRule.onNodeWithTag(BAR).saveCapture("find_360")
        composeRule.onNodeWithContentDescription("Find in page").assertIsFocused().performTextInput("s")
        composeRule.onNodeWithContentDescription("Next match").performClick()
        composeRule.onNodeWithContentDescription("Previous match").performClick()
        composeRule.onNodeWithContentDescription("Close find in page").performClick()
        composeRule.onNodeWithContentDescription("Match 2 of 7", useUnmergedTree = true).assertExists()
        assertThat(intents).containsExactly(
            BrowserIntent.FindInPageQueryChanged("cameras"),
            BrowserIntent.FindInPageMoved(backwards = false),
            BrowserIntent.FindInPageMoved(backwards = true),
            BrowserIntent.CloseFindInPage,
        ).inOrder()
    }

    @Test
    fun withoutMatchesThereIsNothingToMoveTo() {
        state = FindInPageUiState("zzz", FindInPageResult(0, 0))
        show()
        composeRule.onNodeWithContentDescription("Next match").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Previous match").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Close find in page").assertIsEnabled()
        composeRule.onNodeWithContentDescription("No matches", useUnmergedTree = true).assertExists()
    }

    private companion object {
        const val BAR = "bar"
        val CONTROLS = listOf("Find in page", "Previous match", "Next match", "Close find in page")
    }
}
