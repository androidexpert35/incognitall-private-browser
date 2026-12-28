package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.testing.PHONE_TAG
import com.tony.incognitall.testing.SimulatedPhone
import com.tony.incognitall.testing.saveCapture
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The menu of a link or an image, with many tabs and with a single one, and its notice. */
@RunWith(AndroidJUnit4::class)
class ContextMenuTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val link = "https://luci.example/guide/luce-di-sicurezza-rossa"
    private val image = "https://luci.example/a.png"
    private var target by mutableStateOf<ContextMenuTarget>(ContextMenuTarget.Link(link))
    private var isUltra by mutableStateOf(false)
    private var width by mutableIntStateOf(360)
    private var fontScale by mutableStateOf(1f)
    private var visit by mutableIntStateOf(0)
    private val events = mutableListOf<String>()

    private fun text(id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun tap(id: Int) = composeRule.onNodeWithText(text(id)).performScrollTo().performClick()

    private fun show() = composeRule.setContent {
        SimulatedPhone(width, width * 844 / 390, fontScale) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                    key(visit) {
                        ContextMenu(
                            target = target,
                            isSingleTab = isUltra,
                            areClipboardActionsEnabled = !isUltra,
                            actions = ContextMenuActions(
                                onOpenLinkInNewTab = { events += "new $it" },
                                onOpenLinkHere = { events += "here $it" },
                                onCopyLink = { events += "copy $it" },
                                onChangeLevel = { events += "level" },
                            ),
                            onDismiss = { events += "dismiss" },
                        )
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(PHONE_TAG).saveCapture(name)
    }

    @Test
    fun aLinkedImageOffersEveryActionOnItsOwnAddress() {
        target = ContextMenuTarget.LinkAndImage(link, image)
        show()
        capture("context-link-image")
        tap(R.string.browser_context_menu_open_in_new_tab)
        tap(R.string.browser_context_menu_copy_link)
        tap(R.string.browser_context_menu_copy_image_address)
        assertThat(events).containsExactly("new $link", "copy $link", "copy $image").inOrder()
    }

    @Test
    fun withASingleTabTheLockedEntryExplainsItself() {
        isUltra = true
        target = ContextMenuTarget.LinkAndImage(link, image)
        show()
        capture("context-ultra")
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(2)
        tap(R.string.browser_context_menu_open_here)
        assertThat(events).containsExactly("here $link")

        tap(R.string.browser_context_menu_open_in_new_tab)
        assertThat(events).hasSize(1)
        capture("context-ultra-notice")
        tap(R.string.browser_context_menu_open_here)
        tap(R.string.single_tab_notice_change_level)
        tap(R.string.settings_protection_level_change_cancel)
        assertThat(events).containsExactly("here $link", "here $link", "level", "dismiss").inOrder()
    }

    @Test
    fun everyActionIsReachableOnANarrowPhoneWithLargeText() {
        width = 320
        fontScale = 2f
        isUltra = true
        target = ContextMenuTarget.Link("https://long.example/" + "path/".repeat(400))
        show()
        capture("context-ultra-320-200")
        tap(R.string.browser_context_menu_open_in_new_tab)
        tap(R.string.settings_protection_level_change_cancel)
        assertThat(events).containsExactly("dismiss")
    }
}
