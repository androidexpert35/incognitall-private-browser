package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Returns whether the in-app ad-blocking engine is currently enabled.
 *
 * @property userPreferencesRepository Source of the persisted adblock preference.
 */
class GetAdblockEnabledUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /** @return `true` when adblocking is active; `false` when the user has disabled it. */
    suspend operator fun invoke(): Boolean = userPreferencesRepository.isAdblockEnabled()
}
