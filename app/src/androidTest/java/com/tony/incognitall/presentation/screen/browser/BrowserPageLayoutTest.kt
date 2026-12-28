package com.tony.incognitall.presentation.screen.browser

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertWithMessage
import com.tony.coreui.presentation.state.UIState
import com.tony.coreui.presentation.state.UIStatus
import com.tony.incognitall.presentation.ui.theme.Chrome
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.ProportionalDensity
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import java.io.File
import com.tony.incognitall.presentation.viewmodel.browser.FindInPageUiState
import kotlin.math.abs
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Checks on real pixels how a live Gecko page and the bottom chrome fit together. The page has a
 * blue bar fixed to its top and a magenta one fixed to its bottom.
 *
 * The browser screen is drawn in a plain activity, because the app's own window is secure and its
 * screenshots are black.
 */
@RunWith(AndroidJUnit4::class)
class BrowserPageLayoutTest {

    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    private val uiState = mutableStateOf(BrowserUiState(url = "https://quaderni.example/"))
    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private lateinit var session: GeckoSession
    private lateinit var geckoView: GeckoView
    private var statusBarPx = 0
    private var navigationPx = 0
    private var density = 1f

    @Before
    fun openBrowser() {
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.enableEdgeToEdge()
            // As in the manifest for MainActivity; otherwise Android moves the whole window.
            activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            session = GeckoSession().apply { open(runtime(activity)) }
            geckoView = GeckoView(activity).also { it.setSession(session) }
            activity.setContentView(
                ComposeView(activity).apply {
                    setContent {
                        ProportionalDensity {
                            IncognitAllPrivateBrowserTheme {
                                BrowserScreen(
                                    uiState = UIState(status = UIStatus.SUCCESS, data = uiState.value),
                                    geckoView = geckoView,
                                    onIntent = ::onIntent,
                                    onShowTabSwitcher = {},
                                    onNavigateToSettings = {},
                                    onOpenLinkInNewTab = {},
                                    onOpenLinkHere = {},
                                    onCopyLink = {},
                                    onDismissContextMenu = {},
                                )
                            }
                        }
                    }
                },
            )
        }
    }

    /** The part of the ViewModel that the address editor depends on. */
    private fun onIntent(intent: BrowserIntent) {
        if (intent is BrowserIntent.AddressBarFocusChanged) {
            uiState.value = uiState.value.copy(isAddressBarFocused = intent.focused)
        }
    }

    @After
    fun close() {
        scenario.onActivity { session.close() }
        scenario.close()
    }

    @Test
    fun fixedElementsStayNextToTheChromeWhileItMoves() {
        load(bodyHeight = "6000px")
        val shown = awaitLayout("shown") { it.footerBottom == it.chromeTop }

        val x = shown.width * 0.5f
        val y = shown.height * 0.55f
        // Slowly: 12 dp of slop, then the chrome is held in the middle of its travel.
        val downTime = press(x, y)
        val held = y - 72 * density
        drag(downTime, x, y, held)
        val middle = awaitLayout("middle") {
            it.chromeTop > shown.chromeTop && it.footerBottom == it.chromeTop
        }
        assertWithMessage("half hidden").that(middle.chromeTop)
            .isLessThan(shown.height - navigationPx)

        drag(downTime, x, held, y - 260 * density)
        release(downTime, x, y - 260 * density)
        val hidden = awaitLayout("hidden") { it.footerBottom == it.height - navigationPx }
        assertWithMessage("no chrome").that(hidden.chromeTop).isEqualTo(hidden.height - navigationPx)

        // A fast pull brings it back.
        fling(x, y, y + 200 * density)
        awaitLayout("shown again") {
            it.footerBottom == it.chromeTop && it.chromeTop == shown.chromeTop
        }
    }

    @Test
    fun aShortFlingHidesTheChrome() {
        load(bodyHeight = "6000px")
        val shown = awaitLayout("shown") { it.footerBottom == it.chromeTop }
        fling(shown.width * 0.5f, shown.height * 0.55f, shown.height * 0.55f - 60 * density)
        awaitLayout("hidden") { it.footerBottom == it.height - navigationPx }
    }

    @Test
    fun theChromeStaysOnAPageThatDoesNotScroll() {
        load(bodyHeight = "100px")
        val shown = awaitLayout("short_shown") { it.footerBottom == it.chromeTop }
        fling(shown.width * 0.5f, shown.height * 0.55f, shown.height * 0.2f)
        SystemClock.sleep(600)
        val after = awaitLayout("short_after") { it.footerBottom == it.chromeTop }
        assertWithMessage("chrome").that(after.chromeTop).isEqualTo(shown.chromeTop)
    }

    @Test
    fun aFixedFooterStaysAboveTheChromeAfterAJump() {
        load(bodyHeight = "6000px", script = "scrollTo(0, 1e6)")
        SystemClock.sleep(1_000)
        // Gecko 162 leaves elements fixed to the top out of view here until the next scroll.
        awaitLayout("jump", isHeaderExpected = false) {
            it.footerBottom == it.chromeTop && it.chromeTop < it.height - navigationPx
        }
    }

    @Test
    fun theEndOfAPageComesOutFromBehindTheChromeAfterAJump() {
        load(bodyHeight = "6000px", bottomPosition = "absolute", script = "scrollTo(0, 1e6)")
        SystemClock.sleep(1_000)
        val size = screenSize()
        fling(size.first * 0.5f, size.second * 0.55f, size.second * 0.4f)
        awaitLayout("end") { it.footerBottom == it.height - navigationPx }
    }

    @Test
    fun aPageThatFitsOnlyWithoutTheChromeCanBeSeenWhole() {
        val size = screenSize()
        readMetrics()
        val visible = (size.second - statusBarPx - navigationPx) / density
        load(bodyHeight = "${(visible - 30).toInt()}px", bottomPosition = "absolute")
        SystemClock.sleep(1_000)
        fling(size.first * 0.5f, size.second * 0.55f, size.second * 0.4f)
        awaitLayout("nearly_fits") {
            it.chromeTop == it.height - navigationPx && it.footerBottom <= it.chromeTop
        }
    }

    @Test
    fun editingTheAddressNeverResizesThePage() {
        load(
            bodyHeight = "6000px",
            // Only once the page has settled: Gecko also reports sizes while it loads.
            script = "setTimeout(() => {" +
                "const size = () => innerHeight + '/' + visualViewport.height; const first = size();" +
                "onresize = visualViewport.onresize = () => {" +
                "if (size() != first) document.body.style.background = '#ffff00' } }, 1000)",
        )
        SystemClock.sleep(2_000)
        val shown = awaitLayout("shown") { it.footerBottom == it.chromeTop }
        openAddressEditor(shown)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        await("keyboard closed") { !isKeyboardVisible() }
        SystemClock.sleep(1_000)
        assertWithMessage("page color").that(bodyColor()).isEqualTo(Color.GREEN)
        awaitLayout("after_editing") {
            it.footerBottom == it.chromeTop && it.chromeTop == shown.chromeTop
        }
    }

    @Test
    fun aPageFieldTakesOverFromTheAddressEditor() {
        load(
            bodyHeight = "6000px",
            script = "const field = document.getElementById('field');" +
                "field.onfocus = () => { document.body.style.background = '#ffff00' };" +
                "field.onblur = () => { document.body.style.background = '#ff0000' }",
        )
        val shown = awaitLayout("shown") { it.footerBottom == it.chromeTop }
        openAddressEditor(shown)
        tap(shown.width * 0.5f, statusBarPx + 120 * density)
        SystemClock.sleep(2_500)
        assertWithMessage("editing").that(uiState.value.isAddressBarFocused).isFalse()
        assertWithMessage("page color").that(bodyColor()).isEqualTo(Color.YELLOW)
        assertWithMessage("keyboard").that(isKeyboardVisible()).isTrue()

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitLayout("after_page_field") {
            it.footerBottom == it.chromeTop && it.chromeTop == shown.chromeTop
        }
    }

    private fun openAddressEditor(shown: Layout) {
        tap(shown.width * 0.5f, shown.chromeTop + 38 * density)
        await("keyboard open") { isKeyboardVisible() }
        SystemClock.sleep(800)
    }

    /** Bottom edge of the page view and first row in the color of the bars below it. */
    private fun pageBottomAndBarTop(): Pair<Int, Int> {
        var pageBottom = 0
        scenario.onActivity {
            val location = IntArray(2)
            geckoView.getLocationOnScreen(location)
            pageBottom = location[1] + geckoView.height
        }
        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            .copy(Bitmap.Config.ARGB_8888, false)
        val x = (4 * density).toInt()
        val barTop = (statusBarPx until screenshot.height)
            .firstOrNull { isNear(screenshot.getPixel(x, it), Chrome.toArgb()) } ?: -1
        return pageBottom to barTop
    }

    private fun tap(x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        send(downTime, MotionEvent.ACTION_DOWN, x, y)
        send(downTime, MotionEvent.ACTION_UP, x, y)
    }

    private fun isKeyboardVisible(): Boolean {
        var isVisible = false
        scenario.onActivity { activity ->
            isVisible = WindowInsetsCompat.toWindowInsetsCompat(activity.window.decorView.rootWindowInsets)
                .isVisible(WindowInsetsCompat.Type.ime())
        }
        return isVisible
    }

    private fun await(name: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "Timed out: $name" }
            SystemClock.sleep(100)
        }
    }

    private fun bodyColor(): Int =
        checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            .copy(Bitmap.Config.ARGB_8888, false)
            .getPixel((4 * density).toInt(), (statusBarPx + 200 * density).toInt())

    @Test
    fun thePageEndsAboveTheFindBarAndItsKeyboard() {
        load(bodyHeight = "6000px")
        val shown = awaitLayout("shown") { it.footerBottom == it.chromeTop }
        scenario.onActivity { uiState.value = uiState.value.copy(findInPage = FindInPageUiState()) }
        await("keyboard open") { isKeyboardVisible() }
        // Gecko leaves elements fixed to the page bottom behind a keyboard, so the view is compared.
        await("page above the bar") {
            val (pageBottom, barTop) = pageBottomAndBarTop()
            pageBottom == barTop && barTop < shown.chromeTop - 100 * density
        }

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        await("keyboard closed") { !isKeyboardVisible() }
        // One row instead of two, so more of the page is visible than with the chrome.
        awaitLayout("find") {
            it.footerBottom == it.chromeTop && it.chromeTop > shown.chromeTop
        }

        scenario.onActivity { uiState.value = uiState.value.copy(findInPage = null) }
        awaitLayout("after_find") {
            it.footerBottom == it.chromeTop && it.chromeTop == shown.chromeTop
        }
    }

    @Test
    fun fullScreenGivesThePageTheWholeWindow() {
        load(bodyHeight = "6000px")
        val shown = awaitLayout("shown") { it.footerBottom == it.chromeTop }
        scenario.onActivity { uiState.value = uiState.value.copy(isFullScreen = true) }
        awaitLayout("full_screen", statusPx = 0) { it.footerBottom == it.height }
        scenario.onActivity { uiState.value = uiState.value.copy(isFullScreen = false) }
        awaitLayout("after_full_screen") {
            it.footerBottom == it.chromeTop && it.chromeTop == shown.chromeTop
        }
    }

    private fun load(bodyHeight: String, bottomPosition: String = "fixed", script: String = "") {
        val html = """
            <!doctype html><meta name="viewport" content="width=device-width">
            <style>
              body { margin: 0; position: relative; height: $bodyHeight; background: #00ff00; }
              div { position: fixed; left: 0; right: 0; height: 40px; }
              #top { top: 0; background: #0000ff; }
              #bottom { position: $bottomPosition; bottom: 0; background: #ff00ff; }
              #field { position: absolute; top: 100px; left: 20%; width: 60%; height: 40px; }
            </style><input id="field"><div id="top"></div><div id="bottom"></div>
            <script>onload = () => { $script }</script>
        """.trimIndent()
        readMetrics()
        scenario.onActivity {
            session.load(GeckoSession.Loader().data(html.toByteArray(), "text/html"))
        }
    }

    private fun readMetrics() {
        scenario.onActivity { activity ->
            density = activity.resources.displayMetrics.density
            val insets = WindowInsetsCompat.toWindowInsetsCompat(
                activity.window.decorView.rootWindowInsets,
            )
            statusBarPx = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            navigationPx = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        }
    }

    private fun screenSize(): Pair<Int, Int> =
        checkNotNull(instrumentation.uiAutomation.takeScreenshot()).let { it.width to it.height }

    /** Vertical layout of the screen, read near the left edge, where no control is drawn. */
    private class Layout(
        val width: Int,
        val height: Int,
        val headerTop: Int,
        val headerHeight: Int,
        val footerBottom: Int,
        val footerHeight: Int,
        val chromeTop: Int,
    ) {
        override fun toString() = "$width x $height, header $headerTop+$headerHeight, " +
            "footer ends $footerBottom ($footerHeight high), chrome $chromeTop"
    }

    /**
     * Waits for the compositor to reach the state described by [condition], with both fixed bars
     * whole and the page starting right below the status bar.
     */
    private fun awaitLayout(
        name: String,
        statusPx: Int = statusBarPx,
        isHeaderExpected: Boolean = true,
        condition: (Layout) -> Boolean,
    ): Layout {
        val deadline = SystemClock.uptimeMillis() + 8_000
        val barHeight = 40 * density
        var layout: Layout
        var screenshot: Bitmap
        do {
            SystemClock.sleep(150)
            screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                .copy(Bitmap.Config.ARGB_8888, false)
            layout = measure(screenshot)
            val isHeaderWhole = !isHeaderExpected ||
                layout.headerTop == statusPx && abs(layout.headerHeight - barHeight) <= 2
            val isWhole = isHeaderWhole && abs(layout.footerHeight - barHeight) <= 2
            if (isWhole && condition(layout)) return layout
        } while (SystemClock.uptimeMillis() < deadline)
        save(screenshot, "page_$name")
        throw AssertionError("$name: $layout, status $statusBarPx, navigation $navigationPx")
    }

    private fun measure(screenshot: Bitmap): Layout {
        val x = (4 * density).toInt()
        val column = IntArray(screenshot.height)
        screenshot.getPixels(column, 0, 1, x, 0, 1, screenshot.height)
        val header = column.indices.filter { isNear(column[it], Color.BLUE) }
        val footer = column.indices.filter { isNear(column[it], Color.MAGENTA) }
        val chromeColor = Color.argb(
            255,
            (Chrome.red * 255).toInt(),
            (Chrome.green * 255).toInt(),
            (Chrome.blue * 255).toInt(),
        )
        var chromeTop = column.size
        while (chromeTop > 0 && isNear(column[chromeTop - 1], chromeColor)) chromeTop--
        return Layout(
            width = screenshot.width,
            height = screenshot.height,
            headerTop = header.firstOrNull() ?: -1,
            headerHeight = header.size,
            footerBottom = (footer.lastOrNull() ?: -2) + 1,
            footerHeight = footer.size,
            chromeTop = chromeTop,
        )
    }

    private fun isNear(color: Int, expected: Int): Boolean =
        abs(Color.red(color) - Color.red(expected)) < 12 &&
            abs(Color.green(color) - Color.green(expected)) < 12 &&
            abs(Color.blue(color) - Color.blue(expected)) < 12

    private fun save(bitmap: Bitmap, name: String) {
        val directory = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?.let(::File) ?: return
        directory.mkdirs()
        File(directory, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun press(x: Float, y: Float): Long {
        val downTime = SystemClock.uptimeMillis()
        send(downTime, MotionEvent.ACTION_DOWN, x, y)
        // Time for Gecko to tell what the drag will scroll.
        SystemClock.sleep(200)
        return downTime
    }

    private fun drag(downTime: Long, x: Float, fromY: Float, toY: Float, steps: Int = 30) {
        for (step in 1..steps) {
            send(downTime, MotionEvent.ACTION_MOVE, x, fromY + (toY - fromY) * step / steps)
            SystemClock.sleep(12)
        }
    }

    private fun release(downTime: Long, x: Float, y: Float) {
        // Without speed, so that only the position counts.
        SystemClock.sleep(150)
        send(downTime, MotionEvent.ACTION_MOVE, x, y)
        send(downTime, MotionEvent.ACTION_UP, x, y)
    }

    /**
     * Eight movements 12 ms apart. The events carry these times even when the emulator handles them
     * later: a longer pause between two of them would mean that the finger stopped.
     */
    private fun fling(x: Float, fromY: Float, toY: Float) {
        val downTime = press(x, fromY)
        val start = SystemClock.uptimeMillis()
        for (step in 1..8) {
            val y = fromY + (toY - fromY) * step / 8
            SystemClock.sleep(12)
            send(downTime, MotionEvent.ACTION_MOVE, x, y, start + step * 12)
        }
        send(downTime, MotionEvent.ACTION_UP, x, toY, start + 8 * 12)
    }

    private fun send(
        downTime: Long,
        action: Int,
        x: Float,
        y: Float,
        eventTime: Long = SystemClock.uptimeMillis(),
    ) {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        instrumentation.uiAutomation.injectInputEvent(event, true)
        event.recycle()
    }

    private companion object {
        private var runtime: GeckoRuntime? = null

        /** Only one runtime may exist in a process. */
        fun runtime(activity: ComponentActivity): GeckoRuntime =
            runtime ?: GeckoRuntime.create(activity.applicationContext).also { runtime = it }
    }
}
