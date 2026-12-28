package com.tony.incognitall.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.domain.repository.TextSizeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [TextSizeRepository] in the preferences file of the app.
 *
 * @property dataStore Preferences of the app.
 * @property ioDispatcher Dispatcher for the file.
 */
@Singleton
class TextSizeRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : TextSizeRepository {
    private val _textSize = MutableStateFlow(TextSize.DEFAULT)
    override val textSize: StateFlow<Int> = _textSize.asStateFlow()

    override suspend fun load() {
        val stored = withContext(ioDispatcher) {
            try {
                dataStore.data.first()[TEXT_SIZE_KEY]
            } catch (_: IOException) {
                null
            }
        }
        _textSize.value = TextSize.nearest(stored ?: TextSize.DEFAULT)
    }

    override suspend fun save(percent: Int) {
        _textSize.value = TextSize.nearest(percent)
        withContext(ioDispatcher) {
            // The current value, not the parameter: quick taps may arrive here out of order.
            dataStore.edit { preferences -> preferences[TEXT_SIZE_KEY] = _textSize.value }
        }
    }

    private companion object {
        val TEXT_SIZE_KEY = intPreferencesKey("text_size_percent")
    }
}
