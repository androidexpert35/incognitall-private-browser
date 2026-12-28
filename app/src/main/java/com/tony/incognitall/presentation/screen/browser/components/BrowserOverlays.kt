package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tony.coreui.presentation.state.UIError
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog

/**
 * Full-screen overlay shown during the first-launch blocklist download.
 *
 * Displayed in [BrowserContent] whenever [BrowserUiState.isInitializing] is `true`.
 *
 * @param message Status message to display below the progress indicator.
 * @param canRetry `true` after a failed required download. Replaces the progress indicator with
 *   a retry button, because nothing is in progress until the next attempt.
 */
@Composable
internal fun BlocklistInitOverlay(
    message: String,
    progress: Int?,
    listName: String,
    canSkip: Boolean,
    onSkip: () -> Unit,
    canRetry: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (!canRetry) {
                CircularProgressIndicator()
            }
            if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (listName.isNotBlank()) {
                Text(
                    text = listName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (canSkip) {
                TextButton(onClick = onSkip) {
                    Text(text = stringResource(R.string.browser_initializing_protection_skip))
                }
            }
            if (canRetry) {
                TextButton(onClick = onRetry) {
                    Text(text = stringResource(R.string.browser_initializing_protection_retry))
                }
            }
        }
    }
}

/** CoreUI's own error dialog opens a window that is not scaled. */
@Composable
internal fun BrowserErrorDialog(error: UIError, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(error.title) },
        text = { Text(error.message) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.browser_prompt_ok))
            }
        },
        dismissButton = error.retryAction?.let { retry ->
            {
                TextButton(
                    onClick = {
                        retry()
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.browser_initializing_protection_retry))
                }
            }
        },
    )
}
