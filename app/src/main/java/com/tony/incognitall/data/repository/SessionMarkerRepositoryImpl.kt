package com.tony.incognitall.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.repository.SessionMarkerRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Stores the clean-close marker in the no-backup application Preferences DataStore.
 *
 * @property dataStore No-backup preferences store shared with non-sensitive app settings.
 * @property ioDispatcher Dispatcher used for DataStore I/O.
 */
class SessionMarkerRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SessionMarkerRepository {

    /** @return The preceding session marker, or `null` when no session has run yet. */
    override suspend fun wasPreviousSessionClosedCleanly(): Boolean? = withContext(ioDispatcher) {
        dataStore.data.first()[PREVIOUS_SESSION_CLOSED_CLEANLY]
    }

    /** Persists an unclean marker before Gecko is allowed to start. */
    override suspend fun markSessionOpen(): Unit = withContext(ioDispatcher) {
        dataStore.edit { preferences ->
            preferences[PREVIOUS_SESSION_CLOSED_CLEANLY] = false
        }
    }

    /** Persists a clean marker only after the coordinator completes every wipe step. */
    override suspend fun markSessionClosedCleanly(): Unit = withContext(ioDispatcher) {
        dataStore.edit { preferences ->
            preferences[PREVIOUS_SESSION_CLOSED_CLEANLY] = true
        }
    }

    private companion object {
        private val PREVIOUS_SESSION_CLOSED_CLEANLY =
            booleanPreferencesKey("previous_session_closed_cleanly")
    }
}
