package com.tony.incognitall.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.TextSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

/** The stored form is written out on purpose: an update must not lose the user's size. */
class TextSizeRepositoryImplTest {
    private val key = intPreferencesKey("text_size_percent")

    private class MemoryStore(initial: Preferences) : DataStore<Preferences> {
        override val data = MutableStateFlow(initial)
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            transform(data.value).also { data.value = it }
    }

    private object BrokenStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IOException("unreadable") }
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            throw IOException("unwritable")
    }

    private fun TestScope.repository(store: DataStore<Preferences>) =
        TextSizeRepositoryImpl(store, StandardTestDispatcher(testScheduler))

    @Test
    fun `sizes go from 50 to 200 in steps of 10`() {
        val expected = mapOf(-5 to 50, 49 to 50, 50 to 50, 94 to 90, 95 to 100, 200 to 200, 999 to 200)
        expected.forEach { (percent, size) ->
            assertThat(TextSize.nearest(percent)).isEqualTo(size)
        }
    }

    @Test
    fun `given a stored size when loaded then it is current`() = runTest {
        val repository = repository(MemoryStore(preferencesOf(key to 140)))
        assertThat(repository.textSize.value).isEqualTo(100)
        repository.load()
        assertThat(repository.textSize.value).isEqualTo(140)
    }

    @Test
    fun `given nothing usable when loaded then a valid size is current`() = runTest {
        for ((store, size) in listOf(
            MemoryStore(emptyPreferences()) to 100,
            MemoryStore(preferencesOf(key to 5000)) to 200,
            BrokenStore to 100,
        )) {
            val repository = repository(store)
            repository.load()
            assertThat(repository.textSize.value).isEqualTo(size)
        }
    }

    @Test
    fun `given quick changes when saved then the last one is stored`() = runTest {
        val store = MemoryStore(emptyPreferences())
        val repository = repository(store)
        launch { repository.save(110) }
        launch { repository.save(120) }
        testScheduler.advanceUntilIdle()
        assertThat(repository.textSize.value).isEqualTo(120)
        assertThat(store.data.value[key]).isEqualTo(120)
    }
}
