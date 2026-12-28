package com.tony.incognitall.presentation.screen.guide.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.FingerprintingProtectionMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.presentation.screen.settings.components.ChoiceBadge
import com.tony.incognitall.presentation.screen.settings.components.cardSummaryRes
import com.tony.incognitall.presentation.screen.settings.components.detailStyle
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.screen.settings.components.paragraphStyle
import com.tony.incognitall.presentation.screen.settings.wipeText
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiEvent
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState

/** First choice: the protection level. */
@Composable
internal fun LevelPage(state: GuideUiState, onEvent: (GuideUiEvent) -> Unit) {
    GuidePage(
        footer = {
            GuidePrimaryButton(
                text = stringResource(R.string.guide_continue),
                onClick = { onEvent(GuideUiEvent.NextRequested) },
            )
        },
    ) {
        GuideTopBar(number = 1) { onEvent(GuideUiEvent.BackRequested) }
        GuideTitle(stringResource(R.string.guide_level_title))
        GuideBody(stringResource(R.string.guide_level_text), Modifier.padding(top = 8.dp))
        Column(
            modifier = Modifier
                .padding(top = 18.dp)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ProtectionLevel.entries.forEach { level ->
                LevelChoice(
                    level = level,
                    selected = level == state.selectedLevel,
                    policy = state.levelPolicies[level],
                    wipePolicy = state.wipePolicies[level],
                    onSelect = { onEvent(GuideUiEvent.LevelSelected(level)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LevelChoice(
    level: ProtectionLevel,
    selected: Boolean,
    policy: ProtectionPolicy?,
    wipePolicy: BackgroundWipePolicy?,
    onSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) colors.surfaceContainerHighest else colors.surfaceContainerLow,
            )
            .border(2.dp, if (selected) colors.primary else colors.outlineVariant, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .border(2.dp, if (selected) colors.primary else colors.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(colors.primary, CircleShape),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(level.labelRes()),
                        style = paragraphStyle.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (level == ProtectionLevel.recommended) {
                        ChoiceBadge(stringResource(R.string.guide_recommended))
                    }
                }
                Text(
                    text = stringResource(level.cardSummaryRes()),
                    style = detailStyle,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (selected && policy != null) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                LevelValue(
                    R.string.guide_row_sites,
                    stringResource(
                        when (level) {
                            ProtectionLevel.PRIVATE -> R.string.guide_sites_all
                            ProtectionLevel.HARDENED -> R.string.guide_sites_some
                            ProtectionLevel.MAXIMUM -> R.string.guide_sites_many
                        },
                    ),
                )
                LevelValue(
                    R.string.settings_level_tabs,
                    stringResource(
                        if (policy.maxTabs == 1) R.string.guide_tabs_one
                        else R.string.guide_tabs_many,
                    ),
                )
                LevelValue(
                    R.string.guide_row_location,
                    stringResource(
                        if (policy.devicePermissionsAllowed) R.string.guide_location_ask
                        else R.string.guide_location_denied,
                    ),
                )
                LevelValue(
                    R.string.guide_row_recognition,
                    stringResource(
                        when (policy.fingerprintingProtectionMode) {
                            FingerprintingProtectionMode.BASELINE -> R.string.guide_defense_baseline
                            FingerprintingProtectionMode.FULL -> R.string.guide_defense_full
                        },
                    ),
                )
                if (wipePolicy != null) {
                    LevelValue(R.string.settings_level_wipe, wipeText(wipePolicy))
                }
            }
        }
    }
}

@Composable
private fun LevelValue(name: Int, value: String) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 37.dp)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(name),
                style = detailStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = detailStyle.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.End,
            )
        }
    }
}
