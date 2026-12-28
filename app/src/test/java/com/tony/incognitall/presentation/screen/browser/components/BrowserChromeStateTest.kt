package com.tony.incognitall.presentation.screen.browser.components

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.TestScope
import org.junit.Test

class BrowserChromeStateTest {

    private val chrome = BrowserChromeState(TestScope()).apply { updateCollapsible(100) }

    @Test
    fun theChromeFollowsTheFingerWithinItsTravel() {
        chrome.scrollBy(-30f)
        assertThat(chrome.offsetPx).isEqualTo(30f)
        chrome.scrollBy(-500f)
        assertThat(chrome.offsetPx).isEqualTo(100f)
        chrome.scrollBy(500f)
        assertThat(chrome.offsetPx).isEqualTo(0f)
    }

    @Test
    fun reversingAtEitherLimitMovesTheChromeImmediately() {
        repeat(30) { chrome.scrollBy(-10f) }
        chrome.scrollBy(1.5f)
        assertThat(chrome.offsetPx).isEqualTo(98.5f)
        repeat(30) { chrome.scrollBy(10f) }
        chrome.scrollBy(-1.5f)
        assertThat(chrome.offsetPx).isEqualTo(1.5f)
    }

    @Test
    fun geckoClippingGoesFromZeroToMinusTheTravel() {
        assertThat(chrome.verticalClippingPx).isEqualTo(0)
        chrome.scrollBy(-40.4f)
        assertThat(chrome.verticalClippingPx).isEqualTo(-40)
        chrome.scrollBy(-500f)
        assertThat(chrome.verticalClippingPx).isEqualTo(-100)
    }

    @Test
    fun aSlowGestureEndsAtTheNearestPosition() {
        chrome.scrollBy(-49f)
        assertThat(chrome.settleTarget(flingDirection = 0)).isEqualTo(0f)
        chrome.scrollBy(-2f)
        assertThat(chrome.settleTarget(flingDirection = 0)).isEqualTo(100f)
    }

    @Test
    fun aFlingEndsWhereItPoints() {
        chrome.scrollBy(-10f)
        assertThat(chrome.settleTarget(flingDirection = -1)).isEqualTo(100f)
        chrome.scrollBy(-80f)
        assertThat(chrome.settleTarget(flingDirection = 1)).isEqualTo(0f)
    }

    @Test
    fun aHiddenChromeStaysHiddenWhenItsHeightChanges() {
        chrome.scrollBy(-100f)
        chrome.updateCollapsible(140)
        assertThat(chrome.offsetPx).isEqualTo(140f)
        chrome.updateCollapsible(80)
        assertThat(chrome.offsetPx).isEqualTo(80f)
    }

    @Test
    fun aVisibleChromeStaysVisibleWhenItsHeightChanges() {
        chrome.updateCollapsible(140)
        assertThat(chrome.offsetPx).isEqualTo(0f)
    }
}
