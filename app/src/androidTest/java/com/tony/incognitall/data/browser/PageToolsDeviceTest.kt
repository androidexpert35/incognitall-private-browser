package com.tony.incognitall.data.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.data.browser.EngineHarness.activeTab
import com.tony.incognitall.data.browser.EngineHarness.engine
import com.tony.incognitall.data.browser.EngineHarness.load
import com.tony.incognitall.data.browser.EngineHarness.onEngine
import com.tony.incognitall.data.browser.EngineHarness.page
import com.tony.incognitall.data.browser.EngineHarness.reported
import com.tony.incognitall.data.browser.EngineHarness.settle
import com.tony.incognitall.data.browser.EngineHarness.tabManager
import com.tony.incognitall.data.browser.EngineHarness.waitUntil
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.FindInPageResult
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import kotlin.math.abs
import org.junit.Test
import org.junit.runner.RunWith

/** Proves on a real Gecko runtime what the menu's tools do to a page. */
@RunWith(AndroidJUnit4::class)
class PageToolsDeviceTest {

    /** Its title lists what the page can tell about the device. */
    private val identity = page(
        title = "-",
        body = "<canvas id=c width=60 height=20></canvas><script>" +
            "const x = c.getContext('2d'); x.fillText('probe', 2, 12);" +
            "let h = 0; for (const b of x.getImageData(0, 0, 60, 20).data) h = (h * 31 + b) | 0;" +
            "document.title = [navigator.userAgent, innerWidth, navigator.platform, screen.width," +
            "devicePixelRatio, navigator.maxTouchPoints, navigator.hardwareConcurrency," +
            "new Date().getTimezoneOffset(), h].join('|')</script>",
    )

    private fun identityParts() = activeTab.title.orEmpty().split('|')

    private suspend fun switchDesktopSite(enabled: Boolean) {
        engine.setDesktopSite(enabled)
        waitUntil("identity changed to desktop $enabled") {
            !activeTab.isLoading && identityParts().first().contains("X11") == enabled
        }
    }

    @Test
    fun desktopSite_changesOnlyUserAgentAndWidth_atEveryLevel() = onEngine {
        for (level in ProtectionLevel.entries) {
            engine.applyProtectionPolicy(
                ProtectionPolicyResolver().resolve(
                    level,
                    UserProtectionPreferences(true, CookieBlockingMode.default, true, true, null),
                ),
            )
            load(identity)
            val mobile = identityParts()
            val settings = checkNotNull(engine.currentSession).settings
            assertWithMessage("$level: mobile").that(mobile[0]).contains("Mobile")

            switchDesktopSite(true)
            val desktop = identityParts()
            assertWithMessage("$level: width").that(desktop[1].toInt()).isAtLeast(900)
            assertWithMessage("$level: everything else").that(desktop.drop(2))
                .isEqualTo(mobile.drop(2))
            assertThat(settings.usePrivateMode).isTrue()
            assertThat(settings.useTrackingProtection).isTrue()

            switchDesktopSite(false)
            assertWithMessage("$level: mobile again").that(identityParts()).isEqualTo(mobile)
        }
        engine.applyProtectionPolicy(
            ProtectionPolicyResolver().resolve(
                ProtectionLevel.PRIVATE,
                UserProtectionPreferences(true, CookieBlockingMode.default, true, true, null),
            ),
        )
    }

    @Test
    fun desktopSite_belongsToItsTab_andSurvivesSwitchingAndACrash() = onEngine {
        load(identity)
        switchDesktopSite(true)
        val desktopTab = activeTab.id

        tabManager.addTab()
        load(identity)
        assertThat(activeTab.isDesktopSite).isFalse()
        assertThat(identityParts().first()).contains("Mobile")

        tabManager.switchToTab(desktopTab)
        assertThat(activeTab.isDesktopSite).isTrue()
        checkNotNull(engine.currentSession).loadUri("about:crashcontent")
        waitUntil("crashed") { activeTab.isLoading }
        waitUntil("restored") { !activeTab.isLoading && identityParts().size > 1 }
        assertThat(activeTab.isDesktopSite).isTrue()
        assertThat(identityParts().first()).contains("X11")
    }

    /** Gecko scales a page as a whole for this setting, so the size is measured in real pixels. */
    @Test
    fun textSize_scalesOpenAndNewPages() = onEngine {
        val measured = page(
            title = "-",
            body = "<span id=a style='font-size:20px'>text</span><script>setInterval(() => " +
                "document.title = a.getBoundingClientRect().height * devicePixelRatio, 100)</script>",
        )
        fun textHeight() = activeTab.title?.toDoubleOrNull() ?: 0.0
        suspend fun awaitScale(name: String, normal: Double, percent: Int) =
            waitUntil("$name at $percent") { abs(textHeight() / normal - percent / 100.0) < 0.1 }

        engine.setTextSize(TextSize.DEFAULT)
        load(measured)
        waitUntil("measured") { textHeight() > 0 }
        val normal = textHeight()
        for (percent in listOf(TextSize.MAX, TextSize.MIN, TextSize.DEFAULT)) {
            engine.setTextSize(percent)
            awaitScale("open page", normal, percent)
        }
        engine.setTextSize(150)
        tabManager.addTab()
        load(measured)
        awaitScale("new page", normal, 150)
        engine.setTextSize(TextSize.DEFAULT)
        awaitScale("new page", normal, TextSize.DEFAULT)
    }

    /** Its title shows the text selected in the page, which is how Gecko marks the match. */
    private val searchable = page(
        title = "-",
        body = "<p>one lamp, two lamps, three LAMPS</p><script>setInterval(() => " +
            "document.title = '[' + getSelection() + ']', 100)</script>",
    )

    @Test
    fun findInPage_countsAndMovesBothWays() = onEngine {
        load(searchable)

        assertThat(engine.findInPage("lamp", false)).isEqualTo(FindInPageResult(1, 3))
        assertThat(engine.findInPage("lamp", false)).isEqualTo(FindInPageResult(2, 3))
        assertThat(engine.findInPage("lamp", false)).isEqualTo(FindInPageResult(3, 3))
        assertThat(engine.findInPage("lamp", false)).isEqualTo(FindInPageResult(1, 3))
        assertThat(engine.findInPage("lamp", true)).isEqualTo(FindInPageResult(3, 3))
        assertThat(engine.findInPage("candle", false)).isEqualTo(FindInPageResult(0, 0))
    }

    /** The find bar closes on a load, so going back must be one and a new fragment must not. */
    @Test
    fun onlyAnotherPageCountsAsALoad() = onEngine {
        load(searchable)
        val other = page(title = "other", body = "<script>setTimeout(()=>location.hash='x',1500)</script>")
        engine.navigate(other)
        waitUntil("other page") { activeTab.url == other && !activeTab.isLoading }
        settle()
        reported.clear()
        waitUntil("fragment") { activeTab.url == "$other#x" }
        settle()
        assertThat(reported.filter { it.isLoading }).isEmpty()

        // Gecko may skip the entry that differs only by its fragment, so one or two steps.
        engine.goBack()
        settle()
        if (activeTab.url != searchable) engine.goBack()
        waitUntil("back") { activeTab.url == searchable }
        settle()
        assertThat(reported.filter { it.isLoading }).isNotEmpty()
    }

    @Test
    fun clearFindInPage_removesTheMark_alsoInATabThatWasLeft() = onEngine {
        load(searchable)
        val searched = activeTab.id
        engine.findInPage("lamp", false)
        waitUntil("match marked") { activeTab.title == "[lamp]" }
        engine.clearFindInPage()
        waitUntil("mark removed") { activeTab.title == "[]" }

        engine.findInPage("two", false)
        waitUntil("match marked again") { activeTab.title == "[two]" }
        tabManager.addTab()
        engine.clearFindInPage()
        tabManager.switchToTab(searched)
        waitUntil("mark removed in the hidden tab") { activeTab.title == "[]" }
    }
}
