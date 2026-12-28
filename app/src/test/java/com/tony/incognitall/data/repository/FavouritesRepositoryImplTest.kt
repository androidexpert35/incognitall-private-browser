package com.tony.incognitall.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.data.security.DurableCipher
import com.tony.incognitall.domain.model.Favourite
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import java.security.ProviderException
import kotlin.experimental.xor

class FavouritesRepositoryImplTest {
    private val lamp = Favourite("https://example.org/lamp", "Lamp")
    private val chair = Favourite("https://example.org/chair", "Sedia è bella 🪑")

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        var isFull = false
        val delays = mutableListOf<Long>()
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val changed = transform(data.value)
            if (isFull) throw IOException("full")
            data.value = changed
            // The real store also returns some time after the write.
            if (delays.isNotEmpty()) delay(delays.removeAt(0))
            return changed
        }
    }

    private class FakeCipher : DurableCipher {
        var isKeyLost = false
        var isFailing = false
        override fun encrypt(plain: ByteArray) = flip(plain).also { isKeyLost = false }
        override fun decrypt(encrypted: ByteArray): ByteArray? {
            if (isFailing) throw ProviderException("busy")
            return if (isKeyLost) null else flip(encrypted)
        }

        private fun flip(bytes: ByteArray) = ByteArray(bytes.size) { bytes[it] xor 0x5A }
    }

    private val store = MemoryStore()
    private val cipher = FakeCipher()

    private fun TestScope.repository() =
        FavouritesRepositoryImpl(store, cipher, StandardTestDispatcher(testScheduler))

    private suspend fun TestScope.stored(): List<Favourite> =
        repository().apply { load() }.favourites.value

    @Test
    fun `given saved pages when loaded again then they are there, newest first`() = runTest {
        val repository = repository()
        assertThat(repository.add(lamp)).isTrue()
        assertThat(repository.add(chair)).isTrue()
        assertThat(repository.favourites.value).containsExactly(chair, lamp).inOrder()
        assertThat(stored()).containsExactly(chair, lamp).inOrder()

        repository.remove(chair.url)
        assertThat(repository.favourites.value).containsExactly(lamp)
        assertThat(stored()).containsExactly(lamp)
    }

    @Test
    fun `given a saved page when saved again then it is replaced and becomes the newest`() = runTest {
        val repository = repository()
        repository.add(lamp)
        repository.add(chair)
        repository.add(lamp.copy(title = "  New lamp "))
        assertThat(stored()).containsExactly(lamp.copy(title = "New lamp"), chair).inOrder()
    }

    @Test
    fun `given a full list when a page is added then nothing is dropped for it`() = runTest {
        val repository = repository()
        repeat(Favourite.MAX_COUNT) { repository.add(Favourite("https://example.org/$it", "$it")) }
        assertThat(repository.add(lamp)).isFalse()
        assertThat(stored()).hasSize(Favourite.MAX_COUNT)
        assertThat(stored()).doesNotContain(lamp)
        assertThat(repository.add(Favourite("https://example.org/0", "again"))).isTrue()
    }

    @Test
    fun `given an address that is not a web page when added then it is refused`() = runTest {
        for (url in listOf("", "about:blank", "javascript:alert(1)", "data:text/html,x", "file:///a")) {
            val failure = runCatching { repository().add(Favourite(url, "x")) }.exceptionOrNull()
            assertThat(failure).isInstanceOf(IllegalArgumentException::class.java)
        }
        assertThat(stored()).isEmpty()
    }

    @Test
    fun `given a very long address when saved then it is kept whole`() = runTest {
        val long = Favourite("https://example.org/" + "a".repeat(100_000), "")
        repository().add(long)
        assertThat(stored()).containsExactly(long)
    }

    @Test
    fun `given a lost key when loaded then the list is empty and can be used again`() = runTest {
        repository().add(lamp)
        cipher.isKeyLost = true
        val repository = repository()
        repository.load()
        assertThat(repository.favourites.value).isEmpty()
        repository.add(chair)
        assertThat(stored()).containsExactly(chair)
    }

    @Test
    fun `given a passing key error when changed then the error is reported and nothing is lost`() = runTest {
        val repository = repository()
        repository.add(lamp)
        cipher.isFailing = true
        for (action in listOf<suspend () -> Unit>(
            { repository.load() },
            { repository.add(chair) },
            { repository.remove(lamp.url) },
        )) {
            assertThat(runCatching { action() }.exceptionOrNull())
                .isInstanceOf(ProviderException::class.java)
        }
        assertThat(repository.favourites.value).containsExactly(lamp)
        cipher.isFailing = false
        assertThat(stored()).containsExactly(lamp)
    }

    @Test
    fun `given a full disk when a page is added then it is not shown as saved`() = runTest {
        val repository = repository()
        repository.add(lamp)
        store.isFull = true
        assertThat(runCatching { repository.add(chair) }.exceptionOrNull())
            .isInstanceOf(IOException::class.java)
        assertThat(repository.favourites.value).containsExactly(lamp)
    }

    @Test
    fun `given data of a newer version when changed then it is left alone`() = runTest {
        val key = byteArrayPreferencesKey("favourites")
        val newer = cipher.encrypt(byteArrayOf(0, 0, 0, 2, 0, 0, 0, 0))
        store.updateData { it.toMutablePreferences().apply { set(key, newer) } }
        assertThat(runCatching { repository().add(lamp) }.exceptionOrNull())
            .isInstanceOf(IOException::class.java)
        assertThat(store.data.value[key]).isEqualTo(newer)
    }

    @Test
    fun `given a slow first write when another follows then the last state wins`() = runTest {
        val repository = repository()
        store.delays += listOf(100L, 1L)
        launch { repository.add(lamp) }
        launch { repository.add(chair) }
        testScheduler.advanceUntilIdle()
        assertThat(repository.favourites.value).containsExactly(chair, lamp).inOrder()
    }

    @Test
    fun `given a caller that goes away during the write then the state matches the file`() = runTest {
        val repository = repository()
        store.delays += 100L
        val caller = launch { repository.add(lamp) }
        testScheduler.advanceTimeBy(50)
        caller.cancel()
        testScheduler.advanceUntilIdle()
        assertThat(stored()).containsExactly(lamp)
        assertThat(repository.favourites.value).containsExactly(lamp)
    }

    @Test
    fun `given pages saved at the same time then none is lost`() = runTest {
        val repository = repository()
        repeat(20) { launch { repository.add(Favourite("https://example.org/$it", "$it")) } }
        testScheduler.advanceUntilIdle()
        assertThat(repository.favourites.value).hasSize(20)
        assertThat(stored()).hasSize(20)
    }
}
