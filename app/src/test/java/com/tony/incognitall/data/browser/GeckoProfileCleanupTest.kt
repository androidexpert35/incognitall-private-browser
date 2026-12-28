package com.tony.incognitall.data.browser

import android.content.ContextWrapper
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

/** Verifies profile deletion and the startup preferences that keep browsing data off the disk. */
class GeckoProfileCleanupTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val cacheDirectory: File by lazy { temporaryFolder.newFolder("cache") }
    private val wiper: GeckoProfileWiper by lazy {
        GeckoProfileWiper(
            object : ContextWrapper(null) {
                override fun getCacheDir(): File = cacheDirectory
            }
        )
    }

    /** A hard link shares its data with the profile file, so it exposes any write or truncation. */
    @Test
    fun `given profile file still in use when wiped then it is unlinked without being modified`() {
        val profileFile = File(cacheDirectory, "gecko_profile/storage/data.sqlite").apply {
            parentFile?.mkdirs()
            writeText("mapped content")
        }
        val stillInUse = File(temporaryFolder.root, "in-use")
        Files.createLink(stillInUse.toPath(), profileFile.toPath())

        wiper.wipe()

        assertThat(File(cacheDirectory, "gecko_profile").exists()).isFalse()
        assertThat(stillInUse.readText()).isEqualTo("mapped content")
    }

    @Test
    fun `given stale profile when fresh config is prepared then media stays in memory and storage stays on`() {
        val staleFile = File(cacheDirectory, "gecko_profile/stale").apply {
            parentFile?.mkdirs()
            writeText("stale")
        }

        val config = File(wiper.prepareFreshConfig()).readText()

        assertThat(staleFile.exists()).isFalse()
        assertThat(config).contains("browser.privatebrowsing.forceMediaMemoryCache: true")
        assertThat(config).contains("media.memory_cache_max_size: 16384")
        assertThat(config).contains("toolkit.shutdown.fastShutdownStage: 0")
        assertThat(config).doesNotContain("dom.indexedDB")
        assertThat(config).doesNotContain("dom.serviceWorkers")
    }
}
