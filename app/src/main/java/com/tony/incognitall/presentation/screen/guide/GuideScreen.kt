package com.tony.incognitall.presentation.screen.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.tony.incognitall.presentation.screen.guide.components.ExitPage
import com.tony.incognitall.presentation.screen.guide.components.LevelPage
import com.tony.incognitall.presentation.screen.guide.components.ReadyPage
import com.tony.incognitall.presentation.screen.guide.components.WelcomePage
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.MotionTokens
import com.tony.incognitall.presentation.viewmodel.guide.GuideStep
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiEvent
import com.tony.incognitall.presentation.viewmodel.guide.GuideUiState

/**
 * The introductory guide, drawn as an opaque overlay or as a settings page.
 *
 * @param state Current draft of the guide.
 * @param onEvent Sends a user intent.
 */
@Composable
fun GuideScreen(state: GuideUiState, onEvent: (GuideUiEvent) -> Unit) {
    // On the first page of a guide opened from the settings, back stays with the NavHost.
    BackHandler(enabled = state.isFirstRun != false || state.step != GuideStep.WELCOME) {
        onEvent(GuideUiEvent.BackRequested)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    state.failureMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            onEvent(GuideUiEvent.FailureShown)
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (state.isFirstRun != null) {
                AnimatedContent(
                    targetState = state.step,
                    transitionSpec = {
                        fadeIn(tween(MotionTokens.DurationShort)) togetherWith
                            fadeOut(tween(MotionTokens.DurationShort))
                    },
                    label = "guideStep",
                ) { step ->
                    when (step) {
                        GuideStep.WELCOME -> WelcomePage(state, onEvent)
                        GuideStep.LEVEL -> LevelPage(state, onEvent)
                        GuideStep.EXIT -> ExitPage(state, onEvent)
                        GuideStep.READY -> ReadyPage(state, onEvent)
                    }
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                // Above the pinned button, which is how the user tries again.
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp),
            )
        }
    }
}

@Preview
@Composable
private fun WelcomePreview() = GuidePreview(GuideStep.WELCOME)

@Preview
@Composable
private fun LevelStepPreview() = GuidePreview(GuideStep.LEVEL)

@Preview
@Composable
private fun ExitStepPreview() = GuidePreview(GuideStep.EXIT)

@Preview
@Composable
private fun ReadyPreview() = GuidePreview(GuideStep.READY)

@Composable
private fun GuidePreview(step: GuideStep) {
    IncognitAllPrivateBrowserTheme {
        GuideScreen(state = GuideUiState(isFirstRun = true, step = step), onEvent = {})
    }
}
