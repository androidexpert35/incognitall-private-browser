package com.tony.incognitall.presentation.navigation

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.coreui.data.navigation.NavigationManagerImpl
import com.tony.coreui.presentation.state.UIState
import com.tony.coreui.presentation.state.UIStatus
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.presentation.state.browser.BrowserScreenState
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.ProportionalDensity
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import com.tony.incognitall.presentation.viewmodel.browser.FindInPageUiState
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Checks, with a live Gecko page and the real navigation graph, that the browser stays ready below
 * the other screens and is only a picture while they cover it.
 *
 * It uses a plain activity, because the app's own window is secure and its screenshots are black.
 * The settings need the app's own activity: see `SettingsVisitDeviceTest`.
 */
@RunWith(AndroidJUnit4::class)
class BrowserBelowOtherScreensTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    private val navigationManager = NavigationManagerImpl()
    private val intents = mutableListOf<BrowserIntent>()
    private val sessions = mutableListOf<GeckoSession>()
    private var uiState by mutableStateOf(BrowserUiState(url = PAGE_URL, hasPage = true))
    private var pageTouches = 0
    private var detachCount = 0
    private var activityBackCount = 0
    private lateinit var geckoView: GeckoView

    @Before
    fun openBrowser() {
        composeRule.runOnUiThread {
            val activity = composeRule.activity
            activity.enableEdgeToEdge()
            activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            activity.onBackPressedDispatcher.addCallback(
                activity,
                object : OnBackPressedCallback(true) {
                    override fun handleOnBackPressed() {
                        activityBackCount++
                    }
                },
            )
            geckoView = object : GeckoView(activity) {
                override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                    pageTouches++
                    return super.dispatchTouchEvent(event)
                }
            }
            geckoView.addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(view: View) = Unit
                    override fun onViewDetachedFromWindow(view: View) {
                        detachCount++
                    }
                },
            )
            geckoView.setSession(newPage("#00ff00"))
        }
        composeRule.setContent {
            ProportionalDensity {
                IncognitAllPrivateBrowserTheme {
                    AppNavigation(navigationManager, screenState())
                }
            }
        }
        awaitTopColor("page") { it.isGreen(atLeast = 240) }
    }

    @After
    fun closeSessions() {
        composeRule.runOnUiThread { sessions.forEach { it.close() } }
    }

    @Test
    fun thePageShowsAsSoonAsTheTabListUncoversIt() {
        openTabs()
        val restingTop = tabsTitleTop()
        val probe = screenSize().second / 12
        composeRule.mainClock.autoAdvance = false
        back()
        // Stop at the first frame in which the list has gone below the point looked at.
        var frames = 0
        while (tabsTitleTop() - restingTop <= probe) {
            assertWithMessage("frames of the way back").that(frames++).isLessThan(30)
            composeRule.mainClock.advanceTimeByFrame()
        }
        SystemClock.sleep(100)
        val partial = topColor()
        save("way_back")
        assertWithMessage("dimmed page, was ${partial.hex()}")
            .that(partial.isGreen(atLeast = 100) && !partial.isGreen(atLeast = 250)).isTrue()

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        awaitTopColor("page at rest") { it.isGreen(atLeast = 240) }
        assertThat(detachCount).isEqualTo(0)
    }

    @Test
    fun theBarStaysStillAndUndimmedWhileTheListMoves() {
        fun wipe() = composeRule.onNodeWithText("Wipe").fetchSemanticsNode().boundsInRoot
        // Measured first: a covered browser has no semantics.
        val inBrowser = wipe()
        // The padding at the start of the bar, level with Wipe: nothing but the bar's background.
        fun barColor() = screenshot().getPixel(4, inBrowser.center.y.toInt())
        val color = barColor()

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            navigationManager.navigate(AppRoutes.tabSwitcher.createRoute())
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        // Both halves of the crossfade, then the way back.
        for (step in listOf(2, 8, 10)) {
            repeat(step) { composeRule.mainClock.advanceTimeByFrame() }
            SystemClock.sleep(100)
            save("bar_$step")
            assertThat(wipe()).isEqualTo(inBrowser)
            assertWithMessage("bar, was ${barColor().hex()}").that(barColor()).isEqualTo(color)
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        back()
        repeat(6) { composeRule.mainClock.advanceTimeByFrame() }
        SystemClock.sleep(100)
        save("bar_back")
        assertThat(wipe()).isEqualTo(inBrowser)
        assertThat(barColor()).isEqualTo(color)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    @Test
    fun anotherSessionAttachedWhileCoveredIsThereOnReturn() {
        openTabs()
        composeRule.runOnUiThread {
            // As MainActivity does for another tab, and for one reopened by a wipe.
            geckoView.setSession(newPage("#ff0000"))
            geckoView.releaseSession()
            geckoView.setSession(newPage("#0000ff"))
        }
        back()
        composeRule.waitForIdle()
        awaitTopColor("the new page") { Color.blue(it) > 240 && Color.green(it) < 20 }
        assertThat(detachCount).isEqualTo(0)
    }

    @Test
    fun touchesReachThePageOnlyWhenTheBrowserIsInFront() {
        openTabs()
        val (width, height) = screenSize()
        tap(width * 0.9f, height * 0.6f)
        assertWithMessage("covered").that(pageTouches).isEqualTo(0)

        composeRule.mainClock.autoAdvance = false
        back()
        composeRule.mainClock.advanceTimeBy(150)
        tap(width / 2f, height * 0.12f)
        assertWithMessage("partly covered").that(pageTouches).isEqualTo(0)

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        tap(width / 2f, height * 0.12f)
        assertWithMessage("in front").that(pageTouches).isGreaterThan(0)
    }

    @Test
    fun backBelongsToTheVisibleScreen() {
        uiState = uiState.copy(findInPage = FindInPageUiState())
        openTabs()
        // Leaving the app and coming back registers the callbacks again.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        composeRule.mainClock.autoAdvance = false
        pressBack()
        composeRule.mainClock.advanceTimeBy(150)
        pressBack()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText(TABS_TITLE).assertDoesNotExist()
        assertThat(intents).doesNotContain(BrowserIntent.CloseFindInPage)
        assertThat(activityBackCount).isEqualTo(0)

        pressBack()
        assertThat(intents).contains(BrowserIntent.CloseFindInPage)
        uiState = uiState.copy(findInPage = null)
        composeRule.waitForIdle()
        pressBack()
        assertThat(activityBackCount).isEqualTo(1)
    }

    @Test
    fun theCoveredBrowserHasNoFocusAndIsHiddenFromScreenReaders() {
        assertWithMessage("page in front").that(accessibilityHasPage()).isTrue()
        composeRule.runOnUiThread { geckoView.requestFocus() }
        composeRule.runOnIdle { assertThat(geckoView.hasFocus()).isTrue() }

        openTabs()
        composeRule.runOnIdle { assertThat(geckoView.hasFocus()).isFalse() }
        composeRule.runOnUiThread { geckoView.requestFocus() }
        composeRule.runOnIdle { assertThat(geckoView.hasFocus()).isFalse() }
        assertWithMessage("covered page").that(accessibilityHasPage()).isFalse()

        back()
        composeRule.waitForIdle()
        composeRule.runOnUiThread { geckoView.requestFocus() }
        composeRule.runOnIdle { assertThat(geckoView.hasFocus()).isTrue() }
        assertWithMessage("page again").that(accessibilityHasPage()).isTrue()
    }

    @Test
    fun aPromptOfTheCoveredPageWaitsForTheBrowser() {
        openTabs()
        uiState = uiState.copy(activePrompt = BrowserPrompt.LeavePage(1))
        composeRule.waitForIdle()
        composeRule.onNodeWithText(LEAVE_PAGE).assertDoesNotExist()

        back()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(LEAVE_PAGE).assertIsDisplayed()
    }

    @Test
    fun theKeyboardOfTheTabSearchDoesNotResizeThePage() {
        openTabs()
        val height = geckoView.height
        composeRule.onNode(hasSetTextAction()).performClick()
        composeRule.waitUntil(10_000) { isKeyboardVisible() }
        composeRule.waitForIdle()
        assertThat(geckoView.height).isEqualTo(height)

        val heights = mutableSetOf<Int>()
        composeRule.runOnUiThread {
            geckoView.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
                heights += bottom - top
            }
        }
        back()
        composeRule.waitUntil(10_000) { !isKeyboardVisible() }
        SystemClock.sleep(500)
        composeRule.runOnIdle { assertThat(heights - height).isEmpty() }
    }

    @Test
    fun theTextSelectionToolbarDoesNotStayOverTheTabList() {
        val before = windowCount()
        // The word of the page: 300 px below its top, at the start.
        val density = composeRule.activity.resources.displayMetrics.density
        val pageTop = composeRule.runOnUiThread {
            IntArray(2).also { geckoView.getLocationOnScreen(it) }[1]
        }
        press(12 * density, pageTop + 310 * density, 1_000)
        composeRule.waitUntil(10_000) { windowCount() > before }
        openTabs()
        composeRule.waitUntil(3_000) { windowCount() == before }
    }

    private fun screenState() = BrowserScreenState(
        uiState = UIState(status = UIStatus.SUCCESS, data = uiState),
        geckoView = geckoView,
        onIntent = { intents += it },
        onShowTabSwitcher = {},
        onHideTabSwitcher = navigationManager::navigateUp,
        onNewTab = {},
        onCloseTab = {},
        onTabSwitcherSearchChanged = {},
        onSwitchToTab = {},
        onNavigateToSettings = {},
        onOpenPrivacyPolicy = {},
        onOpenLinkInNewTab = {},
        onOpenLinkHere = {},
        onCopyLink = {},
        onDismissContextMenu = {},
    )

    private fun newPage(background: String): GeckoSession {
        val html = "<!doctype html><meta name=viewport content='width=device-width'>" +
            "<body style='margin:0;background:$background'><p style='margin-top:300px'>text"
        return GeckoSession().apply {
            open(runtime(composeRule.activity))
            load(GeckoSession.Loader().data(html.toByteArray(), "text/html"))
            sessions += this
        }
    }

    private fun openTabs() {
        composeRule.runOnUiThread {
            navigationManager.navigate(AppRoutes.tabSwitcher.createRoute())
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(TABS_TITLE).assertIsDisplayed()
    }

    private fun tabsTitleTop(): Float =
        composeRule.onNodeWithText(TABS_TITLE).fetchSemanticsNode().positionInRoot.y

    private fun back() = composeRule.runOnUiThread { navigationManager.navigateUp() }

    private fun pressBack() = composeRule.runOnUiThread {
        composeRule.activity.onBackPressedDispatcher.onBackPressed()
    }

    private fun isKeyboardVisible(): Boolean = composeRule.runOnUiThread {
        ViewCompat.getRootWindowInsets(composeRule.activity.window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
    }

    private fun accessibilityHasPage(): Boolean {
        fun AccessibilityNodeInfo.hasPage(): Boolean =
            className?.contains("GeckoView") == true ||
                className?.contains("WebView") == true ||
                (0 until childCount).any { getChild(it)?.hasPage() == true }
        // The tree reaches the other process a moment after the screen has changed.
        SystemClock.sleep(1_000)
        return checkNotNull(instrumentation.uiAutomation.rootInActiveWindow).hasPage()
    }

    private fun screenshot(): Bitmap =
        checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            .copy(Bitmap.Config.ARGB_8888, false)

    private fun screenSize(): Pair<Int, Int> = screenshot().let { it.width to it.height }

    /** Color of the page just below the status bar, the first part that a leaving screen uncovers. */
    private fun topColor(): Int = screenshot().let { it.getPixel(it.width / 2, it.height / 12) }

    private fun awaitTopColor(what: String, condition: (Int) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 20_000
        var color = topColor()
        while (!condition(color)) {
            assertWithMessage("$what, was ${color.hex()}")
                .that(SystemClock.uptimeMillis()).isLessThan(deadline)
            SystemClock.sleep(100)
            color = topColor()
        }
    }

    private fun Int.isGreen(atLeast: Int) =
        Color.green(this) >= atLeast && Color.red(this) < 30 && Color.blue(this) < 30

    private fun Int.hex() = Integer.toHexString(this)

    private fun save(name: String) {
        val directory = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?.let(::File) ?: return
        directory.mkdirs()
        File(directory, "$name.png").outputStream().use {
            screenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Windows of the app, with the toolbar that the system shows over selected text. */
    private fun windowCount(): Int = composeRule.runOnUiThread {
        WindowInspector.getGlobalWindowViews().size
    }

    private fun tap(x: Float, y: Float) = press(x, y, holdMs = 0)

    private fun press(x: Float, y: Float, holdMs: Long) {
        val downTime = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            if (action == MotionEvent.ACTION_UP) SystemClock.sleep(holdMs)
            val event =
                MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            instrumentation.uiAutomation.injectInputEvent(event, true)
            event.recycle()
        }
    }

    private companion object {
        const val PAGE_URL = "https://quaderni.example/"
        const val TABS_TITLE = "0 tabs open"
        const val LEAVE_PAGE = "Leave this page?"

        private var runtime: GeckoRuntime? = null

        /** Only one runtime may exist in a process. */
        fun runtime(activity: ComponentActivity): GeckoRuntime =
            runtime ?: GeckoRuntime.create(activity.applicationContext).also { runtime = it }
    }
}
