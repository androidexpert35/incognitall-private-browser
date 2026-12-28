package com.tony.incognitall.data.browser

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths

/** Verifies profile cleanup against filesystem artefacts created by Gecko on Android. */
@RunWith(AndroidJUnit4::class)
class GeckoProfileWiperTest {

    private lateinit var profileDirectory: File
    private lateinit var profileWiper: GeckoProfileWiper

    /** Creates an isolated empty profile location in the target application's cache. */
    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        profileDirectory = File(context.cacheDir, PROFILE_DIRECTORY_NAME)
        profileWiper = GeckoProfileWiper(context)
        profileWiper.wipe()
    }

    /** Removes any test residue even when an assertion fails. */
    @After
    fun tearDown() {
        profileWiper.wipe()
    }

    /** Ensures Gecko's dangling lock symlink cannot block startup cleanup. */
    @Test
    fun givenDanglingGeckoLockWhenProfileWipedThenLinkAndDirectoryAreDeleted() {
        assertThat(profileDirectory.mkdirs()).isTrue()
        val lockPath = profileDirectory.resolve(LOCK_FILE_NAME).toPath()
        Files.createSymbolicLink(lockPath, Paths.get(DANGLING_LOCK_TARGET))

        assertThat(Files.exists(lockPath)).isFalse()
        assertThat(Files.exists(lockPath, LinkOption.NOFOLLOW_LINKS)).isTrue()

        profileWiper.wipe()
        profileWiper.wipe()

        assertThat(Files.exists(lockPath, LinkOption.NOFOLLOW_LINKS)).isFalse()
        assertThat(profileDirectory.exists()).isFalse()
    }

    private companion object {
        const val PROFILE_DIRECTORY_NAME = "gecko_profile"
        const val LOCK_FILE_NAME = "lock"
        const val DANGLING_LOCK_TARGET = "127.0.0.1:+22210"
    }
}
