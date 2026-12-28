package com.tony.incognitall.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import com.tony.incognitall.data.security.DurableCipher
import com.tony.incognitall.di.qualifier.FavouritesStorage
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.domain.repository.FavouritesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [FavouritesRepository] in a file of its own, which holds one encrypted value.
 *
 * @property dataStore File of the favourites. It is replaced as a whole on every change, so an
 *   interrupted write leaves the previous list.
 * @property cipher Protects the list.
 * @property ioDispatcher Dispatcher for the file and the key.
 */
@Singleton
class FavouritesRepositoryImpl @Inject constructor(
    @param:FavouritesStorage private val dataStore: DataStore<Preferences>,
    @param:FavouritesStorage private val cipher: DurableCipher,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FavouritesRepository {
    /** Keeps [favourites] in the order of the writes. */
    private val mutex = Mutex()

    private val _favourites = MutableStateFlow<List<Favourite>>(emptyList())
    override val favourites: StateFlow<List<Favourite>> = _favourites.asStateFlow()

    override suspend fun load() = mutex.withLock {
        _favourites.value = withContext(ioDispatcher) { read(dataStore.data.first()) }
    }

    override suspend fun add(favourite: Favourite): Boolean {
        require(Favourite.isSupported(favourite.url)) { "Not a web page" }
        val entry = favourite.copy(title = favourite.title.trim().take(MAX_TITLE_LENGTH))
        var isAdded = false
        update { current ->
            val others = current.filterNot { it.url == entry.url }
            isAdded = others.size < Favourite.MAX_COUNT
            if (isAdded) listOf(entry) + others else current
        }
        return isAdded
    }

    override suspend fun remove(url: String) =
        update { current -> current.filterNot { it.url == url } }

    /** Starts from the stored list, not from [favourites], which may not be loaded. */
    private suspend fun update(change: (List<Favourite>) -> List<Favourite>) = mutex.withLock {
        // A write that has started always ends, so its result must reach the flow too.
        withContext(NonCancellable + ioDispatcher) {
            var changed = emptyList<Favourite>()
            dataStore.edit { preferences ->
                val current = read(preferences)
                changed = change(current)
                if (changed != current) {
                    preferences[KEY] = cipher.encrypt(FavouritesCodec.encode(changed))
                }
            }
            _favourites.value = changed
        }
    }

    private fun read(preferences: Preferences): List<Favourite> =
        preferences[KEY]?.let(cipher::decrypt)?.let(FavouritesCodec::decode).orEmpty()

    private companion object {
        val KEY = byteArrayPreferencesKey("favourites")
        const val MAX_TITLE_LENGTH = 200
    }
}
