package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Returns the user's currently selected search engine.
 *
 * Always succeeds: if no preference has been saved or the stored key is unrecognised,
 * [SearchEngine.default] is returned. Callers therefore do not need to handle a failure path.
 *
 * @property userPreferencesRepository Source of persisted user preferences.
 */
class GetSearchEngineUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {

    /**
     * @return The active [SearchEngine], falling back to [SearchEngine.default] on any error.
     */
    suspend operator fun invoke(): SearchEngine =
        userPreferencesRepository.getSearchEngine()
}
