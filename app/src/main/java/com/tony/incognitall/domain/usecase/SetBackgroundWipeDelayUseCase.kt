package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Changes when the session is wiped after leaving the app, without touching the open session: no
 * data is cleared and no page reloads.
 *
 * @property userPreferencesRepository Stores the choice.
 * @property protectionPolicyTransition Publishes the policy that follows from it.
 */
class SetBackgroundWipeDelayUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val protectionPolicyTransition: ProtectionPolicyTransition,
) {
    /**
     * @param level Level the delay was chosen for.
     * @param delay The chosen delay, or `null` for the one recommended for [level]. It lasts until
     *        the level changes.
     * @throws IllegalStateException if another level is in use by now; nothing changes then.
     */
    suspend operator fun invoke(level: ProtectionLevel, delay: BackgroundWipeDelay?) =
        protectionPolicyTransition.storeForLevel(level) {
            userPreferencesRepository.setBackgroundWipeDelay(level, delay)
        }
}
