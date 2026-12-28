package com.tony.incognitall.presentation.ui.theme

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Asks the keyboard not to learn from what is typed in the text fields of [content], including
 * those in its dialogs and sheets. It wraps the whole app, so no field has to ask by itself.
 *
 * It is a request: a keyboard that ignores it cannot be stopped from here.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PrivateTextInput(content: @Composable () -> Unit) =
    InterceptPlatformTextInput(interceptor = NoLearningInterceptor, content = content)

@OptIn(ExperimentalComposeUiApi::class)
private val NoLearningInterceptor = PlatformTextInputInterceptor { request, nextHandler ->
    nextHandler.startInputMethod(
        object : PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: EditorInfo): InputConnection =
                request.createInputConnection(outAttributes).also {
                    outAttributes.imeOptions =
                        outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
        },
    )
}
