package com.tony.incognitall.data.blocklist

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Verifies the weekly gating policy used before remote blocklist syncs.
 */
class BlocklistSyncPolicyTest {

    @Test
    fun `given persisted lists missing when deciding sync then network refresh is required`() {
        val shouldSync = BlocklistSyncPolicy.shouldSync(
            lastSuccessfulSyncAt = 123L,
            hasPersistedLists = false,
            nowMillis = 456L,
        )

        assertThat(shouldSync).isTrue()
    }

    @Test
    fun `given persisted lists and recent sync when deciding sync then network refresh is skipped`() {
        val nowMillis = BlocklistSyncPolicy.syncIntervalMillis * 2

        val shouldSync = BlocklistSyncPolicy.shouldSync(
            lastSuccessfulSyncAt = nowMillis - BlocklistSyncPolicy.syncIntervalMillis + 1L,
            hasPersistedLists = true,
            nowMillis = nowMillis,
        )

        assertThat(shouldSync).isFalse()
    }

    @Test
    fun `given persisted lists and seven days elapsed when deciding sync then network refresh is required`() {
        val nowMillis = BlocklistSyncPolicy.syncIntervalMillis * 2

        val shouldSync = BlocklistSyncPolicy.shouldSync(
            lastSuccessfulSyncAt = nowMillis - BlocklistSyncPolicy.syncIntervalMillis,
            hasPersistedLists = true,
            nowMillis = nowMillis,
        )

        assertThat(shouldSync).isTrue()
    }
}
