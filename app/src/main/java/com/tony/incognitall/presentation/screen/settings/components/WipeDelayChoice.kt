package com.tony.incognitall.presentation.screen.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.presentation.screen.settings.wipeText

/**
 * Chooses when the session is wiped after leaving the app.
 *
 * @param level Level the choice is for; it decides the options and the recommended one.
 * @param selected What happens with the option in use.
 * @param onSelect Receives the chosen option.
 * @param modifier Modifier of the group.
 */
@Composable
fun WipeDelayChoice(
    level: ProtectionLevel,
    selected: BackgroundWipePolicy?,
    onSelect: (BackgroundWipeDelay) -> Unit,
    modifier: Modifier = Modifier,
) {
    val recommended = BackgroundWipeDelay.recommendedFor(level)
    Column(
        modifier = modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BackgroundWipeDelay.optionsFor(level).forEach { delay ->
            ChoiceCard(
                title = wipeText(delay.policy),
                badge = stringResource(R.string.guide_recommended).takeIf { delay == recommended },
                selected = delay.policy == selected,
                onClick = { onSelect(delay) },
            )
        }
    }
}
