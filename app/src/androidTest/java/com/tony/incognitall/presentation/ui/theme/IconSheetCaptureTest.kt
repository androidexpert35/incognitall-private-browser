package com.tony.incognitall.presentation.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.R
import com.tony.incognitall.testing.saveCapture
import com.tony.incognitall.testing.setAppContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** One sheet with every icon of the mockup, to compare with `mockup/ICONS.md`. */
@RunWith(AndroidJUnit4::class)
class IconSheetCaptureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val icons = listOf(
        "shield" to R.drawable.ic_shield,
        "back" to R.drawable.ic_back,
        "fwd" to R.drawable.ic_fwd,
        "reload" to R.drawable.ic_reload,
        "menu" to R.drawable.ic_menu,
        "plus" to R.drawable.ic_plus,
        "x" to R.drawable.ic_x,
        "flame" to R.drawable.ic_flame,
        "cookie" to R.drawable.ic_cookie,
        "block" to R.drawable.ic_block,
        "alert" to R.drawable.ic_alert,
        "finger" to R.drawable.ic_finger,
        "clock" to R.drawable.ic_clock,
        "lock" to R.drawable.ic_lock,
        "info" to R.drawable.ic_info,
        "check" to R.drawable.ic_check,
        "shield_warn" to R.drawable.ic_shield_warn,
        "shield_off" to R.drawable.ic_shield_off,
        "copy" to R.drawable.ic_copy,
        "open" to R.drawable.ic_open,
        "star" to R.drawable.ic_star,
        "share" to R.drawable.ic_share,
        "down" to R.drawable.ic_down,
        "undo" to R.drawable.ic_undo,
        "desk" to R.drawable.ic_desk,
        "gear" to R.drawable.ic_gear,
        "text" to R.drawable.ic_text,
        "search" to R.drawable.ic_search,
    )

    @Test
    fun captureAllIcons() {
        composeRule.setAppContent {
            Surface(Modifier.testTag(SHEET)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Text("Schibsted Grotesk 400", style = MaterialTheme.typography.bodyLarge)
                    Text("Schibsted Grotesk 600", style = MaterialTheme.typography.titleLarge)
                    icons.chunked(COLUMNS).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { (name, drawable) ->
                                Column(
                                    modifier = Modifier.width(89.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(painterResource(drawable), name, Modifier.size(24.dp))
                                    Text(name, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        val file = composeRule.onNodeWithTag(SHEET).saveCapture("icon-sheet")

        assertThat(file.length()).isGreaterThan(0L)
    }

    private companion object {
        const val SHEET = "icon-sheet"
        const val COLUMNS = 4
    }
}
