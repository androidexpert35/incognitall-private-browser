package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.TabManagerState
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.viewmodel.browser.BrowserProtectionState
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState
import com.tony.incognitall.testing.PHONE_DENSITY
import com.tony.incognitall.testing.PHONE_TAG
import com.tony.incognitall.testing.SimulatedPhone
import com.tony.incognitall.testing.saveCapture
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The new tab and the protection summary: their captures, sizes and touch areas. */
@RunWith(AndroidJUnit4::class)
class ShieldAndNewTabTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var width by mutableStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var content by mutableStateOf<Content>(Content.NewTab)

    private sealed interface Content {
        data object NewTab : Content
        data class Summary(val policy: ProtectionPolicy, val address: String) : Content
    }

    private var protectionOpened = 0
    private var favourites by mutableStateOf<ImmutableList<Favourite>>(persistentListOf())
    private val favouritesOpened = mutableListOf<String>()
    private var settingsOpened = 0
    private val pagesOpened = mutableListOf<SettingsPage>()

    private fun policy(level: ProtectionLevel, adblock: Boolean = true) =
        ProtectionPolicyResolver().resolve(
            level,
            UserProtectionPreferences(
                adblockEnabled = adblock,
                cookieBlockingMode = CookieBlockingMode.default,
                safeBrowsingEnabled = true,
                ultraJavaScriptEnabled = true,
                backgroundWipeDelay = null,
            ),
        )

    private fun show() {
        composeRule.setContent {
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                when (val shown = content) {
                    Content.NewTab -> Column(Modifier.fillMaxSize()) {
                        NewTabScreen(
                            policy = policy(ProtectionLevel.PRIVATE),
                            onShowProtection = { protectionOpened++ },
                            favourites = favourites,
                            onOpenFavourite = favouritesOpened::add,
                            modifier = Modifier.weight(1f),
                        )
                        BrowserBottomChrome(
                            state = BrowserUiState(
                                protectionState = BrowserProtectionState.ACTIVE,
                                tabManagerState = TabManagerState(
                                    tabs = emptyList(),
                                    activeTabId = null,
                                    tabCount = 1,
                                ),
                            ),
                            navigationInset = 0.dp,
                            onIntent = {},
                            onShowTabSwitcher = {},
                            onOpenFavourites = {},
                            onOpenMenu = {},
                        )
                    }
                    is Content.Summary -> Box(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        ProtectionSummary(
                            policy = shown.policy,
                            address = shown.address,
                            onOpenSettings = {
                                settingsOpened++
                                pagesOpened += it
                            },
                            modifier = Modifier.background(
                                MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        )
                    }
                }
            }
        }
    }

    private val summaries by lazy {
        mapOf(
            "sheet-page" to Content.Summary(
                policy(ProtectionLevel.PRIVATE), "https://quaderni.example/camera",
            ),
            "sheet-home" to Content.Summary(policy(ProtectionLevel.PRIVATE), ""),
            "sheet-reduced" to Content.Summary(policy(ProtectionLevel.PRIVATE, adblock = false), ""),
            "sheet-hardened" to Content.Summary(policy(ProtectionLevel.HARDENED), ""),
        )
    }

    @Test
    fun eachTileAndTheLevelRowOpenTheirPage() {
        content = summaries.getValue("sheet-page")
        show()
        val controls = composeRule.onAllNodes(hasClickAction())
        repeat(controls.fetchSemanticsNodes().size) { controls[it].performScrollTo().performClick() }
        assertThat(pagesOpened).containsExactly(
            SettingsPage.COOKIES,
            SettingsPage.ADBLOCK,
            SettingsPage.HOME,
            SettingsPage.HOME,
            SettingsPage.LEVEL,
            SettingsPage.LEVEL,
            SettingsPage.LEVEL,
        ).inOrder()
    }

    @Test
    fun theNewestFavouritesAreOnTheNewTab() {
        favourites = (1..5).map { Favourite("https://site$it.example/", "Page $it") }.toImmutableList()
        show()
        composeRule.onNodeWithTag(PHONE_TAG).saveCapture("new-tab-favourites")
        for ((phoneWidth, scale) in listOf(320 to 1f, 320 to 1.3f, 411 to 1f)) {
            width = phoneWidth
            fontScale = scale
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Page 4").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Details").performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("Page 5").assertDoesNotExist()
        composeRule.onNodeWithText("Page 2").performScrollTo().performClick()
        assertThat(favouritesOpened).containsExactly("https://site2.example/")
        favourites = persistentListOf()
        composeRule.onNodeWithText("Favourites").assertDoesNotExist()
    }

    @Test
    fun captures() {
        show()
        composeRule.onNodeWithTag(PHONE_TAG).saveCapture("new-tab")
        for ((name, summary) in summaries) {
            content = summary
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(PHONE_TAG).saveCapture(name)
        }
    }

    @Test
    fun nothingIsCutAndTouchAreasStayLargeEnough() {
        show()
        val screens = listOf("new-tab" to Content.NewTab) +
            summaries.map { it.key to it.value }
        for ((screenWidth, scale) in listOf(320 to 1f, 411 to 1f, 360 to 1.3f, 320 to 1.3f)) {
            for ((name, shown) in screens) {
                width = screenWidth
                fontScale = scale
                content = shown
                composeRule.waitForIdle()
                assertFits("$name at $screenWidth x$scale")
            }
        }
    }

    private fun assertFits(screen: String) {
        val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot
        val minimum = 48 * PHONE_DENSITY - 1f
        val controls = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        for (control in controls) {
            val name = "$screen: ${control.config}"
            assertWithMessage("$name width").that(control.touchBoundsInRoot.width).isAtLeast(minimum)
            assertWithMessage("$name height").that(control.touchBoundsInRoot.height)
                .isAtLeast(minimum)
            assertWithMessage("$name left").that(control.boundsInRoot.left).isAtLeast(phone.left)
            assertWithMessage("$name right").that(control.boundsInRoot.right).isAtMost(phone.right)
        }
        for ((index, first) in controls.withIndex()) {
            for (second in controls.drop(index + 1)) {
                assertWithMessage("$screen: ${first.config} overlaps ${second.config}")
                    .that(first.boundsInRoot.overlaps(second.boundsInRoot)).isFalse()
            }
        }
        val texts = composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))
            .fetchSemanticsNodes()
        for (text in texts) {
            val layouts = mutableListOf<TextLayoutResult>()
            text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            val label = "$screen: ${layout.layoutInput.text}"
            for (line in 0 until layout.lineCount) {
                assertWithMessage("$label is cut").that(layout.isLineEllipsized(line)).isFalse()
            }
        }
    }

    @Test
    fun ringReadsAsOneSentenceAndRowsOpenTheirScreens() {
        content = summaries.getValue("sheet-page")
        show()
        composeRule.onNodeWithContentDescription("Six protections: 5 full, 1 basic").assertExists()
        composeRule.onNodeWithText("Ads and trackers").performClick()
        composeRule.onNodeWithText("Protection level: Daily").performClick()
        assertThat(settingsOpened).isEqualTo(2)

        content = summaries.getValue("sheet-reduced")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Six protections: 4 full, 1 basic, 1 off")
            .assertExists()
        composeRule.onNodeWithText("Ad blocking is off. Tap it to turn it back on.")
            .assertExists()

        content = Content.NewTab
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Protection level: Daily").performClick()
        assertThat(protectionOpened).isEqualTo(1)
    }

    @Test
    fun backClosesTheSheet() {
        var open by mutableStateOf(true)
        composeRule.setContent {
            com.tony.incognitall.presentation.ui.theme.ProportionalDensity {
                com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme {
                    if (open) {
                        ProtectionSummarySheet(
                            policy = policy(ProtectionLevel.PRIVATE),
                            address = "",
                            onOpenSettings = {},
                            onDismiss = { open = false },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(isDialog()).saveCapture("sheet-window")

        Espresso.pressBack()
        composeRule.waitForIdle()

        assertThat(open).isFalse()
        assertThat(composeRule.onAllNodesWithText("Shields active").fetchSemanticsNodes()).isEmpty()
    }
}
