package com.tony.incognitall.data.repository

import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.CookieBlockingMode
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.ProtectionLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

/**
 * Pins the stored form of the protection settings, so an update cannot lose a user's level.
 *
 * Keys and values are written out on purpose: a test that used the repository's own constants
 * would follow a rename instead of catching it.
 */
class UserPreferencesRepositoryImplTest {

    @Test
    fun `given a level stored by an earlier version when read then it is kept`() = runTest {
        val expected = mapOf(
            "PRIVATE" to ProtectionLevel.PRIVATE,
            "HARDENED" to ProtectionLevel.HARDENED,
            "MAXIMUM" to ProtectionLevel.MAXIMUM,
        )

        expected.forEach { (stored, level) ->
            val preferences = preferencesOf(stringPreferencesKey("protection_level") to stored)
            assertThat(repository(InMemoryDataStore(preferences)).getProtectionLevel())
                .isEqualTo(level)
        }
    }

    @Test
    fun `given no stored level when read then it is the default`() = runTest {
        assertThat(repository(InMemoryDataStore(preferencesOf())).getProtectionLevel())
            .isEqualTo(ProtectionLevel.default)
    }

    @Test
    fun `given a stored level that cannot be read when read then the strictest is used`() = runTest {
        val unknown = preferencesOf(stringPreferencesKey("protection_level") to "???")

        for (dataStore in listOf(InMemoryDataStore(unknown), UnreadableDataStore)) {
            assertThat(repository(dataStore).getProtectionLevel()).isEqualTo(ProtectionLevel.MAXIMUM)
        }
    }

    @Test
    fun `given settings replaced after damage when read then they are the strictest`() = runTest {
        val repository = repository(InMemoryDataStore(UserPreferencesRepositoryImpl.afterCorruption()))

        assertThat(repository.getProtectionLevel()).isEqualTo(ProtectionLevel.MAXIMUM)
        assertThat(repository.getCookieBlockingMode()).isEqualTo(CookieBlockingMode.STRICT)
        assertThat(repository.isAdblockEnabled()).isTrue()
        assertThat(repository.isSafeBrowsingEnabled()).isTrue()
        assertThat(repository.isUltraJavaScriptEnabled()).isFalse()
    }

    @Test
    fun `given preferences of an earlier version when read then ultra javascript is on`() = runTest {
        val stored = preferencesOf(stringPreferencesKey("protection_level") to "MAXIMUM")

        assertThat(repository(InMemoryDataStore(stored)).isUltraJavaScriptEnabled()).isTrue()
    }

    @Test
    fun `given ultra javascript turned off when stored then it reads back off`() = runTest {
        val dataStore = InMemoryDataStore(preferencesOf())
        val repository = repository(dataStore)

        repository.setUltraJavaScriptEnabled(false)

        assertThat(repository.isUltraJavaScriptEnabled()).isFalse()
        assertThat(dataStore.data.value[booleanPreferencesKey("ultra_javascript_enabled")]).isFalse()
    }

    @Test
    fun `given unreadable storage when read then ultra javascript is off`() = runTest {
        assertThat(repository(UnreadableDataStore).isUltraJavaScriptEnabled()).isFalse()
    }

    @Test
    fun `given nothing stored when read then the recommended wipe applies and the guide is due`() = runTest {
        val repository = repository(InMemoryDataStore(preferencesOf()))

        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.PRIVATE)).isNull()
        assertThat(repository.isGuideCompleted()).isFalse()
    }

    @Test
    fun `given both choices stored when read then they are kept`() = runTest {
        val repository = repository(InMemoryDataStore(preferencesOf()))

        repository.setBackgroundWipeDelay(ProtectionLevel.PRIVATE, BackgroundWipeDelay.NEVER)
        repository.markGuideCompleted()

        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.PRIVATE)).isEqualTo(BackgroundWipeDelay.NEVER)
        assertThat(repository.isGuideCompleted()).isTrue()
    }

    @Test
    fun `given unreadable storage when read then the shortest wipe applies and the guide stays away`() = runTest {
        assertThat(repository(UnreadableDataStore).getBackgroundWipeDelay(ProtectionLevel.PRIVATE))
            .isEqualTo(BackgroundWipeDelay.shortest)
        assertThat(repository(UnreadableDataStore).isGuideCompleted()).isTrue()
    }

    @Test
    fun `given a chosen delay when the level changes then it is forgotten for good`() = runTest {
        val repository = repository(InMemoryDataStore(preferencesOf()))
        repository.setProtectionLevel(ProtectionLevel.PRIVATE)
        repository.setBackgroundWipeDelay(ProtectionLevel.PRIVATE, BackgroundWipeDelay.NEVER)

        repository.setProtectionLevel(ProtectionLevel.PRIVATE)
        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.PRIVATE)).isEqualTo(BackgroundWipeDelay.NEVER)

        repository.setProtectionLevel(ProtectionLevel.HARDENED)
        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.HARDENED)).isNull()
        repository.setProtectionLevel(ProtectionLevel.PRIVATE)
        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.PRIVATE)).isNull()
    }

    @Test
    fun `given an unknown delay stored when read then the shortest wipe applies`() = runTest {
        val stored = preferencesOf(stringPreferencesKey("background_wipe_delay") to "TWO_DAYS")

        assertThat(repository(InMemoryDataStore(stored)).getBackgroundWipeDelay(ProtectionLevel.PRIVATE))
            .isEqualTo(BackgroundWipeDelay.shortest)
    }

    @Test
    fun `given an unknown level stored with a long delay when read then ultra does not take it`() = runTest {
        val repository = repository(
            InMemoryDataStore(
                preferencesOf(
                    stringPreferencesKey("protection_level") to "FUTURE_LEVEL",
                    stringPreferencesKey("background_wipe_delay") to BackgroundWipeDelay.NEVER.name,
                ),
            ),
        )

        assertThat(repository.getProtectionLevel()).isEqualTo(ProtectionLevel.MAXIMUM)
        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.MAXIMUM)).isNull()
    }

    @Test
    fun `given a delay of another level when read then it is not returned`() = runTest {
        val repository = repository(InMemoryDataStore(preferencesOf()))

        repository.setBackgroundWipeDelay(ProtectionLevel.HARDENED, BackgroundWipeDelay.NEVER)

        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.MAXIMUM)).isNull()
        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.HARDENED))
            .isEqualTo(BackgroundWipeDelay.NEVER)
    }

    @Test
    fun `given a delay chosen for a fallback level when stored then the level is stored with it`() = runTest {
        val repository = repository(InMemoryDataStore(preferencesOf()))
        repository.setProtectionLevel(ProtectionLevel.HARDENED)

        repository.setBackgroundWipeDelay(ProtectionLevel.MAXIMUM, BackgroundWipeDelay.NEVER)

        assertThat(repository.getProtectionLevel()).isEqualTo(ProtectionLevel.MAXIMUM)
        assertThat(repository.getBackgroundWipeDelay(ProtectionLevel.HARDENED)).isNull()
    }

    private fun repository(dataStore: DataStore<Preferences>) =
        UserPreferencesRepositoryImpl(dataStore, UnconfinedTestDispatcher())
}

private class InMemoryDataStore(initial: Preferences) : DataStore<Preferences> {
    override val data = MutableStateFlow(initial)

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(data.value).also { data.value = it }
}

private object UnreadableDataStore : DataStore<Preferences> {
    override val data: Flow<Preferences> = flow { throw IOException("unreadable") }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        throw IOException("unreadable")
}
