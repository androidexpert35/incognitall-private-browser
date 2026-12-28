package com.tony.incognitall.presentation.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsParagraph
import com.tony.incognitall.presentation.screen.settings.components.rowTextStyle
import com.tony.incognitall.presentation.ui.theme.PreviewInk
import com.tony.incognitall.presentation.ui.theme.PreviewPaper
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState

/**
 * Sets the size of page text, shown on a made-up page.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 */
@Composable
fun TextSizePage(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit) {
    val size = state.textSizePercent
    val select = { percent: Int -> onEvent(SettingsUiEvent.TextSizeSelected(percent)) }
    SettingsPageScaffold(
        title = stringResource(R.string.settings_text_title),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        PagePreview(size)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StepButton(
                text = stringResource(R.string.settings_text_smaller_symbol),
                description = stringResource(R.string.settings_text_smaller),
                textSize = 17.sp,
                enabled = size > TextSize.MIN,
                onClick = { select(size - TextSize.STEP) },
            )
            Text(
                text = stringResource(R.string.settings_percent, size),
                style = rowTextStyle.copy(
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            StepButton(
                text = stringResource(R.string.settings_text_larger_symbol),
                description = stringResource(R.string.settings_text_larger),
                textSize = 22.sp,
                enabled = size < TextSize.MAX,
                onClick = { select(size + TextSize.STEP) },
            )
        }
        SettingsParagraph(
            text = stringResource(R.string.settings_text_explanation),
            modifier = Modifier.padding(top = 24.dp),
        )
        Box(
            modifier = Modifier
                .padding(top = 12.dp)
                .offset(x = (-12).dp)
                .minimumTouchHeight()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { select(TextSize.DEFAULT) }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.settings_text_reset, TextSize.DEFAULT),
                style = rowTextStyle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** A short article at the chosen size; what does not fit is cut, as on a real page. */
@Composable
private fun PagePreview(percent: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(PreviewPaper)
            .padding(22.dp),
    ) {
        Column(modifier = Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
            val title = 22.sp * (percent / 100f)
            val body = 17.sp * (percent / 100f)
            Text(
                text = stringResource(R.string.settings_text_sample_title),
                style = previewStyle(title, title * 1.2f, FontWeight.Bold),
            )
            Text(
                text = stringResource(R.string.settings_text_sample_body),
                style = previewStyle(body, body * 1.5f, FontWeight.Normal),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

private fun previewStyle(size: TextUnit, lineHeight: TextUnit, weight: FontWeight) = TextStyle(
    color = PreviewInk,
    fontFamily = FontFamily.Serif,
    fontSize = size,
    lineHeight = lineHeight,
    fontWeight = weight,
)

@Composable
private fun StepButton(
    text: String,
    description: String,
    textSize: TextUnit,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumTouchHeight()
            .size(width = 72.dp, height = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = rowTextStyle.copy(fontSize = textSize, fontWeight = FontWeight.SemiBold),
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.outline,
        )
    }
}
