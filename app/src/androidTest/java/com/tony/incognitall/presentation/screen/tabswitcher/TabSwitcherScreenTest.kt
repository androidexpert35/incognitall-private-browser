package com.tony.incognitall.presentation.screen.tabswitcher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.R
import com.tony.incognitall.presentation.screen.browser.components.BrowserBottomChrome
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import com.tony.incognitall.presentation.viewmodel.browser.TabSwitcherTabUiModel
import com.tony.incognitall.presentation.viewmodel.browser.TabSwitcherUiModel
import com.tony.incognitall.testing.PHONE_DENSITY
import com.tony.incognitall.testing.PHONE_TAG
import com.tony.incognitall.testing.SimulatedPhone
import com.tony.incognitall.testing.saveCapture
import java.util.UUID
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The tab list: its capture, sizes, long titles and many tabs, and its actions. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalLayoutApi::class)
class TabSwitcherScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var width by mutableStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var model by mutableStateOf(modelOf(emptyList()))
    private var isSingleTab by mutableStateOf(false)
    private val events = mutableListOf<String>()

    private fun tab(title: String, site: String, isActive: Boolean = false) = TabSwitcherTabUiModel(
        id = UUID.randomUUID(),
        title = title,
        subtitle = site,
        isActive = isActive,
    )

    private fun modelOf(tabs: List<TabSwitcherTabUiModel>) = TabSwitcherUiModel(
        visibleTabs = tabs.toImmutableList(),
        allTabsCount = tabs.size,
        filteredTabsCount = tabs.size,
    )

    private fun show() {
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                TabSwitcherScreen(
                    uiModel = model,
                    onSearchQueryChange = {},
                    onBack = { events += "back" },
                    onNewTab = { events += "new" },
                    onCloseTab = { events += "close" },
                    onSwitchToTab = { events += "switch" },
                    onWipe = { events += "wipe" },
                    isSingleTab = isSingleTab,
                    onChangeLevel = { events += "level" },
                )
            }
        }
    }

    @Test
    fun withASingleTabTheNewTabButtonAsksFirst() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ultra = context.getString(R.string.settings_protection_level_maximum)
        val plus = context.getString(R.string.tab_switcher_new_tab_locked_content_description, ultra)
        isSingleTab = true
        model = modelOf(listOf(tab("Come si allestisce una camera oscura", "quaderni.example", isActive = true)))
        show()
        composeRule.onNodeWithTag(PHONE_TAG).saveCapture("tabs-ultra")

        for ((label, event) in listOf(
            R.string.single_tab_notice_stay to null,
            R.string.single_tab_notice_restart to "new",
            R.string.single_tab_notice_change_level to "level",
        )) {
            events.clear()
            composeRule.onNodeWithContentDescription(plus).performClick()
            assertThat(events).isEmpty()
            composeRule.onNodeWithText(context.getString(label)).performClick()
            composeRule.waitForIdle()
            assertThat(events).isEqualTo(listOfNotNull(event))
            composeRule.onNodeWithText(context.getString(label)).assertDoesNotExist()
        }
    }

    @Test
    fun capture() {
        model = modelOf(
            listOf(
                tab("Come si allestisce una camera oscura", "quaderni.example", isActive = true),
                tab("Orari dei treni regionali", "treni.example"),
                tab("Ricetta del pane a lunga lievitazione", "forno.example"),
            ),
        )
        show()
        composeRule.onNodeWithTag(PHONE_TAG).saveCapture("tabs")
    }

    @Test
    fun fifteenTabsWithLongTitlesKeepTheirControls() {
        val tabs = (1..15).map {
            tab("Tab $it " + "with a very long title ".repeat(8), "a-very-long-site-name.example")
        }
        model = modelOf(tabs)
        show()
        for ((screenWidth, scale) in listOf(320 to 1f, 411 to 1f, 360 to 1.3f, 320 to 1.3f)) {
            width = screenWidth
            fontScale = scale
            composeRule.waitForIdle()
            assertControlsFit("$screenWidth x$scale")
        }
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(tabs.last().title))
        composeRule.onNodeWithText(tabs.last().title).assertExists()
    }

    private fun assertControlsFit(screen: String) {
        val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot
        val minimum = 48 * PHONE_DENSITY - 1f
        val controls = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        for (control in controls) {
            val name = "$screen: ${control.config}"
            assertWithMessage("$name width").that(control.touchBoundsInRoot.width).isAtLeast(minimum)
            assertWithMessage("$name right").that(control.boundsInRoot.right).isAtMost(phone.right)
            assertWithMessage("$name left").that(control.boundsInRoot.left).isAtLeast(phone.left)
        }
        for ((index, first) in controls.withIndex()) {
            for (second in controls.drop(index + 1)) {
                assertWithMessage("$screen: ${first.config} overlaps ${second.config}")
                    .that(first.boundsInRoot.overlaps(second.boundsInRoot)).isFalse()
            }
        }
        // The bar stays on screen whatever the list holds.
        for (description in listOf("Close tab switcher", "New tab")) {
            val node = composeRule.onNodeWithContentDescription(description).fetchSemanticsNode()
            assertWithMessage("$screen: $description").that(node.boundsInRoot.bottom)
                .isAtMost(phone.bottom)
            assertWithMessage("$screen: $description").that(node.touchBoundsInRoot.height)
                .isAtLeast(minimum)
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("15 tabs open").fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertWithMessage("$screen: heading").that(layouts.single().isLineEllipsized(0)).isFalse()
    }

    /** The buttons must not jump when the user goes from a page to the list and back. */
    @Test
    fun bottomRowSitsWhereTheBrowserBarHasIt() {
        var showBrowserBar by mutableStateOf(false)
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                if (showBrowserBar) {
                    Box(Modifier.fillMaxSize()) {
                        BrowserBottomChrome(
                            state = BrowserUiState(),
                            navigationInset = WindowInsets.navigationBarsIgnoringVisibility
                                .asPaddingValues().calculateBottomPadding(),
                            onIntent = {},
                            onShowTabSwitcher = {},
                            onOpenFavourites = {},
                            onOpenMenu = {},
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    }
                } else {
                    TabSwitcherScreen(TabSwitcherUiModel(), {}, {}, {}, {}, {}, {})
                }
            }
        }
        for (phoneWidth in listOf(320, 360, 411)) {
            width = phoneWidth
            showBrowserBar = false
            composeRule.waitForIdle()
            val inTabs = composeRule.onNodeWithText("Wipe").fetchSemanticsNode().boundsInRoot
            showBrowserBar = true
            composeRule.waitForIdle()
            val inBrowser = composeRule.onNodeWithText("Wipe").fetchSemanticsNode().boundsInRoot
            assertWithMessage("$phoneWidth dp").that(inTabs).isEqualTo(inBrowser)
        }
    }

    @Test
    fun theListRisesFromBehindAStillBar() {
        var position by mutableStateOf(1f)
        var barHeight = 0
        model = modelOf(listOf(tab("First", "one.example", isActive = true)))
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                TabSwitcherScreen(
                    model, {}, {}, {}, {}, {}, {},
                    motion = TabsMotion({ position }, { position }),
                    onBarHeightChange = { barHeight = it },
                )
            }
        }
        fun top(text: String) =
            composeRule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
        val wipe = composeRule.onNodeWithText("Wipe").fetchSemanticsNode().boundsInRoot
        val card = top("First")
        val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot

        for (step in listOf(0f, 0.5f)) {
            position = step
            composeRule.waitForIdle()
            assertThat(composeRule.onNodeWithText("Wipe").fetchSemanticsNode().boundsInRoot)
                .isEqualTo(wipe)
            val travelled = (1f - step) * (phone.height - barHeight)
            assertThat(top("First")).isWithin(1f).of(card + travelled)
        }
    }

    /** The browser's controls, still visible, lie under other ones of this bar. */
    @Test
    fun onlyWipeTakesTapsWhileTheBarIsFading() {
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                TabSwitcherScreen(
                    model, {}, { events += "back" }, { events += "new" }, {}, {}, { events += "wipe" },
                    motion = TabsMotion({ 1f }, { 0.5f }),
                )
            }
        }
        composeRule.onNodeWithContentDescription("Close tab switcher").performClick()
        composeRule.onNodeWithContentDescription("New tab").performClick()
        composeRule.onNode(hasSetTextAction()).performTouchInput { click() }
        composeRule.onNode(hasSetTextAction()).assertIsNotFocused()
        // A long press wipes at once; a tap would ask first.
        composeRule.onNodeWithText("Wipe").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertThat(events).containsExactly("wipe")
    }

    @Test
    fun rowsAndBarReachTheirActions() {
        model = modelOf(
            listOf(tab("First", "one.example", isActive = true), tab("Second", "two.example")),
        )
        show()
        composeRule.onNodeWithText("Second").performClick()
        composeRule.onNodeWithContentDescription("Close Second").performClick()
        composeRule.onNodeWithContentDescription("Close tab switcher").performClick()
        composeRule.onNodeWithContentDescription("New tab").performClick()
        composeRule.onNodeWithText("First").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertThat(events).containsExactly("switch", "close", "back", "new", "close").inOrder()
    }
}
