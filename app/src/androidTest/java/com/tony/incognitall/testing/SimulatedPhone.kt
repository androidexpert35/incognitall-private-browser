package com.tony.incognitall.testing

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.ProportionalDensity

/** Node holding the whole simulated screen. */
const val PHONE_TAG = "phone"

/** Density of the simulated phone: 360 to 411 dp fit on a 1080 px wide emulator screen. */
const val PHONE_DENSITY = 2.6f

/** Draws [content] as the app would on a phone of [widthDp] x [heightDp] with [fontScale]. */
@Composable
fun SimulatedPhone(widthDp: Int, heightDp: Int, fontScale: Float, content: @Composable () -> Unit) {
    val configuration = Configuration(LocalConfiguration.current).apply {
        smallestScreenWidthDp = widthDp
    }
    CompositionLocalProvider(
        LocalConfiguration provides configuration,
        LocalDensity provides Density(PHONE_DENSITY, fontScale),
    ) {
        Box(Modifier.requiredSize(widthDp.dp, heightDp.dp).testTag(PHONE_TAG)) {
            ProportionalDensity { IncognitAllPrivateBrowserTheme(content) }
        }
    }
}
