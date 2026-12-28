package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.viewmodel.browser.BrowserProtectionState
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent

/**
 * Address row of the bottom bar: shield, current site or address editor, and one action.
 *
 * @param text Current address, or the text being edited.
 * @param isFocused `true` while the address is being edited.
 * @param isLoading `true` while the page loads; the action then stops it.
 * @param hasPage `false` on an empty tab, where there is nothing to reload.
 * @param protectionState Protection posture shown by the shield; `null` until it is known.
 * @param protectionLevel Active protection level, announced with the shield.
 * @param onIntent Single dispatcher for the browser actions.
 */
@Composable
internal fun BrowserAddressBar(
    text: String,
    isFocused: Boolean,
    isLoading: Boolean,
    hasPage: Boolean,
    protectionState: BrowserProtectionState?,
    protectionLevel: ProtectionLevel,
    onIntent: (BrowserIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor = rememberAddressEditor(text, isFocused, onIntent)
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 16.sp,
    )

    // No clipping: it would cut the enlarged touch areas of the buttons inside.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShieldButton(
            protectionState = protectionState ?: BrowserProtectionState.OFF,
            protectionLevel = protectionLevel,
            onClick = { onIntent(BrowserIntent.OpenProtectionPanel) },
        )
        if (editor.isVisible) {
            AddressEditorField(
                editor = editor,
                textStyle = textStyle,
                modifier = Modifier.weight(1f),
            )
            if (editor.value.text.isNotEmpty()) {
                AddressAction(
                    iconRes = R.drawable.ic_x,
                    contentDescription = stringResource(
                        R.string.browser_address_bar_clear_content_description,
                    ),
                    onClick = editor::clear,
                )
            }
        } else {
            CurrentAddress(
                text = text,
                textStyle = textStyle,
                onClick = editor::open,
                modifier = Modifier.weight(1f),
            )
            when {
                isLoading -> AddressAction(
                    iconRes = R.drawable.ic_x,
                    contentDescription = stringResource(R.string.browser_stop_content_description),
                    onClick = { onIntent(BrowserIntent.StopLoading) },
                )

                hasPage -> AddressAction(
                    iconRes = R.drawable.ic_reload,
                    contentDescription = stringResource(R.string.browser_reload_content_description),
                    onClick = { onIntent(BrowserIntent.Reload) },
                )

                else -> AddressAction(
                    iconRes = R.drawable.ic_search,
                    contentDescription = stringResource(R.string.browser_address_bar_placeholder),
                    onClick = editor::open,
                )
            }
        }
    }
}

@Composable
private fun ShieldButton(
    protectionState: BrowserProtectionState,
    protectionLevel: ProtectionLevel,
    onClick: () -> Unit,
) {
    val iconRes: Int
    val tint: Color
    val titleRes: Int
    when (protectionState) {
        BrowserProtectionState.ACTIVE -> {
            iconRes = R.drawable.ic_shield
            tint = MaterialTheme.colorScheme.primary
            titleRes = R.string.browser_protection_title_active
        }

        BrowserProtectionState.WARNING -> {
            iconRes = R.drawable.ic_shield_warn
            tint = MaterialTheme.colorScheme.tertiary
            titleRes = R.string.browser_protection_title_warning
        }

        BrowserProtectionState.OFF -> {
            iconRes = R.drawable.ic_shield_off
            tint = MaterialTheme.colorScheme.onSurfaceVariant
            titleRes = R.string.browser_protection_title_off
        }
    }
    val state = stringResource(
        R.string.browser_shield_state_description,
        stringResource(titleRes),
        stringResource(protectionLevel.labelRes()),
    )
    Box(
        modifier = Modifier
            .width(max(52.dp, LocalMinimumInteractiveComponentSize.current))
            .fillMaxHeight()
            .chromeButton(onClick = onClick)
            .semantics { stateDescription = state },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(R.string.browser_shield_content_description),
            modifier = Modifier.size(24.dp),
            tint = tint,
        )
    }
}

/** The button at the end of the row. It may grow towards the text; its icon stays in place. */
@Composable
private fun AddressAction(iconRes: Int, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(max(48.dp, LocalMinimumInteractiveComponentSize.current))
            .fillMaxHeight()
            .chromeButton(onClick = onClick),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier
                .padding(end = 13.dp)
                .size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CurrentAddress(
    text: String,
    textStyle: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val address = remember(text) { displayAddress(text) }
    val secureDescription = stringResource(R.string.browser_address_bar_secure_content_description)
    val isSecure = text.startsWith("https://", ignoreCase = true)
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .semantics { if (isSecure) stateDescription = secureDescription },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (address.isInsecure) {
            Icon(
                painter = painterResource(R.drawable.ic_alert),
                contentDescription = stringResource(
                    R.string.browser_address_bar_insecure_content_description,
                ),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
        }
        Text(
            text = address.text.ifBlank { stringResource(R.string.browser_address_bar_placeholder) },
            style = textStyle,
            color = if (address.text.isBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = if (address.isSite) TextOverflow.StartEllipsis else TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddressEditorField(
    editor: AddressEditor,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = editor.value,
        onValueChange = editor::edit,
        modifier = modifier
            .focusRequester(editor.focusRequester)
            .onFocusChanged { editor.onFieldFocusChanged(it.isFocused) },
        textStyle = textStyle,
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Go,
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onGo = { editor.submit() }),
        decorationBox = { field ->
            Box(modifier = Modifier.height(52.dp), contentAlignment = Alignment.CenterStart) {
                if (editor.value.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.browser_address_bar_placeholder),
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                field()
            }
        },
    )
}
