package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme

/**
 * Shows the question the current page is asking and returns the user's answer.
 *
 * Typed input lives only in `remember`: saveable state would hand page content and passwords to
 * the system through the saved instance state.
 *
 * @param prompt The question to show.
 * @param onResponse Receives the answer; closing the dialog reports a dismissal.
 */
@Composable
fun BrowserPromptDialog(
    prompt: BrowserPrompt,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    // Keyed by id so that text typed into one prompt never carries over to the next.
    key(prompt.id) {
        when (prompt) {
            is BrowserPrompt.Alert -> MessageDialog(
                title = prompt.title,
                message = prompt.message,
                hasCancel = false,
                onResponse = onResponse,
            )
            is BrowserPrompt.Confirm -> MessageDialog(
                title = prompt.title,
                message = prompt.message,
                hasCancel = true,
                onResponse = onResponse,
            )
            is BrowserPrompt.Text -> TextInputDialog(prompt, onResponse)
            is BrowserPrompt.Credentials -> CredentialsDialog(prompt, onResponse)
            is BrowserPrompt.Choice -> ChoicePromptDialog(prompt, onResponse)
            is BrowserPrompt.DateTime -> DateTimePromptDialog(prompt, onResponse)
            is BrowserPrompt.LeavePage -> LeavePageDialog(onResponse)
        }
    }
}

@Composable
private fun MessageDialog(
    title: String,
    message: String,
    hasCancel: Boolean,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        title = { PromptTitle(title) },
        text = { ScrollingMessage(message) },
        confirmButton = {
            PromptButton(R.string.browser_prompt_ok) { onResponse(BrowserPromptResponse.Accepted) }
        },
        dismissButton = if (hasCancel) {
            {
                PromptButton(R.string.browser_prompt_cancel) {
                    onResponse(BrowserPromptResponse.Declined)
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun TextInputDialog(
    prompt: BrowserPrompt.Text,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    var value by remember { mutableStateOf(prompt.defaultValue) }
    AppAlertDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        title = { PromptTitle(prompt.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ScrollingMessage(prompt.message)
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                )
            }
        },
        confirmButton = {
            PromptButton(R.string.browser_prompt_ok) {
                onResponse(BrowserPromptResponse.Value(value))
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
private fun CredentialsDialog(
    prompt: BrowserPrompt.Credentials,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    var username by remember { mutableStateOf(prompt.username) }
    var password by remember { mutableStateOf("") }
    AppAlertDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        title = { Text(stringResource(R.string.browser_prompt_auth_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    if (prompt.host.isEmpty()) {
                        stringResource(R.string.browser_prompt_auth_unknown_host)
                    } else {
                        stringResource(R.string.browser_prompt_auth_host, prompt.host)
                    }
                )
                if (prompt.isRetry) Text(stringResource(R.string.browser_prompt_auth_retry))
                if (!prompt.isPasswordOnly) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.browser_prompt_auth_username)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Next,
                        ),
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.browser_prompt_auth_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
        },
        confirmButton = {
            PromptButton(R.string.browser_prompt_auth_sign_in) {
                onResponse(BrowserPromptResponse.Credentials(username, password))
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
private fun LeavePageDialog(onResponse: (BrowserPromptResponse) -> Unit) {
    AppAlertDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        title = { Text(stringResource(R.string.browser_prompt_leave_title)) },
        text = { Text(stringResource(R.string.browser_prompt_leave_message)) },
        confirmButton = {
            PromptButton(R.string.browser_prompt_leave_confirm) {
                onResponse(BrowserPromptResponse.Accepted)
            }
        },
        dismissButton = {
            PromptButton(R.string.browser_prompt_leave_stay) {
                onResponse(BrowserPromptResponse.Declined)
            }
        },
    )
}

@Composable
private fun PromptTitle(title: String) {
    Text(title.ifBlank { stringResource(R.string.browser_prompt_default_title) })
}

/** Keeps the buttons reachable when a page supplies a very long message. */
@Composable
private fun ScrollingMessage(message: String) {
    if (message.isEmpty()) return
    Text(
        text = message,
        modifier = Modifier
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState()),
    )
}

/**
 * Runs [content] without saveable state. Material pickers and lazy lists otherwise copy their
 * position, which reveals the chosen value, into the activity's saved instance state.
 *
 * @param content Picker or list that must stay in memory only.
 */
@Composable
internal fun WithoutSavedState(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSaveableStateRegistry provides null, content = content)
}

/**
 * Text button shared by every page-prompt dialog.
 *
 * @param labelRes String resource used as the label.
 * @param enabled Whether the button reacts to taps.
 * @param onClick Called when the button is tapped.
 */
@Composable
internal fun PromptButton(
    labelRes: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = enabled) { Text(stringResource(labelRes)) }
}

@PreviewLightDark
@Composable
private fun CredentialsDialogPreview() {
    IncognitAllPrivateBrowserTheme {
        BrowserPromptDialog(
            prompt = BrowserPrompt.Credentials(
                id = 0,
                host = "example.com",
                username = "",
                isPasswordOnly = false,
                isRetry = true,
            ),
            onResponse = {},
        )
    }
}
