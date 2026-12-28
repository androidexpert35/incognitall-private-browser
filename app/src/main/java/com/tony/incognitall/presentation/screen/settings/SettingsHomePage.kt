package com.tony.incognitall.presentation.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.BuildConfig
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.screen.settings.components.SettingsNavigationRow
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsParagraph
import com.tony.incognitall.presentation.screen.settings.components.SettingsSectionTitle
import com.tony.incognitall.presentation.screen.settings.components.SettingsSwitchRow
import com.tony.incognitall.presentation.screen.settings.components.cardSummaryRes
import com.tony.incognitall.presentation.screen.settings.components.cookieModeRes
import com.tony.incognitall.presentation.screen.settings.components.detailStyle
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.screen.settings.components.searchEngineRes
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState

/**
 * Entry page of the settings: every topic with its current value.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 */
@Composable
fun SettingsHomePage(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
) {
    val open = { page: SettingsPage -> onEvent(SettingsUiEvent.PageRequested(page)) }
    SettingsPageScaffold(
        title = stringResource(R.string.settings_title),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        LevelCard(level = state.protectionLevel, onClick = { open(SettingsPage.LEVEL) })

        SettingsSectionTitle(stringResource(R.string.settings_section_privacy))
        BackgroundWipeRow(state = state, onEvent = onEvent)
        SettingsNavigationRow(
            icon = R.drawable.ic_cookie,
            label = stringResource(R.string.settings_section_cookie_blocking),
            value = stringResource(state.cookieBlockingMode.cookieModeRes()),
            isLocked = state.isCookieBlockingLocked,
            onClick = { open(SettingsPage.COOKIES) },
        )
        SettingsNavigationRow(
            icon = R.drawable.ic_block,
            label = stringResource(R.string.settings_adblock_toggle_headline),
            value = stringResource(
                if (state.isAdblockEnabled) R.string.settings_value_on
                else R.string.settings_value_off,
            ),
            isLocked = state.isAdblockLocked,
            onClick = { open(SettingsPage.ADBLOCK) },
        )
        SettingsSwitchRow(
            icon = R.drawable.ic_alert,
            label = stringResource(R.string.settings_safe_browsing_headline),
            supporting = stringResource(
                if (state.isSafeBrowsingEnabled) R.string.settings_safe_browsing_enabled
                else R.string.settings_safe_browsing_disabled,
            ),
            checked = state.isSafeBrowsingEnabled,
            onToggle = { onEvent(SettingsUiEvent.SafeBrowsingToggled) },
        )
        if (state.isCookieBlockingLocked || state.isAdblockLocked) {
            SettingsParagraph(
                text = stringResource(
                    R.string.settings_locked_home,
                    stringResource(state.protectionLevel.labelRes()),
                ),
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        SettingsSectionTitle(stringResource(R.string.settings_section_browsing))
        SettingsNavigationRow(
            icon = R.drawable.ic_search,
            label = stringResource(R.string.settings_search_engine_headline),
            value = stringResource(state.selectedSearchEngine.searchEngineRes()),
            onClick = { open(SettingsPage.SEARCH) },
        )
        SettingsNavigationRow(
            icon = R.drawable.ic_text,
            label = stringResource(R.string.settings_text_title),
            value = stringResource(R.string.settings_percent, state.textSizePercent),
            onClick = { open(SettingsPage.TEXT) },
        )

        SettingsSectionTitle(stringResource(R.string.app_name))
        SettingsNavigationRow(
            icon = R.drawable.ic_shield,
            label = stringResource(R.string.guide_review),
            onClick = { open(SettingsPage.GUIDE) },
        )
        SettingsNavigationRow(
            icon = R.drawable.ic_info,
            label = stringResource(R.string.settings_about_title),
            value = BuildConfig.VERSION_NAME,
            onClick = { open(SettingsPage.ABOUT) },
        )
    }
}

@Composable
private fun BackgroundWipeRow(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit) {
    SettingsNavigationRow(
        icon = R.drawable.ic_clock,
        label = stringResource(R.string.settings_level_wipe),
        value = state.backgroundWipePolicy?.let { wipeText(it) },
        onClick = { onEvent(SettingsUiEvent.PageRequested(SettingsPage.WIPE)) },
    )
}

@Composable
private fun LevelCard(level: ProtectionLevel, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_shield),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_section_protection_level),
                style = detailStyle,
                color = muted,
            )
            Text(
                text = stringResource(level.labelRes()),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Text(
                text = stringResource(level.cardSummaryRes()),
                style = detailStyle.copy(lineHeight = 20.sp),
                color = muted,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_fwd),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Preview
@Composable
private fun SettingsHomePagePreview() {
    IncognitAllPrivateBrowserTheme {
        SettingsHomePage(
            state = SettingsUiState(),
            onEvent = {},
        )
    }
}
