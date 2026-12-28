package com.tony.incognitall.presentation.screen.guide

import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.testing.saveCapture
import com.tony.incognitall.presentation.viewmodel.guide.GuideStep
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState
import com.tony.incognitall.testing.SimulatedPhone
import java.util.Locale
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentMap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What the guide says about the recommended level and the wipe after leaving. */
@RunWith(AndroidJUnit4::class)
class GuideScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val isChoice = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    private val policies = ProtectionLevel.entries.associateWith {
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

    private val singleLineLabels = listOf(
        R.string.guide_choose,
        R.string.guide_recommended_settings,
        R.string.guide_continue,
        R.string.guide_start,
        R.string.guide_edit,
        R.string.guide_recommended,
        R.string.browser_wipe_label,
        R.string.settings_protection_level_private,
        R.string.settings_protection_level_hardened,
        R.string.settings_protection_level_maximum,
        R.string.settings_section_protection_level,
        R.string.settings_level_wipe,
        R.string.settings_level_tabs,
        R.string.guide_row_sites,
        R.string.guide_row_location,
        R.string.guide_row_recognition,
        R.string.guide_sites_some,
        R.string.guide_tabs_many,
        R.string.guide_location_denied,
        R.string.guide_defense_full,
    )

    private fun text(id: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(state: GuideUiState) {
        composeRule.setContent {
            IncognitAllPrivateBrowserTheme { GuideScreen(state = state, onEvent = {}) }
        }
    }

    private fun exitState(level: ProtectionLevel, wipe: BackgroundWipePolicy) = GuideUiState(
        isFirstRun = true,
        step = GuideStep.EXIT,
        selectedLevel = level,
        wipePolicies = persistentMapOf(level to wipe),
    )

    @Test
    fun labelsDoNotWrapAndWordsAreNotBrokenInAnyLanguage() {
        var shown by mutableStateOf("en" to GuideStep.LEVEL)
        composeRule.setContent {
            val (language, step) = shown
            key(language, step) {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.Locales(LocaleList(language)),
                ) {
                    SimulatedPhone(widthDp = 390, heightDp = 844, fontScale = 1f) {
                        GuideScreen(state = fullState(step), onEvent = {})
                    }
                }
            }
        }

        listOf("it", "es", "pt", "en").forEach { language ->
            GuideStep.entries.forEach { step ->
                shown = language to step
                composeRule.waitForIdle()
                checkLines(language, step)
                composeRule.onRoot().saveCapture("guide_${language}_$step")
            }
        }
    }

    private fun fullState(step: GuideStep) = GuideUiState(
        isFirstRun = true,
        step = step,
        levelPolicies = policies,
        wipePolicies = policies.mapValues { it.value.backgroundWipePolicy }.toPersistentMap(),
    )

    private fun checkLines(language: String, step: GuideStep) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
        }
        val resources = context.createConfigurationContext(configuration).resources
        val singleLine = singleLineLabels.map(resources::getString) +
            resources.getString(R.string.guide_step, 1, 2) +
            resources.getString(R.string.guide_step, 2, 2) +
            resources.getQuantityString(R.plurals.protection_value_wipe_minutes, 1, 1) +
            resources.getQuantityString(R.plurals.protection_value_wipe_minutes, 5, 5) +
            resources.getQuantityString(R.plurals.protection_value_wipe_minutes, 30, 30)

        val nodes = composeRule
            .onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true,
            )
            .fetchSemanticsNodes()
        assertThat(nodes).isNotEmpty()
        nodes.forEach { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.runOnUiThread {
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            }
            val layout = layouts.single()
            val text = layout.layoutInput.text.text
            val where = "$language $step \"$text\""
            if (text in singleLine) {
                assertWithMessage(where).that(layout.lineCount).isEqualTo(1)
            }
            for (line in 0 until layout.lineCount - 1) {
                val end = layout.getLineEnd(line)
                val isBetweenWords = end == text.length || text[end - 1].isWhitespace() ||
                    text[end - 1] == '-' || text[end].isWhitespace()
                assertWithMessage(where).that(isBetweenWords).isTrue()
            }
        }
    }

    @Test
    fun theHardenedLevelIsMarkedAsRecommended() {
        show(GuideUiState(isFirstRun = true, step = GuideStep.LEVEL))

        // The radio row merges its texts, so one node holds both.
        composeRule
            .onNode(
                hasText(text(R.string.settings_protection_level_hardened)) and
                    hasText(text(R.string.guide_recommended)),
            )
            .assertExists()
    }

    @Test
    fun ultraAlsoOffersToWipeAtOnce() {
        show(exitState(ProtectionLevel.MAXIMUM, BackgroundWipePolicy.Immediate))

        composeRule.onAllNodes(isChoice).assertCountEquals(BackgroundWipeDelay.entries.size)
        composeRule.onNodeWithText(text(R.string.settings_level_at_once), substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun neverShowsBothNotes() {
        show(exitState(ProtectionLevel.HARDENED, BackgroundWipePolicy.Disabled))

        composeRule.onAllNodes(isChoice)
            .assertCountEquals(BackgroundWipeDelay.optionsFor(ProtectionLevel.HARDENED).size)
        composeRule.onNodeWithText(text(R.string.guide_off_visible_title), substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.guide_off_save_title), substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
