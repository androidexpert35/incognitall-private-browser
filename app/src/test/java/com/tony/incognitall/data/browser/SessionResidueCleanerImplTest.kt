package com.tony.incognitall.data.browser

import android.content.ContextWrapper
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Verifies deletion of plaintext export residue left by an interrupted older process. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionResidueCleanerImplTest {

    /** Ensures startup cleanup removes the complete export tree, including nested stale files. */
    @Test
    fun `given stale exports from previous process when cleaned then entire directory is deleted`() =
        runTest {
            val cacheDirectory = Files.createTempDirectory("incognitall-export-cleaner").toFile()
            try {
                val context = object : ContextWrapper(null) {
                    override fun getCacheDir(): File = cacheDirectory
                }
                val exportDirectory = File(cacheDirectory, "temp_exports")
                File(exportDirectory, "nested/stale-image.png").apply {
                    parentFile?.mkdirs()
                    writeBytes(byteArrayOf(1, 2, 3))
                }
                val cleaner = SessionResidueCleanerImpl(
                    context = context,
                    geckoProfileWiper = GeckoProfileWiper(context),
                    ioDispatcher = StandardTestDispatcher(testScheduler),
                )

                cleaner.deleteTemporaryExports()

                assertThat(exportDirectory.exists()).isFalse()
            } finally {
                cacheDirectory.deleteRecursively()
            }
        }
}
