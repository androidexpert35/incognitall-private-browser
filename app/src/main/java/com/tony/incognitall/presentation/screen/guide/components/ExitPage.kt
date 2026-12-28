package com.tony.incognitall.presentation.screen.guide.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.presentation.screen.settings.components.WipeDelayChoice
import com.tony.incognitall.presentation.screen.settings.components.detailStyle
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiEvent
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState

/** Second choice: what happens after leaving the app. */
@Composable
internal fun ExitPage(state: GuideUiState, onEvent: (GuideUiEvent) -> Unit) {
    GuidePage(
        footer = {
            GuidePrimaryButton(
                text = stringResource(R.string.guide_continue),
                onClick = { onEvent(GuideUiEvent.NextRequested) },
            )
        },
    ) {
        GuideTopBar(number = 2) { onEvent(GuideUiEvent.BackRequested) }
        GuideTitle(stringResource(R.string.guide_exit_title))
        val policy = state.selectedWipePolicy
        GuideBody(
            text = stringResource(R.string.wipe_choice_text),
            modifier = Modifier.padding(top = 8.dp),
        )
        if (policy != null) {
            WipeDelayChoice(
                level = state.selectedLevel,
                selected = policy,
                onSelect = { onEvent(GuideUiEvent.WipeDelaySelected(it)) },
                modifier = Modifier.padding(top = 22.dp),
            )
        }
        when (policy) {
            null -> Unit
            BackgroundWipePolicy.Immediate -> {
                Timeline {
                    Node(R.drawable.ic_fwd, stringResource(R.string.guide_node_leave))
                    Connector()
                    WipedNode(R.string.guide_node_wiped)
                }
                GuideBody(stringResource(R.string.guide_note_at_once), Modifier.padding(top = 24.dp))
            }
            is BackgroundWipePolicy.After -> {
                val minutes = (policy.timeoutMillis / 60_000L).toInt()
                Timeline {
                    Node(R.drawable.ic_fwd, stringResource(R.string.guide_node_leave))
                    Connector()
                    Node(
                        R.drawable.ic_clock,
                        pluralStringResource(R.plurals.guide_wait, minutes, minutes),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Connector()
                    WipedNode(R.string.guide_node_wiped)
                }
                GuideBody(stringResource(R.string.guide_note_return), Modifier.padding(top = 24.dp))
            }
            BackgroundWipePolicy.Disabled -> {
                Column(
                    modifier = Modifier.padding(top = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    GuidePoint(
                        icon = R.drawable.ic_alert,
                        tint = MaterialTheme.colorScheme.tertiary,
                        title = stringResource(R.string.guide_off_visible_title),
                        text = stringResource(R.string.guide_off_visible_text),
                    )
                    GuidePoint(
                        icon = R.drawable.ic_info,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = stringResource(R.string.guide_off_save_title),
                        text = stringResource(R.string.guide_off_save_text),
                    )
                }
            }
        }
    }
}

@Composable
private fun Timeline(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp),
        content = content,
    )
}

@Composable
private fun RowScope.Connector() {
    Box(
        modifier = Modifier
            .weight(1f)
            .padding(top = 23.dp)
            .height(2.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun WipedNode(label: Int) {
    Node(
        icon = R.drawable.ic_check,
        label = stringResource(label),
        tint = MaterialTheme.colorScheme.onPrimary,
        fill = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Node(
    icon: Int,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    fill: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    Column(
        modifier = Modifier
            .width(92.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(text = label, style = detailStyle, textAlign = TextAlign.Center)
    }
}
