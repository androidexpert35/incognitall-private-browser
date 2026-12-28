package com.tony.incognitall.presentation.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.BlocklistKey
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState
import com.tony.incognitall.testing.PHONE_DENSITY
import com.tony.incognitall.testing.PHONE_TAG
import com.tony.incognitall.testing.SimulatedPhone
import com.tony.incognitall.testing.saveCapture
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentMap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Captures of the settings pages and checks that they fit narrow screens and large fonts. */
@RunWith(AndroidJUnit4::class)
class SettingsPagesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var width by mutableStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var shown by mutableStateOf<Pair<String, SettingsUiState>?>(null)
    private val events = mutableListOf<SettingsUiEvent>()

    private val previews = ProtectionLevel.entries.associateWith {
        ProtectionPolicyResolver().resolve(
            it,
            UserProtectionPreferences(
                adblockEnabled = true,
                cookieBlockingMode = CookieBlockingMode.STANDARD,
                safeBrowsingEnabled = true,
                ultraJavaScriptEnabled = true,
                backgroundWipeDelay = null,
            ),
        )
    }.toPersistentMap()

    private val lists = listOf(
        BlocklistKey.EASYLIST to 65_000,
        BlocklistKey.EASYPRIVACY to 43_000,
        BlocklistKey.EASYLIST_COOKIE to 12_000,
        BlocklistKey.ISTILLDONTCARE_COOKIE to 0,
    ).map { (key, rules) ->
        BlocklistMeta(
            key = key,
            lastUpdated = if (rules > 0) System.currentTimeMillis() else 0L,
            version = "",
            ruleCount = rules,
            isLoaded = rules > 0,
        )
    }.toImmutableList()

    private val daily = SettingsUiState(levelPreviews = previews, blocklistMeta = lists)
    private val hardened = daily.withPolicy(previews.getValue(ProtectionLevel.HARDENED))

    private val pages: Map<String, @Composable (SettingsUiState, (SettingsUiEvent) -> Unit) -> Unit> =
        mapOf(
            "home" to { state, onEvent -> SettingsHomePage(state, onEvent) },
            "level" to { state, onEvent -> LevelPage(state, onEvent, openTabs = 3) },
            "wipe" to { state, onEvent -> WipePage(state, onEvent) },
            "cookies" to { state, onEvent -> CookiesPage(state, onEvent) },
            "adblock" to { state, onEvent -> AdblockPage(state, onEvent) },
            "search" to { state, onEvent -> SearchPage(state, onEvent) },
            "text" to { state, onEvent -> TextSizePage(state, onEvent) },
            "about" to { _, onEvent -> AboutPage(onEvent, onOpenPrivacyPolicy = {}) },
        )

    private val screens = listOf(
        Triple("settings-home", "home", daily),
        Triple("settings-locked", "home", hardened),
        Triple("set-level", "level", daily.copy(previewedProtectionLevel = ProtectionLevel.HARDENED)),
        Triple("set-level-ultra", "level", daily.copy(previewedProtectionLevel = ProtectionLevel.MAXIMUM)),
        Triple("set-level-applying", "level", daily.copy(
            previewedProtectionLevel = ProtectionLevel.HARDENED,
            isApplyingProtectionLevel = true,
        )),
        Triple("set-wipe", "wipe", hardened),
        Triple("set-wipe-never", "wipe", hardened.copy(backgroundWipePolicy = BackgroundWipePolicy.Disabled)),
        Triple("set-cookies", "cookies", daily),
        Triple("set-cookies-locked", "cookies", hardened),
        Triple("set-cookies-allow", "cookies", daily.copy(cookieBlockingMode = CookieBlockingMode.DISABLED)),
        Triple("set-adblock", "adblock", daily),
        Triple("set-adblock-locked", "adblock", hardened.copy(listsStatus = "Filter lists are already up to date.")),
        Triple("set-search", "search", daily),
        Triple("set-text", "text", daily),
        Triple("set-text-200", "text", daily.copy(textSizePercent = 200)),
        Triple("set-about", "about", daily),
    )

    private fun show() {
        composeRule.setContent {
            val (page, state) = shown ?: return@setContent
            SimulatedPhone(width, width * 844 / 390, fontScale) {
                key(page) { pages.getValue(page)(state) { events += it } }
            }
        }
    }

    @Test
    fun capture() {
        show()
        for ((name, page, state) in screens) {
            shown = page to state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(PHONE_TAG).saveCapture(name)
        }
    }

    @Test
    fun pagesFitNarrowScreensAndLargeFonts() {
        show()
        for ((name, page, state) in screens) {
            for ((screenWidth, scale) in listOf(320 to 1f, 411 to 1f, 360 to 1.3f, 320 to 1.3f)) {
                width = screenWidth
                fontScale = scale
                shown = page to state
                composeRule.waitForIdle()
                assertFits("$name $screenWidth x$scale")
            }
        }
    }

    private fun assertFits(screen: String) {
        val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot
        val minimum = 48 * PHONE_DENSITY - 1f
        val controls = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        for (control in controls) {
            val name = "$screen: ${control.config}"
            val touch = control.touchBoundsInRoot
            assertWithMessage("$name right").that(control.boundsInRoot.right).isAtMost(phone.right + 1f)
            assertWithMessage("$name left").that(control.boundsInRoot.left).isAtLeast(phone.left - 1f)
            // A control scrolled partly out of view reports clipped bounds, so use its size.
            assertWithMessage("$name width")
                .that(maxOf(control.size.width.toFloat(), touch.width)).isAtLeast(minimum)
            assertWithMessage("$name height")
                .that(maxOf(control.size.height.toFloat(), touch.height)).isAtLeast(minimum)
        }
        for ((index, first) in controls.withIndex()) {
            for (second in controls.drop(index + 1)) {
                assertWithMessage("$screen: ${first.config} overlaps ${second.config}")
                    .that(first.boundsInRoot.overlaps(second.boundsInRoot)).isFalse()
            }
        }
        val texts = composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
        for (node in texts) {
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            // A pixel of rounding is not a cut, so the lines are compared with the box.
            val layout = layouts.single()
            val text = "$screen: ${node.config[SemanticsProperties.Text]}"
            assertWithMessage("$text ends").that(layout.multiParagraph.didExceedMaxLines).isFalse()
            val last = layout.lineCount - 1
            assertWithMessage("$text bottom").that(layout.getLineBottom(last))
                .isAtMost(layout.size.height + 1f)
            for (line in 0..last) {
                assertWithMessage("$text width")
                    .that(layout.getLineRight(line) - layout.getLineLeft(line))
                    .isAtMost(layout.size.width + 1f)
            }
        }
    }
}
