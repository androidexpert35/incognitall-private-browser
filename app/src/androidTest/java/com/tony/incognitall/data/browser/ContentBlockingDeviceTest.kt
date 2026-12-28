package com.tony.incognitall.data.browser

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.data.blocklist.ExtensionRules
import com.tony.incognitall.data.browser.EngineHarness.activeTab
import com.tony.incognitall.data.browser.EngineHarness.adblockEngine
import com.tony.incognitall.data.browser.EngineHarness.cookieConsent
import com.tony.incognitall.data.browser.EngineHarness.engine
import com.tony.incognitall.data.browser.EngineHarness.load
import com.tony.incognitall.data.browser.EngineHarness.onEngine
import com.tony.incognitall.data.browser.EngineHarness.rulesHolder
import com.tony.incognitall.data.browser.EngineHarness.settle
import com.tony.incognitall.data.browser.EngineHarness.waitUntil
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** What the filter lists do to live pages, from the app through the extension to Gecko. */
@RunWith(AndroidJUnit4::class)
class ContentBlockingDeviceTest {

    private val server = PageServer()
    private val site = "http://localhost:${server.port}"
    private val ads = "http://ads.localhost:${server.port}"
    private val notices = "http://notices.localhost:${server.port}"
    private var probes = 0

    @After
    fun stopServer() = server.close()

    @Test
    fun listedRequest_isRefusedAndCounted() = onEngine {
        apply(adNetwork = "||ads.localhost^\n@@/allowed.js\$script,domain=localhost")
        server.body = "<script src='$ads/ad.js'></script><script src='$ads/allowed.js'></script>" +
            "<img src='$ads/ad.png'><iframe src='$ads/frame'></iframe><img src='/own.png'>"
        val blocked = async(start = CoroutineStart.UNDISPATCHED) { adblockEngine.blockedRequests.first() }

        load("$site/page")

        waitUntil("other requests") { server.requests.containsAll(listOf("/allowed.js", "/own.png")) }
        settle()
        assertThat(server.requests).containsNoneOf("/ad.js", "/ad.png", "/frame")
        // At least, because Gecko can ask twice for what it loads ahead of the page.
        assertThat(blocked.await()).isAtLeast(3)
    }

    @Test
    fun listedHost_opensWhenTheUserAsksForIt() = onEngine {
        apply(adNetwork = "||ads.localhost^")

        load("$ads/page")

        assertThat(server.requests).contains("/page")
    }

    @Test
    fun switchedOff_nothingIsRefusedOrHidden() = onEngine {
        apply(adNetwork = "||ads.localhost^", adCosmetic = "##.banner")
        engine.setAdblockEnabled(false)
        try {
            settle()
            server.body = "<img src='$ads/ad.png'><div class=banner>ad</div>" + reportVisible(".banner")

            load("$site/page")

            waitUntil("request") { "/ad.png" in server.requests }
            waitUntil("report") { activeTab.title == "visible: 1" }
        } finally {
            engine.setAdblockEnabled(true)
        }
    }

    @Test
    fun listedElements_areHiddenAlsoWhenThePageForbidsStyles() = onEngine {
        apply(
            adCosmetic = "localhost##div > p.own\n##.banner\n##a[href^=\"http://ads.\"]\n###shown\n" +
                "localhost#@##shown\n##.broken:unknown-thing\nother.example##.shown",
        )
        server.policy = "style-src 'none'"
        server.body = "<div><p class=own>1</p></div><p class=banner>2</p><a href='$ads/'>3</a>" +
            "<p id=shown>4</p><p class=shown>5</p>" +
            "<script>setTimeout(() => { const p = document.createElement('p');" +
            "p.innerHTML = '<b class=banner>later</b>'; document.body.append(p) }, 400)</script>" +
            reportVisible(".own,.banner,a,#shown,.shown")

        load("$site/page")

        waitUntil("only the unlisted elements visible") { activeTab.title == "visible: 2" }
        settle()
        assertThat(activeTab.title).isEqualTo("visible: 2")
    }

    @Test
    fun cookieNotice_isHiddenAndThePageScrolls() = onEngine {
        apply(cookieNetwork = "||notices.localhost^", cookieCosmetic = "##.cookie-wall")
        server.body = "<script src='$notices/notice.js'></script>" +
            "<div class=cookie-wall>cookies</div><script>document.body.style.overflow = 'hidden';" +
            "setInterval(() => document.title = getComputedStyle(document.querySelector('.cookie-wall')).display +" +
            " ' ' + getComputedStyle(document.body).overflowY, 100)</script>"

        load("$site/page")

        waitUntil("notice hidden, page free") { activeTab.title == "none auto" }
        assertThat(server.requests).doesNotContain("/notice.js")
    }

    @Test
    fun plainCookieNotice_isRefused() = onEngine {
        apply()
        server.body = notice("<button onclick=\"document.title = 'refused'\">Rifiuta</button>")

        load("$site/page")

        waitUntil("notice refused") { activeTab.title == "refused" }
    }

    @Test
    fun noticeWhoseRefusalIsASubscription_isLeftToTheUser() = onEngine {
        apply()
        server.body = notice("<button onclick=\"location = '/subscribe'\">Rifiuta e abbonati</button>") +
            reportVisible("#notice")

        load("$site/page")
        settle()
        settle()

        assertThat(activeTab.title).isEqualTo("visible: 1")
        assertThat(server.requests).doesNotContain("/subscribe")
    }

    private fun notice(button: String) =
        "<div id=notice role=dialog style='position:fixed;inset:0'>Questo sito usa i cookie. $button</div>"

    @Test
    fun cookieNotice_staysWhenItsSwitchIsOff() = onEngine {
        apply(cookieNetwork = "||notices.localhost^", cookieCosmetic = "##.cookie-wall")
        cookieConsent.setSuppressionEnabled(false)
        try {
            settle()
            server.body = "<script src='$notices/notice.js'></script>" +
                "<div class=cookie-wall>cookies</div>" + reportVisible(".cookie-wall")

            load("$site/page")

            waitUntil("notice visible") { activeTab.title == "visible: 1" }
            assertThat(server.requests).contains("/notice.js")
        } finally {
            cookieConsent.setSuppressionEnabled(true)
        }
    }

    @Test
    fun listsOfRealSize_applyWithinSeconds() = onEngine {
        val network = (1..115_000).joinToString("\n") { "||host$it.example^" }
        val cosmetic = (1..35_000).joinToString("\n") { "##.name$it" }
        val startedAt = SystemClock.elapsedRealtime()

        apply(adNetwork = network, adCosmetic = cosmetic, cookieCosmetic = cosmetic)

        val elapsed = SystemClock.elapsedRealtime() - startedAt
        assertWithMessage("milliseconds").that(elapsed).isLessThan(10_000)
    }

    /** Gives the lists to the extension and waits until it applies them. */
    private suspend fun apply(
        adNetwork: String = "",
        cookieNetwork: String = "",
        adCosmetic: String = "",
        cookieCosmetic: String = "",
    ) {
        val probe = "probe${SystemClock.uptimeMillis()}"
        engine.setAdblockEnabled(true)
        rulesHolder.update(
            ExtensionRules("||$probe.localhost^\n$adNetwork", cookieNetwork, adCosmetic, cookieCosmetic),
        )
        do {
            probes += 1
            check(probes < MAX_PROBES) { "The extension never applied the lists" }
            server.requests.clear()
            server.body = "<img src='http://$probe.localhost:${server.port}/probe.png'><img src='/seen.png'>"
            load("$site/probe$probes")
            waitUntil("probe page read") { "/seen.png" in server.requests }
        } while ("/probe.png" in server.requests)
        settle()
        server.requests.clear()
    }

    /** Reports in the title of the page how many elements of [selector] can be seen. */
    private fun reportVisible(selector: String) = "<script>setInterval(() => document.title = 'visible: ' +" +
        "[...document.querySelectorAll('$selector')].filter(e => e.getClientRects().length).length, 100)</script>"

    private companion object {
        const val MAX_PROBES = 30
    }
}
