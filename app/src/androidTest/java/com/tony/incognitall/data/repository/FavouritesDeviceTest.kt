package com.tony.incognitall.data.repository

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.data.browser.GeckoProfileWiper
import com.tony.incognitall.data.browser.SessionResidueCleanerImpl
import com.tony.incognitall.data.security.KeystoreCipher
import com.tony.incognitall.data.security.SessionKeyManagerImpl
import com.tony.incognitall.domain.model.Favourite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

/** Proves with the real Keystore and file that favourites last and cannot be read on disk. */
@RunWith(AndroidJUnit4::class)
class FavouritesDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = context.noBackupFilesDir.resolve("datastore/favourites_test.preferences_pb")
    private val lamp = Favourite("https://lamp-shop.example/desk", "Desk lamp")

    @Before
    @After
    fun clean() {
        file.delete()
        deleteKey()
    }

    private fun deleteKey() =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)

    /** Opens the file as a new process would, and closes it afterwards. */
    private fun <T> inNewProcess(block: suspend (FavouritesRepositoryImpl) -> T): T = runBlocking {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { file },
        )
        try {
            block(FavouritesRepositoryImpl(store, KeystoreCipher(ALIAS), Dispatchers.IO))
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun stored() = inNewProcess { it.load(); it.favourites.value }

    @Test
    fun favouritesOutliveAWipeAndARestart() {
        inNewProcess { it.add(lamp) }
        runBlocking {
            SessionKeyManagerImpl().apply { generateKey() }.destroyKey()
            SessionResidueCleanerImpl(context, GeckoProfileWiper(context), Dispatchers.IO).run {
                deleteGeckoProfile()
                deleteTemporaryExports()
            }
        }
        assertThat(stored()).containsExactly(lamp)
    }

    @Test
    fun theFileShowsNeitherAddressNorTitle() {
        inNewProcess { it.add(lamp) }
        val content = file.readBytes().toString(Charsets.ISO_8859_1)
        assertThat(content).isNotEmpty()
        for (secret in listOf("lamp-shop", "https", "Desk")) assertThat(content).doesNotContain(secret)
    }

    @Test
    fun aLostKeyLeavesAnEmptyListThatWorks() {
        inNewProcess { it.add(lamp) }
        deleteKey()
        assertThat(stored()).isEmpty()
        inNewProcess { it.add(lamp) }
        assertThat(stored()).containsExactly(lamp)
    }

    @Test
    fun changedDataIsNotAccepted() {
        val cipher = KeystoreCipher(ALIAS)
        val encrypted = cipher.encrypt("secret".toByteArray())
        assertThat(cipher.decrypt(encrypted)).isEqualTo("secret".toByteArray())
        encrypted[encrypted.lastIndex] = (encrypted.last() + 1).toByte()
        assertThat(cipher.decrypt(encrypted)).isNull()
        assertThat(cipher.decrypt(ByteArray(3))).isNull()
    }

    private companion object {
        const val ALIAS = "favourites_test"
    }
}
