package com.tony.incognitall.presentation.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsParagraph
import com.tony.incognitall.presentation.screen.settings.components.SettingsSwitchRow
import com.tony.incognitall.presentation.screen.settings.components.cookieModeRes
import com.tony.incognitall.presentation.screen.settings.components.detailStyle
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.screen.settings.components.paragraphStyle
import com.tony.incognitall.presentation.screen.settings.components.rowTextStyle
import com.tony.incognitall.presentation.screen.settings.components.summaryRes
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState

/**
 * Compares the protection levels. Choosing one only shows it; the button applies it.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 * @param openTabs How many tabs are open, to say how many a stricter level closes.
 */
@Composable
fun LevelPage(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit, openTabs: Int = 1) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    // A level that was only looked at is forgotten when the page is left.
    DisposableEffect(Unit) {
        onDispose { currentOnEvent(SettingsUiEvent.ProtectionLevelChangeDismissed) }
    }

    val shown = state.shownProtectionLevel
    state.pendingJavaScriptEnabled?.let { JavaScriptDialog(onEvent) }

    SettingsPageScaffold(
        title = stringResource(R.string.settings_section_protection_level),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
        bottomBar = { ApplyBar(state, onEvent, openTabs) },
    ) {
        LevelSelector(
            shown = shown,
            enabled = !state.isApplyingProtectionLevel,
            onSelected = { onEvent(SettingsUiEvent.ProtectionLevelSelected(it)) },
        )
        SettingsParagraph(
            text = stringResource(shown.summaryRes()),
            modifier = Modifier
                .padding(top = 16.dp, bottom = 8.dp)
                .heightIn(min = 44.dp),
        )

        val policy = state.levelPreviews[shown]
        val daily = state.levelPreviews[ProtectionLevel.PRIVATE]
        if (policy?.maxTabs == 1) SingleTabCard()
        if (policy != null && daily != null) {
            val dailyValues = levelValues(daily)
            levelValues(policy).forEachIndexed { index, (name, value) ->
                ValueRow(name, value, isStricter = value != dailyValues[index].second)
            }
        }

        val javaScript = state.isUltraJavaScriptEnabled
        if (shown == ProtectionLevel.MAXIMUM && javaScript != null) {
            SettingsSwitchRow(
                label = stringResource(R.string.settings_javascript_toggle),
                checked = javaScript,
                enabled = !state.isApplyingProtectionLevel,
                onToggle = { onEvent(SettingsUiEvent.JavaScriptToggled) },
            )
            Text(
                text = stringResource(R.string.settings_protection_level_maximum_disclaimer),
                style = detailStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LevelSelector(
    shown: ProtectionLevel,
    enabled: Boolean,
    onSelected: (ProtectionLevel) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceContainerLow)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ProtectionLevel.entries.forEach { level ->
            val selected = level == shown
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumTouchHeight()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) colors.primary else colors.surfaceContainerLow)
                    .selectable(
                        selected = selected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelected(level) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(level.labelRes()),
                    style = rowTextStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) colors.onPrimary else colors.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Says that the level keeps one tab, which changes how links open. */
@Composable
private fun SingleTabCard() {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceContainerHighest)
            .padding(16.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_lock),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.settings_level_single_tab_title),
                style = rowTextStyle.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_level_single_tab_text),
                style = detailStyle.copy(lineHeight = 20.sp),
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** What [policy] enforces, as the names and values of the table. */
@Composable
private fun levelValues(policy: ProtectionPolicy): List<Pair<String, String>> {
    val yourChoice = stringResource(R.string.settings_level_your_choice)
    return listOf(
        stringResource(R.string.settings_level_tabs) to stringResource(
            if (policy.maxTabs > 1) R.string.settings_level_many else R.string.settings_level_one,
        ),
        stringResource(R.string.settings_level_wipe) to wipeText(policy.backgroundWipePolicy),
        stringResource(R.string.settings_level_javascript) to onOff(policy.javaScriptEnabled),
        stringResource(R.string.settings_level_webgl) to onOff(policy.webGlEnabled),
        stringResource(R.string.settings_level_webrtc) to onOff(policy.webRtcEnabled),
        stringResource(R.string.settings_level_fingerprint) to stringResource(
            when (policy.fingerprintingProtectionMode) {
                FingerprintingProtectionMode.BASELINE -> R.string.settings_level_baseline
                FingerprintingProtectionMode.FULL -> R.string.settings_level_full
            },
        ),
        stringResource(R.string.settings_section_cookie_blocking) to
            if (policy.isCookieBlockingUserAdjustable) yourChoice
            else stringResource(policy.cookieBlockingMode.cookieModeRes()),
        stringResource(R.string.settings_adblock_toggle_headline) to
            if (policy.isAdblockUserAdjustable) yourChoice else onOff(policy.adblockEnabled),
    )
}

@Composable
private fun onOff(isOn: Boolean): String =
    stringResource(if (isOn) R.string.settings_value_on else R.string.settings_value_off)

/** When [policy] wipes, as a short value. */
@Composable
internal fun wipeText(policy: BackgroundWipePolicy): String = when (policy) {
    BackgroundWipePolicy.Immediate -> stringResource(R.string.settings_level_at_once)
    BackgroundWipePolicy.Disabled -> stringResource(R.string.protection_value_wipe_never)
    is BackgroundWipePolicy.After -> {
        val minutes = (policy.timeoutMillis / 60_000L).toInt()
        pluralStringResource(R.plurals.protection_value_wipe_minutes, minutes, minutes)
    }
}

@Composable
private fun ValueRow(name: String, value: String, isStricter: Boolean) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = name, style = paragraphStyle, modifier = Modifier.weight(1f))
            Text(
                text = value,
                style = paragraphStyle.copy(fontWeight = FontWeight.SemiBold),
                color = if (isStricter) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Says what applying would do, and applies. Shows progress while a change runs. */
@Composable
private fun ApplyBar(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    openTabs: Int,
) {
    val shown = state.shownProtectionLevel
    val isChanged = shown != state.protectionLevel
    val isApplying = state.isApplyingProtectionLevel
    val closedTabs = openTabs - (state.levelPreviews[shown]?.maxTabs ?: openTabs)
    Text(
        text = when {
            !isChanged -> stringResource(R.string.settings_level_in_use)
            closedTabs > 0 -> pluralStringResource(
                R.plurals.settings_level_change_closes_tabs,
                closedTabs,
                closedTabs,
            )
            else -> stringResource(R.string.settings_protection_level_change_body)
        },
        style = detailStyle.copy(lineHeight = 20.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (isChanged || isApplying) {
        val applying = stringResource(R.string.settings_level_applying)
        Button(
            onClick = { onEvent(SettingsUiEvent.ProtectionLevelChangeConfirmed) },
            enabled = !isApplying,
            modifier = Modifier
                .fillMaxWidth()
                .minimumTouchHeight()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        ) {
            if (isApplying) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .semantics { contentDescription = applying },
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.settings_level_switch_to,
                        stringResource(shown.labelRes()),
                    ),
                    style = rowTextStyle.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun JavaScriptDialog(onEvent: (SettingsUiEvent) -> Unit) {
    AppAlertDialog(
        onDismissRequest = { onEvent(SettingsUiEvent.JavaScriptChangeDismissed) },
        title = { Text(stringResource(R.string.settings_javascript_dialog_title)) },
        text = { Text(stringResource(R.string.settings_protection_level_change_body)) },
        confirmButton = {
            TextButton(onClick = { onEvent(SettingsUiEvent.JavaScriptChangeConfirmed) }) {
                Text(stringResource(R.string.settings_javascript_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(SettingsUiEvent.JavaScriptChangeDismissed) }) {
                Text(stringResource(R.string.settings_protection_level_change_cancel))
            }
        },
    )
}
