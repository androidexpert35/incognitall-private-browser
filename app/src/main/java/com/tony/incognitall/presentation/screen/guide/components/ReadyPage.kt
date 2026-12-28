package com.tony.incognitall.presentation.screen.guide.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.screen.settings.components.SettingsWarning
import com.tony.incognitall.presentation.screen.settings.components.detailStyle
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.screen.settings.components.paragraphStyle
import com.tony.incognitall.presentation.screen.settings.wipeText
import com.tony.incognitall.presentation.ui.theme.OnWipe
import com.tony.incognitall.presentation.ui.theme.Wipe
import com.tony.incognitall.presentation.viewmodel.guide.GuideStep
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiEvent
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState

/** Last page: the choices, and where the Wipe button is. */
@Composable
internal fun ReadyPage(state: GuideUiState, onEvent: (GuideUiEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    GuidePage(
        footer = {
            GuidePrimaryButton(
                text = stringResource(
                    if (state.isFirstRun == false) R.string.guide_save else R.string.guide_start,
                ),
                onClick = { onEvent(GuideUiEvent.NextRequested) },
                isBusy = state.isApplying,
            )
        },
    ) {
        GuideShieldBadge(Modifier.padding(top = 24.dp))
        GuideTitle(stringResource(R.string.guide_ready_title), Modifier.padding(top = 24.dp))
        Column(modifier = Modifier.padding(top = 16.dp)) {
            ChoiceSummary(
                icon = R.drawable.ic_shield,
                name = stringResource(R.string.settings_section_protection_level),
                value = stringResource(state.selectedLevel.labelRes()),
                onClick = { onEvent(GuideUiEvent.StepRequested(GuideStep.LEVEL)) },
            )
            ChoiceSummary(
                icon = R.drawable.ic_clock,
                name = stringResource(R.string.settings_level_wipe),
                value = state.selectedWipePolicy?.let { wipeText(it) }.orEmpty(),
                onClick = { onEvent(GuideUiEvent.StepRequested(GuideStep.EXIT)) },
            )
        }
        Column(
            modifier = Modifier
                .padding(top = 28.dp)
                .fillMaxWidth()
                .background(colors.surfaceContainerLow, RoundedCornerShape(20.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WipePill()
            Text(
                text = stringResource(R.string.guide_wipe_button_text),
                style = paragraphStyle,
                color = colors.onSurfaceVariant,
            )
        }
        if (state.endsSession) {
            SettingsWarning(
                text = stringResource(R.string.settings_protection_level_change_body),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun ChoiceSummary(icon: Int, name: String, value: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = name, style = detailStyle, color = colors.onSurfaceVariant)
            Text(
                text = value,
                style = paragraphStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            text = stringResource(R.string.guide_edit),
            style = paragraphStyle.copy(fontWeight = FontWeight.SemiBold),
            color = colors.primary,
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.outlineVariant),
    )
}

/** A picture of the Wipe button of the bottom bar; it does nothing. */
@Composable
private fun WipePill() {
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .background(Wipe, CircleShape)
            .padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_flame),
            contentDescription = null,
            tint = OnWipe,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.browser_wipe_label),
            style = paragraphStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            color = OnWipe,
        )
    }
}
