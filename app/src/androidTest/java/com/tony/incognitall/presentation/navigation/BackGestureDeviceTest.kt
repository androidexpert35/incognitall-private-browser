package com.tony.incognitall.presentation.navigation

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tony.incognitall.testing.finishFirstRunGuide
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks in the app's own activity how the screens answer the back gesture. */
@RunWith(AndroidJUnit4::class)
class BackGestureDeviceTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /** A navigation sent before the browser is on screen would be lost. */
    @Before
    fun waitForTheBrowser() {
        composeRule.finishFirstRunGuide()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithContentDescription(menuDescription())
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun theSettingsFollowTheGestureAndReturnWhenItIsLetGo() {
        open(AppRoutes.settings.createRoute(), R.string.settings_about_title)
        val restTop = top(R.string.settings_section_protection_level)
        // The browser stops handling the navigation area only once it is wholly covered.
        val contrast = navigationContrast()

        dragBack()
        assertThat(top(R.string.settings_section_protection_level)).isGreaterThan(restTop)
        cancelBack()

        assertThat(top(R.string.settings_section_protection_level)).isEqualTo(restTop)
        assertThat(navigationContrast()).isEqualTo(contrast)
    }

    /** Left to its defaults, the navigation library shrinks the screen, which moves it sideways too. */
    @Test
    fun theSettingsGoStraightDownUnderTheGesture() {
        open(AppRoutes.settings.createRoute(), R.string.settings_about_title)
        val rest = position(R.string.settings_section_protection_level)

        dragBack()

        val dragged = position(R.string.settings_section_protection_level)
        assertThat(dragged.x).isWithin(0.5f).of(rest.x)
        assertThat(dragged.y).isGreaterThan(rest.y)
        cancelBack()
    }

    @Test
    fun aSettingsPageSlidesSidewaysUnderTheGesture() {
        open(AppRoutes.settings.createRoute(), R.string.settings_about_title)
        val homeRest = position(R.string.settings_about_title)
        open(AppRoutes.settingsSearch.createRoute(), R.string.settings_search_engine_intro)
        val rest = position(R.string.settings_search_engine_intro)

        dragBack()

        val dragged = position(R.string.settings_search_engine_intro)
        assertThat(dragged.x).isGreaterThan(rest.x)
        assertThat(dragged.y).isWithin(0.5f).of(rest.y)
        // The page below comes back from the other side.
        val home = position(R.string.settings_about_title)
        assertThat(home.x).isLessThan(homeRest.x)
        assertThat(home.y).isWithin(0.5f).of(homeRest.y)
        cancelBack()
    }

    @Test
    fun theSettingsLeaveWhenTheGestureIsCompleted() {
        open(AppRoutes.settings.createRoute(), R.string.settings_about_title)

        dragBack()
        completeBack()

        composeRule.onNodeWithText(string(R.string.settings_about_title)).assertDoesNotExist()
        assertBrowserInFront()
    }

    @Test
    fun theTabListFollowsTheGestureAndTheScreenWorksAfterItIsLetGo() {
        openTabList()
        val restTop = tabListTop()

        dragBack()
        assertThat(tabListTop()).isGreaterThan(restTop)
        cancelBack()

        assertThat(tabListTop()).isEqualTo(restTop)
        // The browser stays blocked, and the search field takes the focus and keeps it.
        composeRule.onNodeWithContentDescription(menuDescription()).assertDoesNotExist()
        composeRule.onNode(hasSetTextAction()).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction() and isFocused()).assertExists()
    }

    @Test
    fun theTabListLeavesWhenTheGestureIsCompleted() {
        openTabList()

        dragBack()
        completeBack()

        composeRule.onNode(isHeading()).assertDoesNotExist()
        assertBrowserInFront()
    }

    @Test
    fun twoTapsOnSettingsInTheMenuOpenOneScreen() {
        composeRule.onNodeWithContentDescription(menuDescription()).performClick()
        waitForText(R.string.settings_title)
        composeRule.waitForIdle()
        val entry = composeRule.onNodeWithText(string(R.string.settings_title))
        // Frozen, so that the second tap finds the menu still on its way down.
        composeRule.mainClock.autoAdvance = false
        entry.performSemanticsAction(SemanticsActions.OnClick)
        entry.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.mainClock.advanceTimeBy(100)
        // The settings are rising while the menu is still there.
        composeRule.onNodeWithText(string(R.string.settings_about_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.browser_menu_find_in_page)).assertExists()
        composeRule.mainClock.autoAdvance = true
        waitForText(R.string.settings_about_title)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.browser_menu_find_in_page)).assertDoesNotExist()

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.settings_about_title)).assertDoesNotExist()
        assertBrowserInFront()
    }

    private fun open(route: String, shownText: Int) {
        composeRule.runOnUiThread { composeRule.activity.navigationManager.navigate(route) }
        waitForText(shownText)
        composeRule.waitForIdle()
    }

    /** The heading is the first thing in the list, and the only one on that screen. */
    private fun openTabList() {
        composeRule.runOnUiThread {
            composeRule.activity.navigationManager.navigate(AppRoutes.tabSwitcher.createRoute())
        }
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodes(isHeading()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    private fun tabListTop(): Float =
        composeRule.onNode(isHeading()).fetchSemanticsNode().positionInRoot.y

    private fun navigationContrast(): Boolean =
        composeRule.runOnUiThread { composeRule.activity.window.isNavigationBarContrastEnforced }

    private fun dragBack() {
        composeRule.runOnUiThread {
            with(composeRule.activity.onBackPressedDispatcher) {
                dispatchOnBackStarted(backEvent(0f))
                dispatchOnBackProgressed(backEvent(0.8f))
            }
        }
        composeRule.waitForIdle()
    }

    private fun cancelBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackCancelled()
        }
        composeRule.waitForIdle()
    }

    private fun completeBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun backEvent(progress: Float) =
        BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    private fun assertBrowserInFront() {
        composeRule.onNodeWithContentDescription(menuDescription()).assertExists()
    }

    private fun waitForText(text: Int) {
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithText(string(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun top(text: Int): Float =
        composeRule.onNodeWithText(string(text)).fetchSemanticsNode().boundsInRoot.top

    private fun position(text: Int): Offset =
        composeRule.onNodeWithText(string(text)).fetchSemanticsNode().positionInRoot

    private fun menuDescription() = string(R.string.browser_more_options_content_description)

    private fun string(id: Int): String = composeRule.activity.getString(id)
}
