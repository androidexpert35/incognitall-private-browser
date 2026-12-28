package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.domain.model.Favourite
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

/** The favourites sheet: its capture, sizes, touch areas and actions. */
@RunWith(AndroidJUnit4::class)
class FavouritesSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val meteo = Favourite("https://www.meteo.example/today", "Meteo")
    private val untitled = Favourite("https://rail.example/times", "")
    private var width by mutableStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var favourites by mutableStateOf<ImmutableList<Favourite>>(persistentListOf(meteo, untitled))
    private var isPageSaved by mutableStateOf<Boolean?>(false)
    private val events = mutableListOf<String>()

    private fun show() = composeRule.setContent {
        SimulatedPhone(width, width * 844 / 390, fontScale) {
            Box(Modifier.fillMaxSize()) {
                Favourites(
                    favourites = favourites,
                    isPageSaved = isPageSaved,
                    onTogglePage = { events += "toggle" },
                    onOpen = { events += "open $it" },
                    onRemove = { events += "remove $it" },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .testTag(SHEET),
                )
            }
        }
    }

    @Test
    fun controlsFitOnEveryPhone() {
        show()
        composeRule.onNodeWithTag(SHEET).saveCapture("favourites_360")
        for ((phoneWidth, scale) in listOf(320 to 1f, 360 to 1f, 411 to 1f, 320 to 1.3f)) {
            width = phoneWidth
            fontScale = scale
            composeRule.waitForIdle()
            val phone = composeRule.onNodeWithTag(PHONE_TAG).fetchSemanticsNode().boundsInRoot
            val controls = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            assertThat(controls).hasSize(5)
            for (control in controls) {
                val what = "${control.config} at $phoneWidth dp, font $scale"
                assertWithMessage(what).that(control.touchBoundsInRoot.height)
                    .isAtLeast(48 * PHONE_DENSITY - 1f)
                assertWithMessage(what).that(control.boundsInRoot.right).isAtMost(phone.right)
            }
        }
    }

    @Test
    fun entriesReachTheirActions() {
        show()
        composeRule.onNodeWithText("Add this page").performClick()
        composeRule.onNodeWithText("Meteo").performClick()
        composeRule.onNodeWithContentDescription("Remove Meteo from favourites").performClick()
        // The second tap of a double tap does nothing.
        composeRule.onNodeWithContentDescription("Remove rail.example from favourites").performClick()
        assertThat(events).hasSize(3)
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithContentDescription("Remove rail.example from favourites").performClick()
        assertThat(events).containsExactly(
            "toggle", "open ${meteo.url}", "remove ${meteo.url}", "remove ${untitled.url}",
        ).inOrder()
        isPageSaved = true
        composeRule.onNodeWithText("Saved. Tap to remove").assertIsDisplayed()
    }

    @Test
    fun withoutPageAndFavouritesItExplainsItself() {
        favourites = persistentListOf()
        isPageSaved = null
        show()
        composeRule.onNodeWithText("Add this page").assertDoesNotExist()
        composeRule.onNodeWithText("Pages you save", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Wipe keeps", substring = true).assertIsDisplayed()
    }

    @Test
    fun aLongListScrollsToItsEnd() {
        favourites = (1..200).map { Favourite("https://example.org/$it", "Page $it") }.toImmutableList()
        show()
        composeRule.onNodeWithTag(SHEET).performScrollToNode(hasText("Wipe keeps", substring = true))
        composeRule.onNodeWithText("Page 200").assertIsDisplayed()
    }

    private companion object {
        const val SHEET = "favourites"
    }
}
