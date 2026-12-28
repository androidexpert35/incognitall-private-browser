package com.tony.incognitall.testing

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.tony.incognitall.R

/**
 * Waits for the guide or the browser, and finishes the guide of a clean install with the
 * recommended settings.
 */
fun <A : ComponentActivity> AndroidComposeTestRule<*, A>.finishFirstRunGuide() {
    val recommended = activity.getString(R.string.guide_recommended_settings)
    val menu = activity.getString(R.string.browser_more_options_content_description)
    fun isBrowserShown() =
        onAllNodesWithContentDescription(menu).fetchSemanticsNodes().isNotEmpty()

    waitUntil(20_000) {
        isBrowserShown() || onAllNodesWithText(recommended).fetchSemanticsNodes().isNotEmpty()
    }
    if (!isBrowserShown()) {
        onNodeWithText(recommended).performClick()
        waitForIdle()
        onNodeWithText(activity.getString(R.string.guide_start)).performClick()
        waitUntil(20_000) { isBrowserShown() }
    }
    waitForIdle()
}
