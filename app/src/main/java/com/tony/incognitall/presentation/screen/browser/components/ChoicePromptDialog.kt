package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import com.tony.incognitall.domain.model.PromptChoice
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

/**
 * Selection menu for a page's `<select>` element.
 *
 * A single-choice menu answers as soon as a row is tapped; a multiple-choice menu waits for OK.
 *
 * @param prompt Menu content.
 * @param onResponse Receives the selection or a dismissal.
 */
@Composable
internal fun ChoicePromptDialog(
    prompt: BrowserPrompt.Choice,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    // Restarts from the page's own selection when the page replaces its options.
    var selectedIds by remember(prompt.choices) {
        mutableStateOf(prompt.choices.filter { it.isSelected }.map { it.id }.toSet())
    }
    AppAlertDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        title = {
            Text(prompt.title.ifBlank { stringResource(R.string.browser_prompt_choice_title) })
        },
        text = {
            WithoutSavedState {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    state = rememberLazyListState(
                        initialFirstVisibleItemIndex =
                            prompt.choices.indexOfFirst { it.isSelected }.coerceAtLeast(0),
                    ),
                ) {
                    itemsIndexed(prompt.choices, key = { index, _ -> index }) { _, choice ->
                        if (choice.isGroupLabel) {
                            Text(
                                text = choice.label,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            ChoiceRow(
                                choice = choice,
                                isSelected = choice.id in selectedIds,
                                isMultiple = prompt.isMultiple,
                                onClick = {
                                    if (prompt.isMultiple) {
                                        selectedIds = if (choice.id in selectedIds) {
                                            selectedIds - choice.id
                                        } else {
                                            selectedIds + choice.id
                                        }
                                    } else {
                                        onResponse(BrowserPromptResponse.Selection(listOf(choice.id)))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (prompt.isMultiple) {
                PromptButton(R.string.browser_prompt_ok) {
                    onResponse(BrowserPromptResponse.Selection(selectedIds.toList()))
                }
            }
        },
        dismissButton = {
            PromptButton(R.string.browser_prompt_cancel) {
                onResponse(BrowserPromptResponse.Dismissed)
            }
        },
    )
}

@Composable
private fun ChoiceRow(
    choice: PromptChoice,
    isSelected: Boolean,
    isMultiple: Boolean,
    onClick: () -> Unit,
) {
    val interaction = if (isMultiple) {
        Modifier.toggleable(
            value = isSelected,
            enabled = choice.isEnabled,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
    } else {
        Modifier.selectable(
            selected = isSelected,
            enabled = choice.isEnabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumTouchHeight()
            .then(interaction),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isMultiple) {
            Checkbox(checked = isSelected, onCheckedChange = null, enabled = choice.isEnabled)
        } else {
            RadioButton(selected = isSelected, onClick = null, enabled = choice.isEnabled)
        }
        Text(
            text = choice.label,
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(
                alpha = if (choice.isEnabled) 1f else 0.38f,
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun ChoicePromptDialogPreview() {
    IncognitAllPrivateBrowserTheme {
        ChoicePromptDialog(
            prompt = BrowserPrompt.Choice(
                id = 0,
                title = "",
                choices = listOf(
                    PromptChoice("g", "Europe", false, isEnabled = true, isGroupLabel = true),
                    PromptChoice("1", "Italy", true, isEnabled = true, isGroupLabel = false),
                    PromptChoice("2", "France", false, isEnabled = false, isGroupLabel = false),
                ),
                isMultiple = false,
            ),
            onResponse = {},
        )
    }
}
