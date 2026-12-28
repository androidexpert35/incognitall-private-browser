package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Persists the user's GeckoView Safe Browsing preference.
 *
 * @property userPreferencesRepository Destination for the persisted Safe Browsing flag.
 */
class SetSafeBrowsingEnabledUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /**
     * @param enabled `true` to enable Safe Browsing; `false` to disable it.
     */
    suspend operator fun invoke(enabled: Boolean) =
        userPreferencesRepository.setSafeBrowsingEnabled(enabled)
}
