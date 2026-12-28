package com.tony.incognitall.presentation.navigation

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.presentation.screen.browser.BrowserCover
import org.junit.Test

class ScreenTransitionsTest {

    private val browser = AppRoutes.browser.routePattern
    private val tabSwitcher = AppRoutes.tabSwitcher.routePattern
    private val settingsPages = SettingsPage.entries.map { it.route.routePattern }

    @Test
    fun `settings pages rise over the browser and go down to it`() {
        settingsPages.forEach { page ->
            assertBothWays(browser, page, ScreenMovement.RISE)
        }
    }

    @Test
    fun `settings pages slide between each other`() {
        settingsPages.forEach { from ->
            settingsPages.filter { it != from }.forEach { to ->
                assertBothWays(from, to, ScreenMovement.SLIDE)
            }
        }
    }

    @Test
    fun `only the list of the tab switcher moves over the browser and back`() {
        assertBothWays(browser, tabSwitcher, ScreenMovement.TABS)
    }

    @Test
    fun `settings pages rise over the tab switcher`() {
        settingsPages.forEach { page ->
            assertBothWays(tabSwitcher, page, ScreenMovement.RISE)
        }
    }

    @Test
    fun `a screen does not move to itself`() {
        assertBothWays(browser, browser, ScreenMovement.NONE)
    }

    @Test
    fun `unknown and missing routes do not move`() {
        (settingsPages + browser + tabSwitcher).forEach { known ->
            assertBothWays(known, "unknown", ScreenMovement.NONE)
            assertBothWays(known, null, ScreenMovement.NONE)
        }
        assertBothWays(null, null, ScreenMovement.NONE)
    }

    @Test
    fun `only the lower screen of a movement is dimmed`() {
        val roles = ScreenRoles()
        roles.note(ScreenMovement.RISE, upperId = "home", lowerId = "browser")

        assertThat(roles.isCovered("browser")).isTrue()
        assertThat(roles.isCovered("home")).isFalse()
        assertThat(roles.upperMovement("home")).isEqualTo(ScreenMovement.RISE)
        assertThat(roles.upperMovement("browser")).isEqualTo(ScreenMovement.NONE)
    }

    @Test
    fun `a second back leaves the screen still going away on top`() {
        val roles = ScreenRoles()
        roles.note(ScreenMovement.SLIDE, upperId = "level", lowerId = "home")
        roles.note(ScreenMovement.RISE, upperId = "home", lowerId = "browser")

        assertThat(roles.isCovered("level")).isFalse()
        assertThat(roles.upperMovement("level")).isEqualTo(ScreenMovement.SLIDE)
    }

    @Test
    fun `screens that do not move or left the display have no role`() {
        val roles = ScreenRoles()
        roles.note(ScreenMovement.NONE, upperId = "home", lowerId = "tabs")
        assertThat(roles.isCovered("tabs")).isFalse()

        roles.note(ScreenMovement.RISE, upperId = "home", lowerId = "browser")
        roles.forget("browser")
        assertThat(roles.isCovered("browser")).isFalse()
    }

    @Test
    fun `the browser is covered by any other destination on display`() {
        assertThat(browserCover(emptyList(), isBrowserShown = true)).isEqualTo(BrowserCover.FULL)
        assertThat(browserCover(listOf(browser), isBrowserShown = true)).isEqualTo(BrowserCover.NONE)
        (settingsPages + tabSwitcher).forEach { other ->
            assertThat(browserCover(listOf(browser, other), isBrowserShown = true)).isEqualTo(BrowserCover.PARTIAL)
            assertThat(browserCover(listOf(other, browser), isBrowserShown = true)).isEqualTo(BrowserCover.PARTIAL)
            assertThat(browserCover(listOf(other), isBrowserShown = true)).isEqualTo(BrowserCover.FULL)
        }
        assertThat(browserCover(settingsPages.take(2), isBrowserShown = true)).isEqualTo(BrowserCover.FULL)
        // A cancelled back gesture leaves the browser listed, with its destination gone.
        assertThat(browserCover(listOf(browser, settingsPages.first()), isBrowserShown = false))
            .isEqualTo(BrowserCover.FULL)
    }

    private fun assertBothWays(first: String?, second: String?, expected: ScreenMovement) {
        assertThat(screenMovement(first, second)).isEqualTo(expected)
        assertThat(screenMovement(second, first)).isEqualTo(expected)
    }
}
