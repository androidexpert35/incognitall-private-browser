package com.tony.incognitall.presentation.viewmodel.guide

import androidx.lifecycle.viewModelScope
import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.domain.usecase.CompleteGuideUseCase
import com.tony.incognitall.domain.usecase.GetGuideStartUseCase
import com.tony.incognitall.domain.usecase.PreviewProtectionLevelsUseCase
import com.tony.coreui.data.strings.StringResolver
import com.tony.coreui.presentation.viewmodel.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Drives the introductory guide, where the user chooses the protection level and what happens
 * after leaving the app. Nothing is applied before the last page is confirmed.
 *
 * @property getGuideStartUseCase Tells whether the guide is due and what it opens with.
 * @property previewProtectionLevelsUseCase Tells what each level enforces.
 * @property protectionPolicyResolver Tells when each level wipes with the drafted choice.
 * @property completeGuideUseCase Applies and stores the choices.
 * @property stringResolver Resolves the failure message.
 */
@HiltViewModel
class GuideViewModel @Inject constructor(
    private val getGuideStartUseCase: GetGuideStartUseCase,
    private val previewProtectionLevelsUseCase: PreviewProtectionLevelsUseCase,
    private val protectionPolicyResolver: ProtectionPolicyResolver,
    private val completeGuideUseCase: CompleteGuideUseCase,
    navigationManager: NavigationManager,
    private val stringResolver: StringResolver,
) : BaseViewModel<GuideUiState, GuideUiEvent, GuideEffect>(
    navigationManager = navigationManager,
    stringResolver = stringResolver,
) {

    /** State of the guide, never `null`. */
    val guideState: StateFlow<GuideUiState> = uiState
        .map { it.data ?: GuideUiState() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = GuideUiState(),
        )

    init {
        setIdleState(GuideUiState())
        load()
    }

    override fun handleEvent(event: GuideUiEvent) {
        if (event == GuideUiEvent.FailureShown) {
            updateUiData(currentModel().copy(failureMessage = null))
            return
        }
        val current = currentModel()
        // Before the stored choices are read a tap could be overwritten by them.
        if (current.isFirstRun == null || current.isApplying) return
        when (event) {
            GuideUiEvent.NextRequested -> next(current)
            GuideUiEvent.BackRequested -> back(current)
            GuideUiEvent.RecommendedRequested -> updateUiData(
                current.copy(
                    // Never less than the level in use.
                    selectedLevel = maxOf(
                        current.activeLevel ?: ProtectionLevel.recommended,
                        ProtectionLevel.recommended,
                    ),
                    step = GuideStep.READY,
                ).withWipe(null),
            )
            is GuideUiEvent.StepRequested -> updateUiData(current.copy(step = event.step))
            // Another level starts again from the delay recommended for it.
            is GuideUiEvent.LevelSelected -> if (event.level != current.selectedLevel) {
                updateUiData(current.copy(selectedLevel = event.level).withWipe(null))
            }
            is GuideUiEvent.WipeDelaySelected -> updateUiData(current.withWipe(event.delay))
            GuideUiEvent.FailureShown -> Unit
        }
    }

    private fun load() = executeAsync {
        val start = getGuideStartUseCase()
        updateUiData(
            currentModel().copy(
                isFirstRun = start.isFirstRun,
                activeLevel = start.activeLevel,
                selectedLevel = start.suggestedLevel,
            ).withWipe(start.backgroundWipeDelay),
        )
        val policies = previewProtectionLevelsUseCase().toPersistentMap()
        updateUiData(currentModel().copy(levelPolicies = policies))
    }

    private fun next(current: GuideUiState) {
        val following = GuideStep.entries.getOrNull(current.step.ordinal + 1)
        if (following == null) finish(current) else updateUiData(current.copy(step = following))
    }

    private fun back(current: GuideUiState) {
        val previous = GuideStep.entries.getOrNull(current.step.ordinal - 1)
        when {
            previous != null -> updateUiData(current.copy(step = previous))
            current.isFirstRun == false -> navigateUp()
        }
    }

    private fun finish(current: GuideUiState) {
        updateUiData(current.copy(isApplying = true, failureMessage = null))
        executeAsync {
            var failed = true
            var activeLevel = current.activeLevel
            try {
                failed = completeGuideUseCase(
                    level = current.selectedLevel,
                    backgroundWipeDelay = current.wipeDelay,
                    onWaiting = { updateUiData(currentModel().copy(isWaitingForSession = true)) },
                ) is Resource.Error
                // The level may have changed before the failure.
                if (failed) activeLevel = getGuideStartUseCase().activeLevel
            } finally {
                updateUiData(
                    currentModel().copy(
                        activeLevel = activeLevel,
                        // A later visit is leaving after a success: another tap must do nothing.
                        isApplying = !failed && current.isFirstRun == false,
                        isWaitingForSession = false,
                        hasFinished = !failed && current.isFirstRun == false,
                        // Takes the guide of the first run off the screen.
                        isFirstRun = failed && current.isFirstRun == true,
                        failureMessage = if (failed) {
                            stringResolver.get(R.string.guide_apply_failed)
                        } else {
                            null
                        },
                    ),
                )
            }
        }
    }

    private fun GuideUiState.withWipe(delay: BackgroundWipeDelay?): GuideUiState = copy(
        wipeDelay = delay,
        wipePolicies = ProtectionLevel.entries
            .associateWith { level ->
                protectionPolicyResolver.backgroundWipePolicy(
                    level = level,
                    delay = delay.takeIf { level == selectedLevel },
                )
            }
            .toPersistentMap(),
    )

    private fun currentModel(): GuideUiState = uiState.value.data ?: GuideUiState()
}
