package com.tony.incognitall.presentation.screen.browser.components

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf

/** `true` while a screen reader such as TalkBack explores the screen by touch. */
@Composable
internal fun rememberTouchExploration(): State<Boolean> {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    val changes = remember(manager) { manager?.touchExplorationChanges() ?: flowOf(false) }
    return changes.collectAsStateWithLifecycle(manager?.isTouchExplorationEnabled == true)
}

private fun AccessibilityManager.touchExplorationChanges(): Flow<Boolean> = callbackFlow {
    val listener = AccessibilityManager.TouchExplorationStateChangeListener { trySend(it) }
    addTouchExplorationStateChangeListener(listener)
    trySend(isTouchExplorationEnabled)
    awaitClose { removeTouchExplorationStateChangeListener(listener) }
}
