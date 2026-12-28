package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Returns the user's currently selected cookie-blocking policy.
 *
 * @property userPreferencesRepository Source of the persisted cookie-blocking preference.
 */
class GetCookieBlockingModeUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /** @return The persisted [CookieBlockingMode], or [CookieBlockingMode.default] if unset. */
    suspend operator fun invoke(): CookieBlockingMode =
        userPreferencesRepository.getCookieBlockingMode()
}
