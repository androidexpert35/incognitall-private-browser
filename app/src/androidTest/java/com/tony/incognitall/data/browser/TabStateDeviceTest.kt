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
import org.junit.Test
import org.junit.runner.RunWith

/** Proves on a real Gecko runtime that each tab keeps its own page state while others are used. */
@RunWith(AndroidJUnit4::class)
class TabStateDeviceTest {

    @Test
    fun tabShownAgain_keepsAddressTitleAndHistory() = onEngine {
        load(page("First"))
        load(page("Second"))
        val first = activeTab
        assertThat(first.canGoBack).isTrue()

        tabManager.addTab()
        load(page("Other"))
        reported.clear()
        tabManager.switchToTab(first.id)
        settle()

        assertThat(activeTab.copy(thumbnailBytes = null)).isEqualTo(first)
        assertThat(engine.canGoBack).isTrue()
        assertWithMessage("addresses reported").that(reported.map { it.url }.toSet())
            .containsExactly(first.url)

        engine.goBack()
        waitUntil("went back") { activeTab.title == "First" && activeTab.canGoForward }
    }

    @Test
    fun nextPage_neverCarriesTheTitleOfTheOneBefore() = onEngine {
        load(page("First"))
        val second = page("Second")
        reported.clear()
        load(second)
        assertThat(activeTab.title).isEqualTo("Second")
        assertThat(reported.filter { it.url == second }.map { it.title }).doesNotContain("First")
        engine.goBack()
        waitUntil("title is back") { activeTab.title == "First" }
    }

    @Test
    fun rapidSwitching_neverMixesTabs() = onEngine {
        load(page("One"))
        val one = activeTab
        tabManager.addTab()
        load(page("Two"))
        val two = activeTab
        reported.clear()

        repeat(20) {
            tabManager.switchToTab(one.id)
            tabManager.switchToTab(two.id)
        }
        tabManager.switchToTab(one.id)
        settle()

        assertThat(activeTab.id).isEqualTo(one.id)
        assertThat(tabManager.getState().value.tabs.map { it.id to it.url })
            .containsExactly(one.id to one.url, two.id to two.url).inOrder()
        assertThat(reported.map { it.id to it.url }.toSet())
            .containsExactly(one.id to one.url, two.id to two.url)
    }

    @Test
    fun pageLoadingInHiddenTab_isUpToDateWhenShown() = onEngine {
        load(page("Start"))
        val id = activeTab.id
        val target = page("Finished later")
        engine.navigate(target)
        tabManager.addTab()

        waitUntil("hidden tab loaded") {
            tabManager.getState().value.tabs.first { it.id == id }
                .let { it.url == target && it.title == "Finished later" && !it.isLoading }
        }
        assertThat(activeTab.url).isEmpty()

        tabManager.switchToTab(id)
        settle()
        assertThat(activeTab.url).isEqualTo(target)
        assertThat(activeTab.canGoBack).isTrue()
    }

    @Test
    fun untitledAndBlankTabs_keepTheirOwnState() = onEngine {
        load(page("Titled"))
        load(page(title = null))
        val untitled = activeTab
        assertThat(untitled.title.orEmpty()).isNotEqualTo("Titled")

        tabManager.addTab()
        settle()
        val blank = activeTab
        assertThat(blank.url).isEmpty()
        assertThat(blank.title).isEmpty()
        assertThat(blank.isLoading).isFalse()

        tabManager.switchToTab(untitled.id)
        settle()
        assertThat(activeTab.copy(thumbnailBytes = null)).isEqualTo(untitled)

        tabManager.switchToTab(blank.id)
        settle()
        assertThat(activeTab.url).isEmpty()
        assertThat(activeTab.canGoBack).isFalse()
        assertThat(engine.canGoBack).isFalse()
    }

    @Test
    fun hiddenTabThatCrashed_isLoadedAgainWhenShown() = onEngine {
        load(page("Survivor"))
        val survivor = activeTab
        val session = checkNotNull(engine.currentSession)
        tabManager.addTab()
        settle()
        session.loadUri("about:crashcontent")
        waitUntil("content process gone") { !session.isOpen }
        reported.clear()

        tabManager.switchToTab(survivor.id)
        waitUntil("page restored") { activeTab.title == "Survivor" && !activeTab.isLoading }
        settle()

        assertThat(activeTab.url).isEqualTo(survivor.url)
        assertThat(activeTab.canGoBack).isFalse()
        assertWithMessage("addresses reported").that(reported.map { it.url }.toSet())
            .containsExactly(survivor.url)
    }

    @Test
    fun visibleTabThatCrashed_keepsItsAddressWhileItLoadsAgain() = onEngine {
        load(page("Visible"))
        val visible = activeTab
        reported.clear()
        checkNotNull(engine.currentSession).loadUri("about:crashcontent")
        waitUntil("reloading") { reported.any { it.isLoading && it.url == visible.url } }
        waitUntil("page restored") { !activeTab.isLoading && activeTab.title == "Visible" }
        settle()

        assertThat(activeTab.url).isEqualTo(visible.url)
        assertThat(checkNotNull(engine.currentSession).isOpen).isTrue()
    }

    @Test
    fun blankTabThatCrashed_staysBlank() = onEngine {
        checkNotNull(engine.currentSession).loadUri("about:crashcontent")
        settle()
        waitUntil("reopened") { checkNotNull(engine.currentSession).isOpen }
        settle()

        assertThat(activeTab.url).isEmpty()
        assertThat(activeTab.isLoading).isFalse()
        load(page("Works again"))
        assertThat(activeTab.title).isEqualTo("Works again")
    }
}
