package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Returns whether GeckoView Safe Browsing protection is currently enabled.
 *
 * @property userPreferencesRepository Source of the persisted Safe Browsing preference.
 */
class GetSafeBrowsingEnabledUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /** @return `true` when Safe Browsing is active; `false` when the user disabled it. */
    suspend operator fun invoke(): Boolean = userPreferencesRepository.isSafeBrowsingEnabled()
}
