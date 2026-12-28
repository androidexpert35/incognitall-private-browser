package com.tony.incognitall.presentation.viewmodel.guide

import androidx.compose.runtime.Immutable
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf

/** Pages of the introductory guide, in order. */
enum class GuideStep { WELCOME, LEVEL, EXIT, READY }

/**
 * Render state of the introductory guide. The choices are a draft until the guide ends.
 *
 * @property isFirstRun `true` until the guide has been completed once, `null` until read.
 * @property step Page on display.
 * @property activeLevel Level in use, or `null` until read.
 * @property selectedLevel Level chosen so far.
 * @property wipeDelay Chosen wipe after leaving the app, or `null` for the one recommended for
 *           [selectedLevel].
 * @property levelPolicies What each level enforces; empty until read. For the wipe use
 *           [wipePolicies], which follow the draft.
 * @property wipePolicies When each level would wipe: the draft for the selected one, the
 *           recommended delay for the others.
 * @property isApplying `true` while the choices are being applied.
 * @property isWaitingForSession `true` while the confirmed choices wait for the session to start.
 * @property hasFinished `true` once a later visit has applied its choices and has to be left. It is
 *           state and not a navigation command, because a command expires if the user stays away.
 * @property failureMessage Why the choices could not be applied, until shown.
 */
@Immutable
data class GuideUiState(
    val isFirstRun: Boolean? = null,
    val step: GuideStep = GuideStep.WELCOME,
    val activeLevel: ProtectionLevel? = null,
    val selectedLevel: ProtectionLevel = ProtectionLevel.recommended,
    val wipeDelay: BackgroundWipeDelay? = null,
    val levelPolicies: ImmutableMap<ProtectionLevel, ProtectionPolicy> = persistentMapOf(),
    val wipePolicies: ImmutableMap<ProtectionLevel, BackgroundWipePolicy> = persistentMapOf(),
    val isApplying: Boolean = false,
    val isWaitingForSession: Boolean = false,
    val hasFinished: Boolean = false,
    val failureMessage: String? = null,
) {
    /**
     * `true` while the guide of the first run hides the browser, also until it is known whether it
     * is due. It steps aside while its choices wait for the session, as the browser then shows how
     * the startup goes and what to do if it cannot continue.
     */
    val coversBrowser: Boolean
        get() = isFirstRun != false && !isWaitingForSession

    /** `true` when ending the guide clears a session the user may be in the middle of. */
    val endsSession: Boolean
        get() = isFirstRun == false && activeLevel != null && activeLevel != selectedLevel

    /** When the selected level would wipe with the current draft, or `null` until read. */
    val selectedWipePolicy: BackgroundWipePolicy?
        get() = wipePolicies[selectedLevel]
}
