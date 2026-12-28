package com.tony.incognitall.presentation.ui.theme

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Smallest screen widths, which is why landscape needs no case of its own here. */
class ProportionalScaleTest {

    @Test
    fun `scales each phone width to the 390 wide reference`() {
        assertThat(390f * proportionalScale(360)).isWithin(TOLERANCE).of(360f)
        assertThat(390f * proportionalScale(390)).isWithin(TOLERANCE).of(390f)
        assertThat(390f * proportionalScale(411)).isWithin(TOLERANCE).of(411f)
        assertThat(390f * proportionalScale(599)).isWithin(TOLERANCE).of(599f)
    }

    @Test
    fun `does not shrink below the floor`() {
        assertThat(proportionalScale(320)).isWithin(TOLERANCE).of(320f / 390f)
        assertThat(proportionalScale(300)).isEqualTo(0.82f)
    }

    @Test
    fun `keeps the system density on large screens`() {
        assertThat(proportionalScale(600)).isEqualTo(1f)
        assertThat(proportionalScale(840)).isEqualTo(1f)
    }

    @Test
    fun `keeps the system density when the width is unknown`() {
        assertThat(proportionalScale(0)).isEqualTo(1f)
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
