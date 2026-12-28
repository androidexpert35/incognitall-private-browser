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
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.presentation.screen.settings.components.ChoiceCard
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsParagraph
import com.tony.incognitall.presentation.screen.settings.components.searchEngineRes
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState

/**
 * Chooses the engine used for typed words.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 */
@Composable
fun SearchPage(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit) {
    SettingsPageScaffold(
        title = stringResource(R.string.settings_search_engine_headline),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        SettingsParagraph(
            text = stringResource(R.string.settings_search_engine_intro),
            modifier = Modifier.padding(bottom = 20.dp),
        )
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchEngine.all.forEach { engine ->
                ChoiceCard(
                    title = stringResource(engine.searchEngineRes()),
                    description = if (engine == SearchEngine.DuckDuckGo) {
                        stringResource(R.string.settings_search_engine_recommended)
                    } else {
                        null
                    },
                    selected = state.selectedSearchEngine == engine,
                    onClick = { onEvent(SettingsUiEvent.SearchEngineSelected(engine)) },
                )
            }
        }
    }
}
