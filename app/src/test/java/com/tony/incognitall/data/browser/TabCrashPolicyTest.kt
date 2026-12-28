package com.tony.incognitall.data.browser

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.UUID

/** Verifies that crashed tabs recover without entering a reload loop. */
class TabCrashPolicyTest {

    private val policy = TabCrashPolicy()
    private val tabId = UUID.randomUUID()

    @Test
    fun `given page that keeps crashing when reloaded twice then a third reload is refused`() {
        assertThat(policy.tryReload(tabId, nowMillis = 0)).isTrue()
        assertThat(policy.tryReload(tabId, nowMillis = 1_000)).isTrue()
        assertThat(policy.tryReload(tabId, nowMillis = 2_000)).isFalse()
    }

    @Test
    fun `given refused reload when a minute passes then the tab may reload again`() {
        repeat(3) { policy.tryReload(tabId, nowMillis = 0) }

        assertThat(policy.tryReload(tabId, nowMillis = 60_000)).isTrue()
    }

    @Test
    fun `given one crashing tab when another tab crashes then the other may still reload`() {
        repeat(3) { policy.tryReload(tabId, nowMillis = 0) }

        assertThat(policy.tryReload(UUID.randomUUID(), nowMillis = 0)).isTrue()
    }
}
