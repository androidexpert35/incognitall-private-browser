package com.tony.incognitall.data.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.data.browser.EngineHarness.activeTab
import com.tony.incognitall.data.browser.EngineHarness.engine
import com.tony.incognitall.data.browser.EngineHarness.load
import com.tony.incognitall.data.browser.EngineHarness.onEngine
import com.tony.incognitall.data.browser.EngineHarness.page
import com.tony.incognitall.data.browser.EngineHarness.settle
import com.tony.incognitall.data.browser.EngineHarness.waitUntil
import com.tony.incognitall.domain.model.BrowserTab
import org.junit.Test
import org.junit.runner.RunWith

/** Proves on a real Gecko runtime that Home keeps the page in the history of the tab. */
@RunWith(AndroidJUnit4::class)
class HomePageDeviceTest {

    @Test
    fun home_isAStepInTheHistoryOfTheTab() = onEngine {
        load(page("Lamp"))
        val lamp = activeTab
        engine.navigate(BrowserTab.HOME_URL)
        waitUntil("home") { activeTab.isHome && !activeTab.isLoading && activeTab.canGoBack }
        settle()
        assertThat(activeTab.url).isEmpty()
        assertThat(activeTab.title).isEmpty()

        engine.goBack()
        waitUntil("page again") { activeTab.title == "Lamp" && activeTab.canGoForward }
        assertThat(activeTab.url).isEqualTo(lamp.url)
        assertThat(activeTab.isHome).isFalse()

        engine.goForward()
        waitUntil("home again") { activeTab.isHome }
        settle()
        assertThat(activeTab.url).isEmpty()
        assertThat(activeTab.title).isEmpty()
    }

    @Test
    fun aPageOnPlainAboutBlank_isNotHome() = onEngine {
        load(page("Lamp"))
        engine.navigate("about:blank")
        waitUntil("blank") { activeTab.url.isEmpty() && !activeTab.isLoading }
        settle()
        assertThat(activeTab.isHome).isFalse()
    }
}
