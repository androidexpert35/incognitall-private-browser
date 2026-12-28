package com.tony.incognitall.presentation.navigation

import android.Manifest
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity
import com.tony.incognitall.testing.finishFirstRunGuide
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks what happens to a navigation decided while the user is in another app. */
@RunWith(AndroidJUnit4::class)
class NavigationInBackgroundDeviceTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForTheBrowser() {
        composeRule.finishFirstRunGuide()
        composeRule.waitUntil(20_000) { isBrowserInFront() }
        composeRule.waitForIdle()
    }

    @Test
    fun aCommandSentInTheBackgroundOpensOneScreenOnReturn() {
        val scenario = composeRule.activityRule.scenario
        val navigationManager = composeRule.activity.navigationManager
        scenario.moveToState(Lifecycle.State.CREATED)
        repeat(2) { navigationManager.navigate(AppRoutes.settings.createRoute()) }
        scenario.moveToState(Lifecycle.State.RESUMED)
        waitForText(R.string.settings_about_title)

        goBack()

        assertThat(isShown(R.string.settings_about_title)).isFalse()
        assertThat(isBrowserInFront()).isTrue()
    }

    @Test
    fun aGuideThatEndsWhileTheUserLeavesIsLeftOnReturnAndTheSettingsStay() {
        open(AppRoutes.settings.createRoute(), R.string.settings_about_title)
        open(AppRoutes.settingsGuide.createRoute(), R.string.guide_choose)
        tapAndWaitFor(R.string.guide_choose, R.string.guide_level_title)
        tapAndWaitFor(R.string.guide_continue, R.string.guide_exit_title)
        tapAndWaitFor(R.string.guide_continue, R.string.guide_save)
        val save = checkNotNull(
            composeRule.onNodeWithText(string(R.string.guide_save)).fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action,
        )
        val session = composeRule.activity.sessionCoordinator.state
        composeRule.waitUntil(60_000) {
            session.value is SessionState.Active || session.value is SessionState.Wiped
        }
        // In the process of a test that made its own Gecko runtime the app cannot start a session.
        assumeTrue("needs a process of its own", session.value is SessionState.Active)
        val scenario = composeRule.activityRule.scenario
        // The choices wait for the return if they are confirmed while the app is away, so the user
        // has to leave just after the tap. Paused in the same turn, the activity misses the end.
        scenario.onActivity { activity ->
            save()
            InstrumentationRegistry.getInstrumentation().callActivityOnPause(activity)
        }
        scenario.moveToState(Lifecycle.State.CREATED)
        Thread.sleep(AWAY_MILLIS)
        scenario.moveToState(Lifecycle.State.RESUMED)

        composeRule.waitUntil(20_000) { !isShown(R.string.guide_ready_title) }
        waitForText(R.string.settings_about_title)
        composeRule.waitForIdle()
        assertThat(isShown(R.string.settings_about_title)).isTrue()

        goBack()
        assertThat(isBrowserInFront()).isTrue()
    }

    private fun open(route: String, @StringRes shownText: Int) {
        composeRule.runOnUiThread { composeRule.activity.navigationManager.navigate(route) }
        waitForText(shownText)
        composeRule.waitForIdle()
    }

    private fun tapAndWaitFor(@StringRes button: Int, @StringRes shownText: Int) {
        composeRule.onNodeWithText(string(button)).performClick()
        waitForText(shownText)
        composeRule.waitForIdle()
    }

    private fun goBack() {
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun waitForText(@StringRes text: Int) =
        composeRule.waitUntil(20_000) { isShown(text) }

    private fun isShown(@StringRes text: Int): Boolean =
        composeRule.onAllNodesWithText(string(text)).fetchSemanticsNodes().isNotEmpty()

    private fun isBrowserInFront(): Boolean = composeRule
        .onAllNodesWithContentDescription(
            string(R.string.browser_more_options_content_description),
        )
        .fetchSemanticsNodes().isNotEmpty()

    private fun string(@StringRes id: Int): String = composeRule.activity.getString(id)

    companion object {
        /** The system's question would otherwise cover the app, which then receives no navigation. */
        @BeforeClass
        @JvmStatic
        fun allowNotifications() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }

        /** Longer than CoreUI keeps a command, shorter than any delay before the session is wiped. */
        private const val AWAY_MILLIS = 32_000L
    }
}
