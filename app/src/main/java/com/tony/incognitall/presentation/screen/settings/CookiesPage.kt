package com.tony.incognitall.presentation.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.screen.settings.components.ChoiceCard
import com.tony.incognitall.presentation.screen.settings.components.LockedByLevelNote
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsParagraph
import com.tony.incognitall.presentation.screen.settings.components.SettingsWarning
import com.tony.incognitall.presentation.screen.settings.components.cookieModeRes
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState

/**
 * Chooses which third-party cookies pages may set.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 */
@Composable
fun CookiesPage(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit) {
    SettingsPageScaffold(
        title = stringResource(R.string.settings_section_cookie_blocking),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        SettingsParagraph(
            text = stringResource(R.string.settings_cookie_intro),
            modifier = Modifier.padding(bottom = 20.dp),
        )
        if (state.isCookieBlockingLocked) {
            LockedByLevelNote(
                level = state.protectionLevel,
                onChangeLevel = { onEvent(SettingsUiEvent.PageRequested(SettingsPage.LEVEL)) },
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CookieBlockingMode.entries.forEach { mode ->
                ChoiceCard(
                    title = stringResource(mode.cookieModeRes()),
                    description = stringResource(
                        when (mode) {
                            CookieBlockingMode.STRICT -> R.string.settings_cookie_strict_detail
                            CookieBlockingMode.STANDARD -> R.string.settings_cookie_standard_detail
                            CookieBlockingMode.DISABLED -> R.string.settings_cookie_allow_detail
                        },
                    ),
                    selected = state.cookieBlockingMode == mode,
                    enabled = !state.isCookieBlockingLocked,
                    onClick = { onEvent(SettingsUiEvent.CookieBlockingModeSelected(mode)) },
                )
            }
        }
        if (state.cookieBlockingMode == CookieBlockingMode.DISABLED) {
            SettingsWarning(
                text = stringResource(R.string.settings_cookie_warning_disabled),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
