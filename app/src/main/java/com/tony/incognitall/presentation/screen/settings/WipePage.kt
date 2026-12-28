package com.tony.incognitall.presentation.screen.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsParagraph
import com.tony.incognitall.presentation.screen.settings.components.SettingsWarning
import com.tony.incognitall.presentation.screen.settings.components.WipeDelayChoice
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState

/**
 * Chooses when the session is wiped after leaving the app.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 */
@Composable
fun WipePage(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit) {
    SettingsPageScaffold(
        title = stringResource(R.string.settings_level_wipe),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        SettingsParagraph(
            text = stringResource(R.string.wipe_choice_text),
            modifier = Modifier.padding(bottom = 20.dp),
        )
        WipeDelayChoice(
            level = state.protectionLevel,
            selected = state.backgroundWipePolicy,
            onSelect = { onEvent(SettingsUiEvent.BackgroundWipeDelaySelected(it)) },
        )
        if (state.backgroundWipePolicy == BackgroundWipePolicy.Disabled) {
            SettingsWarning(
                text = stringResource(R.string.settings_wipe_never_warning),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        SettingsParagraph(
            text = stringResource(R.string.settings_wipe_level_note),
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
