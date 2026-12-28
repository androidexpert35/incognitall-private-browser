package com.tony.incognitall.presentation.screen.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner

/** How much of the browser the other screens hide. */
enum class BrowserCover {
    /** The browser is in front and at rest. */
    NONE,

    /** Another screen is arriving or leaving, and part of the browser shows. */
    PARTIAL,

    /** Another screen hides the whole browser. */
    FULL,
}

/**
 * Keeps the browser composed below the other screens, so that its page is there as soon as they
 * uncover it.
 *
 * While covered, even in part, the browser is only a picture: it gets no touches, no focus and no
 * accessibility focus, and its back handlers are off. Back then belongs to the covering screen or,
 * when that one is already leaving, to nobody.
 *
 * Compose it before the covering screens, so that their back handlers come first.
 *
 * @param cover How much of the browser the other screens hide.
 * @param content The browser itself.
 */
@Composable
internal fun BrowserLayer(cover: BrowserCover, content: @Composable () -> Unit) {
    val isCovered = cover != BrowserCover.NONE
    val isMoving = cover == BrowserCover.PARTIAL
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var wasCovered by remember { mutableStateOf(false) }
    // Also when the covering screen starts to leave: its keyboard must be closing by the time the
    // browser is in front, or the page would make room for it. Not when it has just arrived, as the
    // user may already be in one of its fields.
    LaunchedEffect(isCovered, isMoving) {
        if (isMoving || (isCovered && !wasCovered)) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
        wasCovered = isCovered
    }

    BackHandler(enabled = isCovered) {}

    // The same limit that a destination has while it is not in front: it turns off every
    // BackHandler inside, whatever its state.
    val lifecycleOwner = rememberLifecycleOwner(
        maxLifecycle = if (isCovered) Lifecycle.State.CREATED else Lifecycle.State.RESUMED,
    )

    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isCovered) Modifier.clearAndSetSemantics {} else Modifier)
                .focusProperties { onEnter = { if (isCovered) cancelFocusChange() } }
                .focusGroup(),
        ) {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner, content = content)
        }
        if (isCovered) {
            // Also stops the touches that fall between the controls of the covering screen.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        }
    }
}
