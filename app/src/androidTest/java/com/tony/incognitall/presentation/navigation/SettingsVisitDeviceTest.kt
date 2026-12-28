package com.tony.incognitall.presentation.navigation

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity
import com.tony.incognitall.testing.finishFirstRunGuide
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoView

/** Checks in the app's own activity that a visit to the settings leaves the page view in place. */
@RunWith(AndroidJUnit4::class)
class SettingsVisitDeviceTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun passTheGuide() {
        composeRule.finishFirstRunGuide()
    }

    @Test
    fun theGeckoViewStaysAttachedAcrossAVisitToTheSettings() {
        val activity = composeRule.activity
        composeRule.waitUntil(20_000) { geckoView() != null }
        val geckoView = checkNotNull(geckoView())
        var detachCount = 0
        composeRule.runOnUiThread {
            geckoView.addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(view: View) = Unit
                    override fun onViewDetachedFromWindow(view: View) {
                        detachCount++
                    }
                },
            )
            activity.navigationManager.navigate(AppRoutes.settings.createRoute())
        }
        val aboutPage = activity.getString(R.string.settings_about_title)
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(aboutPage).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.runOnIdle {
            assertThat(geckoView.isAttachedToWindow).isTrue()
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(aboutPage).assertDoesNotExist()
        assertThat(geckoView()).isSameInstanceAs(geckoView)
        assertThat(detachCount).isEqualTo(0)
    }

    private fun geckoView(): GeckoView? =
        composeRule.runOnUiThread { composeRule.activity.window.decorView.findGeckoView() }

    private fun View.findGeckoView(): GeckoView? = when (this) {
        is GeckoView -> this
        is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findGeckoView() }
        else -> null
    }
}
