package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.GuideStart
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Reads whether the introductory guide is due and what it opens with.
 *
 * @property userPreferencesRepository Source of the stored choices.
 */
class GetGuideStartUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    /**
     * @return The start of the guide. The first time it suggests [ProtectionLevel.recommended],
     *         but never less than the level in use; later it opens on the level in use.
     */
    suspend operator fun invoke(): GuideStart {
        val isFirstRun = !userPreferencesRepository.isGuideCompleted()
        val active = userPreferencesRepository.getProtectionLevel()
        val suggested = if (isFirstRun) maxOf(active, ProtectionLevel.recommended) else active
        return GuideStart(
            isFirstRun = isFirstRun,
            activeLevel = active,
            suggestedLevel = suggested,
            backgroundWipeDelay = userPreferencesRepository.getBackgroundWipeDelay(suggested),
        )
    }
}
