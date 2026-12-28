package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.FindInPageResult
import com.tony.incognitall.presentation.ui.theme.CappedFontScale
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.FindInPageUiState

/**
 * Bar that looks for text in the page. It takes the place of [BrowserBottomChrome] while it is open.
 *
 * @param state Text and match shown.
 * @param navigationInset Height of the system navigation area, which the bar extends behind.
 * @param onIntent Single dispatcher for the browser actions.
 * @param sideInsets Display cutout or navigation bar beside the controls in landscape.
 */
@Composable
internal fun FindInPageBar(
    state: FindInPageUiState,
    navigationInset: Dp,
    onIntent: (BrowserIntent) -> Unit,
    modifier: Modifier = Modifier,
    sideInsets: WindowInsets = WindowInsets(0),
) {
    val hasMatches = state.result?.isEmpty == false
    CappedFontScale {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                // Taps between the controls must not reach the page behind the bar.
                .pointerInput(Unit) {}
                .windowInsetsPadding(sideInsets)
                .padding(
                    start = ChromePadding,
                    top = ChromePadding,
                    end = ChromePadding,
                    bottom = max(ChromeBottomPadding, navigationInset + NavigationSpacing),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QueryField(state = state, onIntent = onIntent, modifier = Modifier.weight(1f))
            ActionButton(
                iconRes = R.drawable.ic_back,
                iconRotation = 90f,
                contentDescription = stringResource(R.string.find_in_page_previous),
                enabled = hasMatches,
                onClick = { onIntent(BrowserIntent.FindInPageMoved(backwards = true)) },
            )
            ActionButton(
                iconRes = R.drawable.ic_back,
                iconRotation = -90f,
                contentDescription = stringResource(R.string.find_in_page_next),
                enabled = hasMatches,
                onClick = { onIntent(BrowserIntent.FindInPageMoved(backwards = false)) },
            )
            ActionButton(
                iconRes = R.drawable.ic_x,
                contentDescription = stringResource(R.string.find_in_page_close),
                onClick = { onIntent(BrowserIntent.CloseFindInPage) },
            )
        }
    }
}

@Composable
private fun QueryField(
    state: FindInPageUiState,
    onIntent: (BrowserIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.find_in_page_label)
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.onSurface,
    )
    // Not saved with the instance state: the text must not leave the app's memory.
    var value by remember {
        mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length)))
    }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    BasicTextField(
        value = value,
        onValueChange = {
            value = it
            onIntent(BrowserIntent.FindInPageQueryChanged(it.text))
        },
        modifier = modifier
            .focusRequester(focusRequester)
            .semantics { contentDescription = label },
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search,
        ),
        // The matches are on the page, so the keyboard makes room for it.
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = label,
                            style = textStyle,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
                state.result?.let { MatchCount(it) }
            }
        },
    )
}

@Composable
private fun MatchCount(result: FindInPageResult) {
    val count = result.matchCount
    val description = when {
        result.isEmpty -> stringResource(R.string.find_in_page_no_matches)
        count == null -> stringResource(R.string.find_in_page_match_uncounted, result.currentMatch)
        else -> stringResource(R.string.find_in_page_match, result.currentMatch, count)
    }
    Text(
        text = if (count == null) "${result.currentMatch}" else "${result.currentMatch}/$count",
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        softWrap = false,
        modifier = Modifier.semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
    )
}

@Preview(widthDp = 390)
@Composable
private fun FindInPageBarPreview() {
    IncognitAllPrivateBrowserTheme {
        FindInPageBar(
            state = FindInPageUiState("camera", FindInPageResult(2, 7)),
            navigationInset = 0.dp,
            onIntent = {},
        )
    }
}
