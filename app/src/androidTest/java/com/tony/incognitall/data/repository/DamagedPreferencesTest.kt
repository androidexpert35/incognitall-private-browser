package com.tony.incognitall.data.repository

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.di.PreferencesModule
import com.tony.incognitall.domain.model.ProtectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/** Runs on the device because DataStore cannot replace an existing file on Windows. */
@RunWith(AndroidJUnit4::class)
class DamagedPreferencesTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun damagedFile_becomesStrictAndCanBeChangedAgain() = runBlocking {
        File(folder.newFolder("datastore"), "user_prefs.preferences_pb").writeText("not preferences")
        val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            override fun getNoBackupFilesDir(): File = folder.root
        }
        val repository = UserPreferencesRepositoryImpl(
            PreferencesModule.provideUserPreferencesDataStore(context),
            Dispatchers.IO,
        )

        assertThat(repository.getProtectionLevel()).isEqualTo(ProtectionLevel.MAXIMUM)

        repository.setProtectionLevel(ProtectionLevel.PRIVATE)
        assertThat(repository.getProtectionLevel()).isEqualTo(ProtectionLevel.PRIVATE)
    }
}
