package com.tony.incognitall.presentation.screen.browser.components

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import kotlinx.coroutines.delay

/** Lets focus move for a moment, for example while the keyboard opens, without closing the editor. */
private const val BLUR_GRACE_MS = 150L

/** Editing session of the address row, from the tap on the address to the submitted text. */
@Stable
internal class AddressEditor(
    initialText: String,
    isInitiallyVisible: Boolean,
    private val focusManager: FocusManager,
    private val hideKeyboard: () -> Unit,
    private val onIntent: (BrowserIntent) -> Unit,
) {
    val focusRequester = FocusRequester()

    var isVisible by mutableStateOf(isInitiallyVisible)
        private set

    var value by mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length)))
        private set

    /** Counts the times the visible field lost focus; 0 while it has it. */
    internal var blurCount by mutableIntStateOf(0)
        private set

    fun open() {
        isVisible = true
        onIntent(BrowserIntent.AddressBarFocusChanged(true))
    }

    fun close() {
        leave()
        focusManager.clearFocus(force = true)
        hideKeyboard()
    }

    /** Ends editing after the focus moved on: it, and the keyboard, now belong to the page. */
    internal fun leave() {
        isVisible = false
        blurCount = 0
        onIntent(BrowserIntent.AddressBarFocusChanged(false))
    }

    fun submit() {
        onIntent(BrowserIntent.NavigationRequested(value.text))
        close()
    }

    fun edit(updated: TextFieldValue) {
        val isTextChanged = updated.text != value.text
        value = updated
        if (isTextChanged) onIntent(BrowserIntent.AddressBarTextChanged(updated.text))
    }

    fun clear() = edit(TextFieldValue(""))

    fun onFieldFocusChanged(isFocused: Boolean) {
        if (isFocused) blurCount = 0 else if (isVisible) blurCount++
    }

    internal fun follow(isFocused: Boolean) {
        isVisible = isFocused
        if (!isFocused) blurCount = 0
    }

    internal fun start(text: String) {
        value = TextFieldValue(text, TextRange(0, text.length))
        focusRequester.requestFocus()
    }
}

/**
 * Creates the editor and keeps it in step with the screen state.
 *
 * @param text Current address, or the text being edited.
 * @param isFocused `true` while the screen state says that the address is being edited.
 */
@Composable
internal fun rememberAddressEditor(
    text: String,
    isFocused: Boolean,
    onIntent: (BrowserIntent) -> Unit,
): AddressEditor {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentOnIntent by rememberUpdatedState(onIntent)
    val currentText by rememberUpdatedState(text)
    val editor = remember(focusManager, keyboardController) {
        AddressEditor(
            initialText = text,
            isInitiallyVisible = isFocused,
            focusManager = focusManager,
            hideKeyboard = { keyboardController?.hide() },
            onIntent = { currentOnIntent(it) },
        )
    }

    LaunchedEffect(isFocused) { editor.follow(isFocused) }

    LaunchedEffect(editor.isVisible) {
        if (editor.isVisible) {
            // The field exists only from the next frame on.
            withFrameNanos { }
            editor.start(currentText)
            keyboardController?.show()
        }
    }

    LaunchedEffect(editor.blurCount) {
        if (editor.blurCount == 0) return@LaunchedEffect
        delay(BLUR_GRACE_MS)
        editor.leave()
    }

    BackHandler(enabled = editor.isVisible, onBack = editor::close)
    return editor
}
