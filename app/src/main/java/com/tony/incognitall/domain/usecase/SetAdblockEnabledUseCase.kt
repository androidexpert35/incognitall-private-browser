package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Persists the user's adblock-enabled preference and applies it to the active browser engine.
 *
 * @property userPreferencesRepository Destination for the persisted flag.
 */
class SetAdblockEnabledUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /**
     * @param enabled `true` to enable adblocking; `false` to disable it.
     */
    suspend operator fun invoke(enabled: Boolean) =
        userPreferencesRepository.setAdblockEnabled(enabled)
}
