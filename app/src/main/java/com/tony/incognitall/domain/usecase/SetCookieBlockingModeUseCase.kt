package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Persists the user's cookie-blocking policy choice.
 *
 * The caller is responsible for also calling [BrowserEngine.applyCookieBlocking] to
 * apply the change to the live GeckoView runtime.
 *
 * @property userPreferencesRepository Destination for the persisted mode.
 */
class SetCookieBlockingModeUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /**
     * @param mode The [CookieBlockingMode] chosen by the user.
     */
    suspend operator fun invoke(mode: CookieBlockingMode) =
        userPreferencesRepository.setCookieBlockingMode(mode)
}
