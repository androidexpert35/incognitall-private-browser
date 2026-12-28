package com.tony.incognitall.presentation.viewmodel.guide

import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.ProtectionLevel

/** User intents of the introductory guide. */
sealed interface GuideUiEvent {

    /** Goes to the next page; on the last one, applies the choices and ends the guide. */
    data object NextRequested : GuideUiEvent

    /** Goes to the previous page; on the first one, leaves a guide opened from the settings. */
    data object BackRequested : GuideUiEvent

    /** Selects the suggested choices and goes to the summary. */
    data object RecommendedRequested : GuideUiEvent

    /**
     * Opens a page from the summary.
     *
     * @property step The page to open.
     */
    data class StepRequested(val step: GuideStep) : GuideUiEvent

    /**
     * Selects a level without applying it.
     *
     * @property level The level the user tapped.
     */
    data class LevelSelected(val level: ProtectionLevel) : GuideUiEvent

    /** Chooses when the session is wiped after leaving the app. */
    data class WipeDelaySelected(val delay: BackgroundWipeDelay) : GuideUiEvent

    /** The pending failure message has been shown. */
    data object FailureShown : GuideUiEvent
}

/** One-shot effects of the guide. There are none: everything is in [GuideUiState]. */
sealed interface GuideEffect
