package com.tony.incognitall.data.browser

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ClosedTabMemoryTest {
    private val memory = ClosedTabMemory().apply { isEnabled = true }

    @Test
    fun `given no level yet when a tab closes then nothing is remembered`() {
        val untouched = ClosedTabMemory()
        untouched.remember("https://one.example/")
        assertThat(untouched.isEmpty).isTrue()
    }

    @Test
    fun `given several closed tabs when taken then the last one comes first and each only once`() {
        memory.remember("https://one.example/")
        memory.remember("http://two.example/")

        assertThat(memory.takeLast()).isEqualTo("http://two.example/")
        assertThat(memory.takeLast()).isEqualTo("https://one.example/")
        assertThat(memory.takeLast()).isNull()
        assertThat(memory.isEmpty).isTrue()
    }

    @Test
    fun `given more tabs than fit when closed then the oldest are forgotten`() {
        repeat(ClosedTabMemory.CAPACITY + 2) { memory.remember("https://$it.example/") }

        val kept = generateSequence { memory.takeLast() }.toList()

        assertThat(kept).hasSize(ClosedTabMemory.CAPACITY)
        assertThat(kept.last()).isEqualTo("https://2.example/")
    }

    @Test
    fun `given an address that is not a web page when closed then it is not remembered`() {
        listOf("", "about:blank", "data:text/html,x", "file:///sdcard/x", "javascript:alert(1)")
            .forEach(memory::remember)
        assertThat(memory.isEmpty).isTrue()
    }

    @Test
    fun `given remembered tabs when switched off then they are gone and none is added`() {
        memory.remember("https://one.example/")
        memory.isEnabled = false
        memory.remember("https://two.example/")
        memory.isEnabled = true
        assertThat(memory.isEmpty).isTrue()
    }

    @Test
    fun `given remembered tabs when cleared then they are gone`() {
        memory.remember("https://one.example/")
        memory.clear()
        assertThat(memory.takeLast()).isNull()
    }
}
