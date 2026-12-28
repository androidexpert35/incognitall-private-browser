package com.tony.incognitall.data.blocklist

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Verifies that blocklist downloads repair missing encrypted payloads even when metadata survived.
 */
class BlocklistDownloadDecisionTest {

    @Test
    fun `given same remote version but missing encrypted file when deciding persistence then writes payload`() {
        val shouldPersist = shouldPersistDownloadedList(
            storedVersion = "2026.06.07",
            remoteVersion = "2026.06.07",
            hasPersistedFile = false,
        )

        assertThat(shouldPersist).isTrue()
    }

    @Test
    fun `given unchanged version and existing encrypted file when deciding persistence then skips payload`() {
        val shouldPersist = shouldPersistDownloadedList(
            storedVersion = "2026.06.07",
            remoteVersion = "2026.06.07",
            hasPersistedFile = true,
        )

        assertThat(shouldPersist).isFalse()
    }
}
