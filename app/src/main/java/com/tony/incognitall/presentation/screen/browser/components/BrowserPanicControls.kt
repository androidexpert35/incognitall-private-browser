package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog
import com.tony.incognitall.presentation.ui.theme.OnWipe
import com.tony.incognitall.presentation.ui.theme.Wipe

/**
 * Ends the private session: a tap asks first, a long press wipes at once.
 *
 * @param onWipe Called when the session must be wiped.
 */
@Composable
internal fun WipeButton(onWipe: () -> Unit) {
    var isConfirmationVisible by remember { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Wipe)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.browser_wipe_now_label),
                onLongClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onWipe()
                },
                onClick = { isConfirmationVisible = true },
            )
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_flame),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = OnWipe,
        )
        Text(
            text = stringResource(R.string.browser_wipe_label),
            color = OnWipe,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            softWrap = false,
        )
    }

    if (isConfirmationVisible) {
        WipeConfirmationDialog(
            onConfirm = {
                isConfirmationVisible = false
                onWipe()
            },
            onDismiss = { isConfirmationVisible = false },
        )
    }
}

@Composable
private fun WipeConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.browser_panic_close_dialog_title)) },
        text = { Text(text = stringResource(R.string.browser_panic_close_dialog_message)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Wipe, contentColor = OnWipe),
            ) {
                Text(text = stringResource(R.string.browser_panic_close_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.browser_panic_close_dialog_cancel))
            }
        },
    )
}
