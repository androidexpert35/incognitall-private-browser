package com.tony.incognitall.data.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.data.browser.EngineHarness.activeTab
import com.tony.incognitall.data.browser.EngineHarness.engine
import com.tony.incognitall.data.browser.EngineHarness.onEngine
import com.tony.incognitall.data.browser.EngineHarness.reported
import com.tony.incognitall.data.browser.EngineHarness.settle
import com.tony.incognitall.data.browser.EngineHarness.tabManager
import com.tony.incognitall.data.browser.EngineHarness.waitUntil
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import java.io.File
import javax.inject.Provider
import java.util.UUID
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

/** What is remembered of closed tabs, and everything that must make it disappear. */
@RunWith(AndroidJUnit4::class)
class ClosedTabDeviceTest {
    private val canReopen get() = tabManager.getState().value.canReopenClosedTab

    private fun policy(level: ProtectionLevel): ProtectionPolicy = ProtectionPolicyResolver()
        .resolve(level, UserProtectionPreferences(true, CookieBlockingMode.default, true, true, null))

    /** Opens a tab that shows [ADDRESS] as far as the tab list knows, and returns it. */
    private fun openPageTab(manager: TabManagerImpl = tabManager): BrowserTab {
        manager.addTab()
        val tab = checkNotNull(manager.activeTab).copy(url = ADDRESS)
        manager.updateTab(tab)
        return tab
    }

    private suspend fun closePageAt(level: ProtectionLevel) {
        engine.applyProtectionPolicy(policy(level))
        tabManager.closeTab(openPageTab().id)
        settle()
    }

    @Test
    fun aClosedTabOpensAgainInANewMobileTab_once() = onEngine {
        engine.applyProtectionPolicy(policy(ProtectionLevel.PRIVATE))
        val tab = openPageTab()
        tabManager.updateTab(tab.copy(isDesktopSite = true))
        tabManager.closeTab(tab.id)
        assertThat(canReopen).isTrue()
        reported.clear()

        tabManager.reopenClosedTab()

        waitUntil("the address is requested") { reported.any { it.url == ADDRESS } }
        assertThat(activeTab.id).isNotEqualTo(tab.id)
        assertThat(activeTab.isDesktopSite).isFalse()
        assertThat(canReopen).isFalse()
        val count = tabManager.getState().value.tabCount
        tabManager.reopenClosedTab()
        assertThat(tabManager.getState().value.tabCount).isEqualTo(count)
    }

    @Test
    fun theLastTabCanBeReopened() = onEngine {
        engine.applyProtectionPolicy(policy(ProtectionLevel.HARDENED))
        val only = activeTab.copy(url = ADDRESS)
        tabManager.updateTab(only)
        tabManager.closeTab(only.id)
        assertThat(tabManager.getState().value.tabCount).isEqualTo(1)
        assertThat(canReopen).isTrue()
    }

    @Test
    fun aDiscardedPopupIsNotRemembered() = onEngine {
        engine.applyProtectionPolicy(policy(ProtectionLevel.PRIVATE))
        tabManager.discardTab(openPageTab().id)
        assertThat(canReopen).isFalse()
    }

    @Test
    fun atTheTabLimitTheClosedTabStaysRemembered() = onEngine {
        closePageAt(ProtectionLevel.HARDENED)
        while (tabManager.getState().value.tabCount < policy(ProtectionLevel.HARDENED).maxTabs) {
            tabManager.addTab()
        }
        val count = tabManager.getState().value.tabCount
        tabManager.reopenClosedTab()
        assertThat(tabManager.getState().value.tabCount).isEqualTo(count)
        assertThat(canReopen).isTrue()
    }

    @Test
    fun closingAllTabsForgets() = onEngine {
        closePageAt(ProtectionLevel.PRIVATE)
        assertThat(canReopen).isTrue()
        tabManager.closeAllTabs()
        assertThat(canReopen).isFalse()
    }

    /** Every change of level, up or down, clears the browsing data. */
    @Test
    fun clearingBrowsingDataForgets() = onEngine {
        closePageAt(ProtectionLevel.HARDENED)
        assertThat(canReopen).isTrue()
        engine.clearBrowsingData()
        assertThat(canReopen).isFalse()
    }

    /** The last step of a level change: a tab may be closed while the data is being cleared. */
    @Test
    fun reloadingAfterALevelChangeForgets() = onEngine {
        closePageAt(ProtectionLevel.PRIVATE)
        assertThat(canReopen).isTrue()
        engine.reloadActiveSessions()
        assertThat(canReopen).isFalse()
    }

    @Test
    fun theMaximumLevelForgetsAndRemembersNothing() = onEngine {
        closePageAt(ProtectionLevel.PRIVATE)
        assertThat(canReopen).isTrue()
        engine.applyProtectionPolicy(policy(ProtectionLevel.MAXIMUM))
        settle()
        assertThat(canReopen).isFalse()
        closePageAt(ProtectionLevel.MAXIMUM)
        assertThat(canReopen).isFalse()

        engine.applyProtectionPolicy(policy(ProtectionLevel.PRIVATE))
        settle()
        assertThat(canReopen).isFalse()
    }

    /** Wipe, panic close and background wipe all end in this call. */
    @Test
    fun endingTheSessionForgets() = onEngine {
        val own = TabManagerImpl(Provider { EngineHarness.runtime })
        val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(true).build())
        session.open(EngineHarness.runtime)
        own.registerInitialSession(UUID.randomUUID(), session)
        own.applyTabCapacityPolicy(
            maxTabs = 5,
            thumbnailsEnabled = false,
            closedTabMemoryEnabled = true,
        )
        own.closeTab(openPageTab(own).id)
        assertThat(own.getState().value.canReopenClosedTab).isTrue()

        own.destroySessions()

        assertThat(own.getState().value.canReopenClosedTab).isFalse()
        own.reopenClosedTab()
        assertThat(own.getState().value.tabs).isEmpty()
    }

    @Test
    fun aClosedTabLeavesNoAddressInFilesOrLog() = onEngine {
        closePageAt(ProtectionLevel.PRIVATE)
        tabManager.reopenClosedTab()
        waitUntil("the address is requested") { reported.any { it.url == ADDRESS } }
        settle()
        tabManager.closeTab(activeTab.id)
        settle()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val leaks = listOfNotNull(context.dataDir, context.externalCacheDir)
            .flatMap { it.walkTopDown().filter(File::isFile).toList() }
            .filter { file ->
                runCatching { HOST in file.readBytes().toString(Charsets.ISO_8859_1) }
                    .getOrDefault(false)
            }
        assertWithMessage("files").that(leaks.map { it.path }).isEmpty()
        val log = ProcessBuilder("logcat", "-d", "--pid=${android.os.Process.myPid()}")
            .start().inputStream.bufferedReader().readLines()
        assertThat(log).isNotEmpty()
        // Gecko logs each page load at debug level, closed tab or not. Release builds strip that.
        assertWithMessage("log")
            .that(log.filter { HOST in it && " D GeckoSession: handleMessage " !in it }).isEmpty()
    }

    private companion object {
        const val HOST = "closed-tab-marker.invalid"
        const val ADDRESS = "https://$HOST/"
    }
}
