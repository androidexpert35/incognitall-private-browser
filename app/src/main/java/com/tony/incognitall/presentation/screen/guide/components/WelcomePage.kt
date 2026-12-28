package com.tony.incognitall.presentation.screen.guide.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiEvent
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState

/** First page: what the app does and does not do. */
@Composable
internal fun WelcomePage(state: GuideUiState, onEvent: (GuideUiEvent) -> Unit) {
    GuidePage(
        footer = {
            GuidePrimaryButton(
                text = stringResource(R.string.guide_choose),
                onClick = { onEvent(GuideUiEvent.NextRequested) },
            )
            if (state.isFirstRun == true) {
                TextButton(
                    onClick = { onEvent(GuideUiEvent.RecommendedRequested) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.guide_recommended_settings),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    ) {
        if (state.isFirstRun == false) {
            GuideBackButton { onEvent(GuideUiEvent.BackRequested) }
        }
        CardsArt()
        GuideTitle(stringResource(R.string.guide_welcome_title))
        GuideBody(stringResource(R.string.guide_welcome_text), Modifier.padding(top = 10.dp))
        Column(
            modifier = Modifier.padding(top = 26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            GuidePoint(
                icon = R.drawable.ic_shield,
                tint = MaterialTheme.colorScheme.primary,
                title = stringResource(R.string.guide_welcome_account_title),
                text = stringResource(R.string.guide_welcome_account_text),
            )
            GuidePoint(
                icon = R.drawable.ic_info,
                tint = MaterialTheme.colorScheme.tertiary,
                title = stringResource(R.string.guide_welcome_vpn_title),
                text = stringResource(R.string.guide_welcome_vpn_text),
            )
        }
    }
}

/** Stacked tabs with a shield, decoration only. */
@Composable
private fun CardsArt() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 28.dp)
            .wrapContentWidth()
            .size(width = 342.dp, height = 216.dp),
    ) {
        ArtCard(74.dp, 12.dp, 194.dp, 120.dp, colors.surfaceContainerLow)
        ArtCard(48.dp, 36.dp, 246.dp, 130.dp, colors.surfaceContainer)
        ArtCard(20.dp, 62.dp, 302.dp, 140.dp, colors.surfaceContainerHighest)
        Column(
            modifier = Modifier.offset(x = 40.dp, y = 82.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtLine(128.dp, colors.outline)
            ArtLine(180.dp, colors.outline.copy(alpha = 0.6f))
            ArtLine(96.dp, colors.outline.copy(alpha = 0.6f))
        }
        GuideShieldBadge(Modifier.offset(x = 236.dp, y = 122.dp))
    }
}

@Composable
private fun ArtCard(x: Dp, y: Dp, width: Dp, height: Dp, color: Color) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .offset(x = x, y = y)
            .size(width = width, height = height)
            .background(color, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    )
}

@Composable
private fun ArtLine(width: Dp, color: Color) {
    Box(
        modifier = Modifier
            .size(width = width, height = 10.dp)
            .background(color, RoundedCornerShape(5.dp)),
    )
}
