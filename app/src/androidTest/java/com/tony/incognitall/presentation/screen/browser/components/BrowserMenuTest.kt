package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.testing.PHONE_DENSITY
import com.tony.incognitall.testing.PHONE_TAG
import com.tony.incognitall.testing.SimulatedPhone
import com.tony.incognitall.testing.saveCapture
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The browser menu: its capture, sizes, touch areas and actions. */
@RunWith(AndroidJUnit4::class)
class BrowserMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var width by mutableStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var model by mutableStateOf(
        BrowserMenuModel(
            hasPage = true,
            canGoBack = true,
            canGoForward = true,
            canReopenClosedTab = true,
        ),
    )
    private val events = mutableListOf<String>()

    private fun show() {
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                Box(Modifier.fillMaxSize()) {
                    BrowserMenu(
                        model = model,
                        actions = BrowserMenuActions(
                            onBack = { events += "back" },
                            onForward = { events += "forward" },
                            onReload = { events += "reload" },
                            onFindInPage = { events += "find" },
                            onDesktopSiteChanged = { events += "desktop $it" },
                            onTextSizeStepped = { events += if (it) "larger" else "smaller" },
                            onReopenClosedTab = { events += "reopen" },
                            onOpenSettings = { events += "settings" },
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .testTag(MENU),
                    )
                }
            }
        }
    }

    @Test
    fun capture() {
        show()
        composeRule.onNodeWithTag(MENU).saveCapture("menu_360")
    }

    @Test
    fun controlsFitOnEveryPhone() {
        show()
        for ((phoneWidth, scale) in listOf(320 to 1f, 360 to 1f, 411 to 1f, 320 to 1.3f, 360 to 1.3f)) {
            width = phoneWidth
            fontScale = scale
            composeRule.waitForIdle()
            assertControlsFit("$phoneWidth dp, font $scale")
        }
    }

    private fun assertControlsFit(screen: String) {
        val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot
        val minimum = 48 * PHONE_DENSITY - 1f
        val controls = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertWithMessage(screen).that(controls).isNotEmpty()
        for (control in controls) {
            val name = "$screen: ${control.config}"
            assertWithMessage("$name width").that(control.touchBoundsInRoot.width).isAtLeast(minimum)
            assertWithMessage("$name height").that(control.touchBoundsInRoot.height).isAtLeast(minimum)
            assertWithMessage("$name bottom").that(control.boundsInRoot.bottom).isAtMost(phone.bottom)
            assertWithMessage("$name top").that(control.boundsInRoot.top).isAtLeast(phone.top)
        }
        for ((index, first) in controls.withIndex()) {
            for (second in controls.drop(index + 1)) {
                assertWithMessage("$screen: ${first.config} overlaps ${second.config}")
                    .that(first.boundsInRoot.overlaps(second.boundsInRoot)).isFalse()
            }
        }
        for (label in LABELS) {
            val node = composeRule.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            assertWithMessage("$screen: $label is on one line").that(layouts.single().lineCount)
                .isEqualTo(1)
            assertWithMessage("$screen: $label right edge").that(node.boundsInRoot.right)
                .isAtMost(phone.right)
        }
    }

    @Test
    fun entriesReachTheirActions() {
        show()
        composeRule.onNodeWithText("Back").performClick()
        composeRule.onNodeWithText("Forward").performClick()
        composeRule.onNodeWithText("Reload").performClick()
        composeRule.onNodeWithText("Find in page").performScrollTo().performClick()
        composeRule.onNodeWithText("Desktop site").performScrollTo().assertIsOff().performClick()
        model = model.copy(isDesktopSite = true)
        composeRule.onNodeWithText("Desktop site").assertIsOn().performClick()
        composeRule.onNodeWithContentDescription("Larger text").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Smaller text").performClick()
        composeRule.onNodeWithText("Reopen closed tab").performScrollTo().performClick()
        composeRule.onNodeWithText("Settings").performScrollTo().performClick()
        assertThat(events).containsExactly(
            "back", "forward", "reload", "find", "desktop true", "desktop false", "larger", "smaller",
            "reopen", "settings",
        ).inOrder()
    }

    @Test
    fun reopeningIsOffWithNothingToReopenAndAbsentWhereNothingIsRemembered() {
        model = model.copy(canReopenClosedTab = false)
        show()
        composeRule.onNodeWithText("Reopen closed tab").assertIsNotEnabled()
        model = model.copy(canReopenClosedTab = null)
        composeRule.onNodeWithText("Reopen closed tab").assertDoesNotExist()
    }

    @Test
    fun aBlankTabHasNoPageActions() {
        model = BrowserMenuModel(hasPage = false)
        show()
        composeRule.onNodeWithText("Back").assertIsNotEnabled()
        composeRule.onNodeWithText("Forward").assertIsNotEnabled()
        composeRule.onNodeWithText("Reload").assertIsNotEnabled()
        composeRule.onNodeWithText("Find in page").assertIsNotEnabled()
        composeRule.onNodeWithText("Settings").assertIsEnabled()
    }

    @Test
    fun theTextSizeStopsAtItsLimits() {
        model = model.copy(textSizePercent = 50)
        show()
        composeRule.onNodeWithContentDescription("Smaller text").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Larger text").assertIsEnabled()
        model = model.copy(textSizePercent = 200)
        composeRule.onNodeWithContentDescription("Smaller text").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Larger text").assertIsNotEnabled()
    }

    private companion object {
        const val MENU = "menu"
        val LABELS = listOf("Back", "Forward", "Reload", "Find in page", "Desktop site", "Text size", "100%", "Settings")
    }
}
