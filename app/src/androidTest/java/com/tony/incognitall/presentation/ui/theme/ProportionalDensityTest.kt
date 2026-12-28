package com.tony.incognitall.presentation.ui.theme

import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Density of the simulated screens; low enough for a 600 dp one to fit on any test device. */
private const val SCREEN_DENSITY = 1.5f

@RunWith(AndroidJUnit4::class)
class ProportionalDensityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aMockupWideBoxFillsTheScreenAtEveryPhoneWidth() {
        val width = mutableIntStateOf(320)
        var boxPx = 0
        composeRule.setContent {
            SimulatedScreen(widthDp = width.intValue) {
                ProportionalDensity { MockupWideBox { boxPx = it } }
            }
        }

        for (next in listOf(320, 360, 390, 411)) {
            composeRule.runOnUiThread { width.intValue = next }
            composeRule.waitForIdle()
            assertWithMessage("width $next dp").that(boxPx.toFloat())
                .isWithin(1f).of(next * SCREEN_DENSITY)
        }
    }

    @Test
    fun aLargeScreenIsNotScaled() {
        var boxPx = 0
        composeRule.setContent {
            SimulatedScreen(widthDp = 600) {
                ProportionalDensity { MockupWideBox { boxPx = it } }
            }
        }
        composeRule.waitForIdle()

        assertThat(boxPx.toFloat()).isWithin(1f).of(390 * SCREEN_DENSITY)
    }

    @Test
    fun landscapeKeepsThePortraitScale() {
        var boxPx = 0
        composeRule.setContent {
            SimulatedScreen(widthDp = 360, heightDp = 800, landscape = true) {
                ProportionalDensity { MockupWideBox { boxPx = it } }
            }
        }
        composeRule.waitForIdle()

        assertThat(boxPx.toFloat()).isWithin(1f).of(360 * SCREEN_DENSITY)
    }

    @Test
    fun aMockupWideBoxFillsThisDevice() {
        var boxPx = 0
        var screenPx = 0
        composeRule.setContent {
            val configuration = LocalConfiguration.current
            assumeTrue(
                configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                    configuration.smallestScreenWidthDp in 320..599,
            )
            Box(Modifier.fillMaxWidth().onSizeChanged { screenPx = it.width })
            ProportionalDensity { MockupWideBox { boxPx = it } }
        }
        composeRule.waitForIdle()

        // The smallest width is a whole number of dp, so up to one dp can be lost to rounding.
        assertThat(boxPx.toFloat()).isWithin(3f).of(screenPx.toFloat())
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun windowsUseTheSameScaleAsTheScreen() {
        lateinit var screen: Density
        val windows = mutableMapOf<String, Density>()

        @Composable
        fun Record(window: String) {
            windows[window] = LocalDensity.current
        }
        composeRule.setContent {
            ProportionalDensity {
                screen = LocalDensity.current
                ProportionalDensity { Record("nested") }
                AppAlertDialog(
                    onDismissRequest = {},
                    confirmButton = { Record("dialog button") },
                    dismissButton = { Record("dialog dismiss button") },
                    title = { Record("dialog title") },
                    text = { Record("dialog text") },
                )
                AppModalBottomSheet(onDismissRequest = {}) { Record("sheet") }
                AppDropdownMenu(expanded = true, onDismissRequest = {}) {
                    DropdownMenuItem(text = { Record("menu") }, onClick = {})
                }
            }
        }
        composeRule.waitForIdle()

        assertThat(windows.keys).hasSize(7)
        windows.forEach { (window, density) ->
            assertWithMessage(window).that(density.density).isEqualTo(screen.density)
            assertWithMessage(window).that(density.fontScale).isEqualTo(screen.fontScale)
        }
    }

    @Test
    fun theDatePickerDialogNeverGrows() {
        lateinit var device: Density
        lateinit var picker: Density
        composeRule.setContent {
            // Only a screen wider than the mockup would make the picker grow.
            assumeTrue(LocalConfiguration.current.smallestScreenWidthDp > 390)
            device = LocalDensity.current
            ProportionalDensity {
                AppDatePickerDialog(
                    onDismissRequest = {},
                    confirmButton = {},
                    dismissButton = {},
                ) { picker = LocalDensity.current }
            }
        }
        composeRule.waitForIdle()

        assertThat(picker.density).isAtMost(device.density)
    }

    @Test
    fun theFontSizeOfTheUserIsKept() {
        var textPx = 0f
        composeRule.setContent {
            SimulatedScreen(widthDp = 360, fontScale = 1.3f) {
                ProportionalDensity {
                    with(LocalDensity.current) { textPx = 10.sp.toPx() }
                }
            }
        }
        composeRule.waitForIdle()

        assertThat(textPx).isWithin(0.1f).of(10 * 1.3f * SCREEN_DENSITY * 360 / 390)
    }

    @Test
    fun largeFontsKeepTheNonLinearCurveOfAndroid() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val large = Density(
            context.createConfigurationContext(
                Configuration(context.resources.configuration).apply { fontScale = 2f },
            ),
        )
        var scaledSize = 0f
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides large) {
                ProportionalDensity {
                    with(LocalDensity.current) { scaledSize = 30.sp.toDp().value }
                }
            }
        }
        composeRule.waitForIdle()

        val systemSize = with(large) { 30.sp.toDp().value }
        assertThat(systemSize).isLessThan(30 * 2f)
        assertThat(scaledSize).isEqualTo(systemSize)
    }

    @Test
    fun stackedRowsStayAtLeast48RealDpOnANarrowScreen() {
        composeRule.setContent {
            SimulatedScreen(widthDp = 320) {
                ProportionalDensity {
                    Column {
                        for (row in listOf("first", "second")) {
                            DropdownMenuItem(
                                text = { Text(row) },
                                onClick = {},
                                modifier = Modifier.minimumTouchHeight().testTag(row),
                            )
                        }
                    }
                }
            }
        }

        for (row in listOf("first", "second")) {
            val height = composeRule.onNodeWithTag(row).fetchSemanticsNode().size.height
            assertThat(height.toFloat()).isAtLeast(48 * SCREEN_DENSITY - 1)
        }
    }

    @Test
    fun touchAreasStayAtLeast48RealDpOnANarrowScreen() {
        composeRule.setContent {
            SimulatedScreen(widthDp = 320) {
                ProportionalDensity {
                    Box(Modifier.testTag("reserved")) {
                        IconButton(onClick = {}) { Text("x") }
                    }
                    Box(Modifier.size(20.dp).testTag("small").clickable {})
                }
            }
        }

        val minimumPx = 48 * SCREEN_DENSITY - 1
        // Layout space reserved by a Material button, then the hit area of a bare clickable.
        val reserved = composeRule.onNodeWithTag("reserved").fetchSemanticsNode().size
        assertThat(reserved.width.toFloat()).isAtLeast(minimumPx)
        assertThat(reserved.height.toFloat()).isAtLeast(minimumPx)
        val small = composeRule.onNodeWithTag("small").fetchSemanticsNode().touchBoundsInRoot
        assertThat(small.width).isAtLeast(minimumPx)
        assertThat(small.height).isAtLeast(minimumPx)
    }

    @Composable
    private fun MockupWideBox(onWidth: (Int) -> Unit) {
        Box(Modifier.requiredWidth(390.dp).onSizeChanged { onWidth(it.width) })
    }

    @Composable
    private fun SimulatedScreen(
        widthDp: Int,
        heightDp: Int = 800,
        landscape: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val configuration = Configuration(LocalConfiguration.current).apply {
            smallestScreenWidthDp = widthDp
            screenWidthDp = if (landscape) heightDp else widthDp
            screenHeightDp = if (landscape) widthDp else heightDp
            orientation = if (landscape) {
                Configuration.ORIENTATION_LANDSCAPE
            } else {
                Configuration.ORIENTATION_PORTRAIT
            }
        }
        CompositionLocalProvider(
            LocalConfiguration provides configuration,
            LocalDensity provides Density(SCREEN_DENSITY, fontScale),
            content = content,
        )
    }
}
