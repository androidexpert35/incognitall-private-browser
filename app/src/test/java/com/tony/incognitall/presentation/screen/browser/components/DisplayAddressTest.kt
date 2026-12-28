package com.tony.incognitall.presentation.screen.browser.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DisplayAddressTest {

    @Test
    fun aWebAddressIsReducedToItsSite() {
        assertThat(displayAddress("https://www.quaderni.example/a/b?c=d#e"))
            .isEqualTo(DisplayAddress("quaderni.example", isSite = true))
        assertThat(displayAddress("https://quaderni.example?q=1").text).isEqualTo("quaderni.example")
        assertThat(displayAddress("https://quaderni.example:8443/").text)
            .isEqualTo("quaderni.example:8443")
    }

    @Test
    fun anUnencryptedPageIsReported() {
        assertThat(displayAddress("HTTP://quaderni.example/"))
            .isEqualTo(DisplayAddress("quaderni.example", isSite = true, isInsecure = true))
    }

    @Test
    fun nothingInTheAddressCanPassForAnotherSite() {
        assertThat(displayAddress("https://bank.example@evil.example/").text)
            .isEqualTo("evil.example")
        assertThat(displayAddress("https://evil.example/@bank.example").text)
            .isEqualTo("evil.example")
        assertThat(displayAddress("https://evil.example\\@bank.example").text)
            .isEqualTo("evil.example")
        assertThat(displayAddress("blob:https://evil.example/1#https://bank.example/"))
            .isEqualTo(DisplayAddress("evil.example", isSite = true))
        // Not a site: shortened at the end, so that its start stays visible.
        assertThat(displayAddress("data:text/html,x#https://bank.example/").isSite).isFalse()
    }

    @Test
    fun otherTextIsShownAsItIs() {
        for (text in listOf("", "darkroom at home", "about:blank", "https://")) {
            assertThat(displayAddress(text)).isEqualTo(DisplayAddress(text))
        }
    }
}
