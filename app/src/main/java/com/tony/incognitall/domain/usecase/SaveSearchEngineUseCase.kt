package com.tony.incognitall.domain.usecase

import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.domain.resource.ResourceError
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Persists the user's chosen search engine so it survives across sessions.
 *
 * @property userPreferencesRepository Target store for the serialised engine key.
 */
class SaveSearchEngineUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {

    /**
     * Saves [engine] as the active search engine preference.
     *
     * @param engine The engine selected by the user.
     * @return [Resource.Success] on success, [Resource.Error] with a [ResourceError.StorageError]
     *         if the DataStore write fails (e.g. disk full).
     */
    suspend operator fun invoke(engine: SearchEngine): Resource<Unit> =
        runCatching { userPreferencesRepository.saveSearchEngine(engine) }
            .fold(
                onSuccess = { Resource.Success(Unit) },
                onFailure = { Resource.Error(it.message?.let { message -> ResourceError.StorageError(message) }) },
            )
}
