package com.tony.incognitall.data.browser

import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.data.browser.EngineHarness.activeTab
import com.tony.incognitall.data.browser.EngineHarness.engine
import com.tony.incognitall.data.browser.EngineHarness.load
import com.tony.incognitall.data.browser.EngineHarness.onEngine
import com.tony.incognitall.data.browser.EngineHarness.settle
import com.tony.incognitall.data.browser.EngineHarness.tabManager
import com.tony.incognitall.data.browser.EngineHarness.waitUntil
import com.tony.incognitall.domain.model.TabManagerState
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** Taps on links and buttons that ask for a new tab, in live pages of a local server. */
@RunWith(AndroidJUnit4::class)
class NewTabLinkDeviceTest {

    private val server = PageServer()

    /** The same server under several names stands for several sites. */
    private val site = "http://localhost:${server.port}"
    private val otherSite = "http://127.0.0.1:${server.port}"
    private val redirectSite = "http://redirect.localhost:${server.port}"
    private val thirdSite = "http://third.localhost:${server.port}"

    @After
    fun stopServer() = server.close()

    @Test
    fun linkWithoutSource_opensInNewTab() = onEngine {
        server.body = "<a href='$otherSite/target' target=_blank rel='noopener noreferrer'>open</a>"

        tapOn("$site/links")

        waitUntil("new tab") { activeTab.url == "$otherSite/target" }
        assertThat(tabCount).isEqualTo(2)
    }

    @Test
    fun linkOnPageThatForbidsScripts_opensInNewTab() = onEngine {
        server.policy = "script-src 'none'"
        server.body = "<a href='$otherSite/target' target=_blank>open</a>"

        tapOn("$site/links")

        waitUntil("new tab") { activeTab.url == "$otherSite/target" }
    }

    @Test
    fun buttonForPageOfSameSite_opensInNewTab() = onEngine {
        server.body = "<button onclick=\"window.open('/target')\">open</button>"

        tapOn("$site/links")

        waitUntil("new tab") { activeTab.url == "$site/target" }
    }

    @Test
    fun buttonThatOpensAnotherSite_isRefused() = onEngine {
        server.body = "<button onclick=\"window.open('$otherSite/target')\">open</button>"

        tapOn("$site/links")
        settle()

        assertThat(tabCount).isEqualTo(1)
        assertThat(server.requests).doesNotContain("/target")
    }

    @Test
    fun pageThatForgesTheTap_isRefused() = onEngine {
        server.body = """
            <a id=ad href='$otherSite/target' target=_blank style='display:none'></a>
            <button onclick="document.title = 'tapped'; window.postMessage({
              source: 'incognitall-redirect-blocker', type: 'redirect-blocker/gesture',
              sourceUrl: location.href, href: '$otherSite/target', timestamp: Date.now() }, '*');
              setTimeout(() => document.getElementById('ad').click(), 300)">open</button>
        """

        tapOn("$site/links")
        waitUntil("tapped") { activeTab.title == "tapped" }
        settle()

        assertThat(tabCount).isEqualTo(1)
        assertThat(server.requests).doesNotContain("/target")
    }

    @Test
    fun tappedLinkThatIsRedirected_staysOpen() = onEngine {
        server.redirects["/go"] = "$thirdSite/target"
        server.body = "<a href='$redirectSite/go' target=_blank>open</a>"

        tapOn("$site/links")

        waitUntil("redirected tab") { activeTab.url == "$thirdSite/target" }
        settle()
        assertThat(tabCount).isEqualTo(2)
    }

    @Test
    fun buttonForSameSiteThatLeadsElsewhere_isClosed() = onEngine {
        server.redirects["/go"] = "$thirdSite/target"
        server.body = "<button onclick=\"window.open('/go')\">open</button>"

        tapOn("$site/links")
        waitUntil("redirect followed") { "/target" in server.requests }

        waitUntil("tab closed") { tabCount == 1 }
        assertThat(activeTab.url).isEqualTo("$site/links")
    }

    @Test
    fun buttonForSameSiteThatLeadsElsewhereLater_isClosed() = onEngine {
        server.bodies["/later"] =
            "<meta charset=utf-8><script>setTimeout(() => document.querySelector('a').click(), 2500)</script>" +
            "<a href='$thirdSite/target'>next</a>"
        server.body = "<button onclick=\"window.open('/later')\">open</button>"

        tapOn("$site/links")
        waitUntil("page opened") { activeTab.url == "$site/later" }

        waitUntil("tab closed") { tabCount == 1 }
        assertThat(server.requests).contains("/target")
    }

    @Test
    fun linkAfterThePageChangedItsAddress_opens() = onEngine {
        server.body = "<a href='$otherSite/target?a|b' target=_blank>open</a>" +
            "<script>setTimeout(() => history.pushState(null, '', '/moved'), 300)</script>"
        load("$site/links")
        waitUntil("address changed") { activeTab.url == "$site/moved" }

        tap()

        waitUntil("new tab") { tabCount == 2 && activeTab.url.startsWith("$otherSite/target") }
    }

    @Test
    fun backFromTheFirstPageOfTheTab_returnsToThePageThatOpenedIt() = onEngine {
        server.body = "<a href='$otherSite/target' target=_blank>open</a>"
        tapOn("$site/links")
        waitUntil("new tab") { activeTab.url == "$otherSite/target" && activeTab.canGoBack }
        // Gecko replaces a page that is still loading instead of keeping it in the history.
        waitUntil("page loaded") { !activeTab.isLoading }
        settle()
        load("$otherSite/second")

        engine.goBack()
        waitUntil("first page of the tab") { activeTab.url == "$otherSite/target" }
        settle()
        assertThat(tabCount).isEqualTo(2)
        assertThat(engine.canGoBack).isTrue()

        engine.goBack()
        waitUntil("page that opened the tab") { activeTab.url == "$site/links" }
        assertThat(tabCount).isEqualTo(1)
        assertThat(engine.canGoBack).isFalse()
    }

    @Test
    fun backIsOff_onceTheTabThatOpenedThisOneIsClosed() = onEngine {
        server.body = "<a href='$otherSite/target' target=_blank>open</a>"
        tapOn("$site/links")
        waitUntil("new tab") { activeTab.url == "$otherSite/target" && activeTab.canGoBack }

        tabManager.closeTab(tabManager.getState().value.tabs.first().id)

        waitUntil("back is off") { tabCount == 1 && !activeTab.canGoBack }
        assertThat(engine.canGoBack).isFalse()
        engine.goBack()
        settle()
        assertThat(activeTab.url).isEqualTo("$otherSite/target")
    }

    @Test
    fun pageThatOpensTheLinkInATabAndLeavesForAnAd_staysWhereItWas() = onEngine {
        server.body = popunder(then = "")
        load("$thirdSite/start")
        tapOn("$site/links")
        waitUntil("new tab") { activeTab.url == "$site/target" && activeTab.canGoBack }
        settle()
        assertThat(server.requests).doesNotContain("/ad")

        engine.goBack()
        waitUntil("page that opened the tab") { tabCount == 1 && activeTab.url == "$site/links" }
        assertThat(activeTab.title).isEqualTo("page")
        assertThat(activeTab.isLoading).isFalse()

        engine.goBack()
        waitUntil("page of another site before it") { activeTab.url == "$thirdSite/start" }
    }

    @Test
    fun linkToAnotherSiteTouchedRightAfterComingBack_opens() = onEngine {
        server.body = popunder(then = "a.href = '$otherSite/next'")
        tapOn("$site/links")
        waitUntil("new tab") { activeTab.url == "$site/target" && activeTab.canGoBack }
        engine.goBack()
        waitUntil("page that opened the tab") { tabCount == 1 && activeTab.url == "$site/links" }
        delay(TAP_MILLIS)

        tap()

        waitUntil("touched link") { activeTab.url == "$otherSite/next" }
        assertThat(server.requests).doesNotContain("/ad")
    }

    @Test
    fun linkThatIsRedirectedTouchedRightAfterComingBack_opens() = onEngine {
        server.redirects["/go"] = "$thirdSite/next"
        server.body = popunder(then = "a.href = '$otherSite/go'")
        tapOn("$site/links")
        waitUntil("new tab") { activeTab.url == "$site/target" && activeTab.canGoBack }
        engine.goBack()
        waitUntil("page that opened the tab") { tabCount == 1 && activeTab.url == "$site/links" }
        delay(TAP_MILLIS)

        tap()

        waitUntil("redirected link") { activeTab.url == "$thirdSite/next" }
    }

    @Test
    fun withASingleTab_theLinkFollowsItsRedirectAndTheAdDoesNotLoad() = onEngine {
        server.redirects["/go"] = "$thirdSite/next"
        limitTabs(1)
        try {
            server.body = "<a href='$otherSite/go' target=_blank>open</a>"
            tapOn("$site/links")
            waitUntil("redirected link") { activeTab.url == "$thirdSite/next" }

            server.body = popunder(then = "")
            tapOn("$site/links")
            waitUntil("link in the same tab") { activeTab.url == "$site/target" }
            settle()
            assertThat(server.requests).doesNotContain("/ad")
        } finally {
            limitTabs(TabManagerState.MAX_TABS)
        }
    }

    @Test
    fun backWhileTheNextPageLoads_keepsTheFirstPageOfTheTab() = onEngine {
        server.slowPaths += "/slow"
        server.body = "<a href='$otherSite/target' target=_blank>open</a>"
        tapOn("$site/links")
        waitUntil("new tab") { activeTab.url == "$otherSite/target" && activeTab.canGoBack }
        waitUntil("page loaded") { !activeTab.isLoading }
        settle()
        engine.navigate("$otherSite/slow")
        waitUntil("next page requested") { activeTab.isLoading && "/slow" in server.requests }

        engine.goBack()

        waitUntil("first page again") { activeTab.url == "$otherSite/target" && !activeTab.isLoading }
        assertThat(tabCount).isEqualTo(2)
        engine.goBack()
        waitUntil("page that opened the tab") { tabCount == 1 && activeTab.url == "$site/links" }
    }

    @Test
    fun backOverAPageThatForwardsByItself_returnsToTheTouchedPage() = onEngine {
        server.body = "<p>end</p>"
        server.bodies["/links"] = "<a href='/hop'>open</a>"
        server.bodies["/hop"] = FORWARDS_BY_ITSELF
        tapOn("$site/links")
        waitUntil("last page") { activeTab.url == "$site/end" && !activeTab.isLoading }
        settle()

        engine.goBack()
        waitUntil("touched page") { activeTab.url == "$site/links" }
        settle()
        assertThat(activeTab.url).isEqualTo("$site/links")
    }

    @Test
    fun backInANewTabThatForwardsByItself_returnsToThePageThatOpenedIt() = onEngine {
        server.body = "<p>end</p>"
        server.bodies["/links"] = "<a href='/hop' target=_blank>open</a>"
        server.bodies["/hop"] = FORWARDS_BY_ITSELF
        tapOn("$site/links")
        waitUntil("last page") { tabCount == 2 && activeTab.url == "$site/end" && !activeTab.isLoading }
        settle()

        engine.goBack()
        waitUntil("page that opened the tab") { tabCount == 1 && activeTab.url == "$site/links" }
    }

    @Test
    fun backInANewTabThatKeepsAddingHistory_returnsToThePageThatOpenedIt() = onEngine {
        server.bodies["/links"] = "<a href='/trap' target=_blank>open</a>"
        server.bodies["/trap"] = """
            <button>touch</button>
            <script>
              const push = () => history.pushState({}, '', '/trap?' + Math.random());
              push();
              addEventListener('popstate', push);
            </script>
        """
        tapOn("$site/links")
        waitUntil("new tab") { tabCount == 2 && "/trap?" in activeTab.url && !activeTab.isLoading }
        settle()
        tap()
        settle()

        repeat(3) {
            if (tabCount == 2) {
                engine.goBack()
                settle()
            }
        }
        waitUntil("page that opened the tab") { tabCount == 1 && activeTab.url == "$site/links" }
    }

    private fun limitTabs(count: Int) = tabManager.applyTabCapacityPolicy(
        maxTabs = count,
        thumbnailsEnabled = true,
        closedTabMemoryEnabled = true,
    )

    /** A link that an ad script opens in a new tab, once, while it sends this page to an ad. */
    private fun popunder(then: String) = """
        <a href='/target'>open</a>
        <script>
          const a = document.querySelector('a');
          a.addEventListener('click', event => {
            event.preventDefault();
            window.open(a.href, '_blank');
            document.location = '$otherSite/ad';
            $then
          }, { once: true });
        </script>
    """

    private val tabCount get() = tabManager.getState().value.tabCount

    /** Loads [url] and touches its middle, which the link or button of the page fills. */
    private suspend fun tapOn(url: String) {
        load(url)
        tap()
    }

    private suspend fun tap() {
        val controller = checkNotNull(engine.currentSession).panZoomController
        val downTime = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, 500f, 900f, 0)
            controller.onTouchEvent(event)
            event.recycle()
            delay(TAP_MILLIS)
        }
    }

    private companion object {
        const val TAP_MILLIS = 80L

        /** Leaves for the last page once loaded, so that it stays in the history. */
        const val FORWARDS_BY_ITSELF =
            "<script>addEventListener('load', () => setTimeout(() => location.href = '/end', 300))</script>"
    }
}
