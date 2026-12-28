package com.tony.incognitall.data.blocklist

import com.google.common.truth.Truth.assertWithMessage
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Verifies network-rule parsing for third-party, domain, exception, and popup options.
 */
class AdblockEngineTest {

    @Test
    fun `given third party script rule when matching script request then request is blocked`() {
        val engine = AdblockEngine()

        engine.loadRules(
            listOf("||ads.example^\$third-party,script"),
        )

        val blocked = engine.shouldBlock(
            url = "https://ads.example/tracker.js",
            documentUrl = "https://publisher.example/article",
            requestType = "script",
            isPopupLike = false,
        )

        assertThat(blocked).isTrue()
    }

    @Test
    fun `given first party request for third party rule when matching then request is allowed`() {
        val engine = AdblockEngine()

        engine.loadRules(
            listOf("||cdn.example^\$third-party,script"),
        )

        val blocked = engine.shouldBlock(
            url = "https://cdn.example/app.js",
            documentUrl = "https://cdn.example/home",
            requestType = "script",
            isPopupLike = false,
        )

        assertThat(blocked).isFalse()
    }

    @Test
    fun `given exception rule when both blocking and exception match then request is allowed`() {
        val engine = AdblockEngine()

        engine.loadRules(
            listOf(
                "||ads.example^\$image",
                "@@||ads.example/allowed^\$image,domain=publisher.example",
            ),
        )

        val blocked = engine.shouldBlock(
            url = "https://ads.example/allowed/banner.png",
            documentUrl = "https://publisher.example/story",
            requestType = "image",
            isPopupLike = false,
        )

        assertThat(blocked).isFalse()
    }

    @Test
    fun `given domain option rule when context host differs then request is allowed`() {
        val engine = AdblockEngine()

        engine.loadRules(
            listOf("||metrics.example^\$xmlhttprequest,domain=publisher.example|news.example"),
        )

        val blocked = engine.shouldBlock(
            url = "https://metrics.example/collect",
            documentUrl = "https://shop.example/product",
            requestType = "xmlhttprequest",
            isPopupLike = false,
        )

        assertThat(blocked).isFalse()
    }

    @Test
    fun `given popup rule when popup like navigation occurs then request is blocked`() {
        val engine = AdblockEngine()

        engine.loadRules(
            listOf("||annoying-pop.example^\$popup"),
        )

        val blocked = engine.shouldBlock(
            url = "https://annoying-pop.example/landing",
            documentUrl = "https://publisher.example/story",
            requestType = "main_frame",
            isPopupLike = true,
        )

        assertThat(blocked).isTrue()
    }

    @Test
    fun `given rules for page parts when a link opens a page then it is not blocked`() {
        val engine = AdblockEngine()
        // The bare tokens are left over from a list that is split on spaces.
        engine.loadRules(listOf("*", "a", "p", "/ads.js", "||shop.example/banner^", "||shop.example^\$csp=script-src", "://www.\$third-party"))

        for (isPopupLike in listOf(true, false)) {
            val blocked = engine.shouldBlock(
                url = "https://www.shop.example/banner/ads.js",
                documentUrl = "https://publisher.example/story",
                requestType = "main_frame",
                isPopupLike = isPopupLike,
            )
            assertThat(blocked).isFalse()
        }
    }

    @Test
    fun `given rules for a whole host or for documents when a link opens it then it is blocked`() {
        for (rule in listOf("||ads.example^", "||ads.example^\$third-party", "/landing\$document", "/landing\$popup")) {
            val engine = AdblockEngine().apply { loadRules(listOf(rule)) }

            val blocked = engine.shouldBlock(
                url = "https://www.ads.example/landing",
                documentUrl = "https://publisher.example/story",
                requestType = "main_frame",
                isPopupLike = true,
            )
            assertWithMessage(rule).that(blocked).isTrue()
        }
    }

    @Test
    fun `given a host rule when a page of another host opens then it is not blocked`() {
        val engine = AdblockEngine().apply { loadRules(listOf("||ads.example^", "||www.shop.example^")) }

        assertThat(engine.opens("https://cdn.ads.example/x")).isFalse()
        assertThat(engine.opens("https://www.shop.example/")).isFalse()
        assertThat(engine.opens("https://shop.example/")).isTrue()
        assertThat(engine.opens("https://myads.example/x")).isTrue()
        assertThat(engine.opens("https://ads.example.org/")).isTrue()
        assertThat(engine.opens("https://shop.example/?from=https://ads.example/")).isTrue()
    }

    @Test
    fun `given a rule with an option that is not supported when a page opens then it is ignored`() {
        val engine = AdblockEngine().apply {
            loadRules(listOf("||ads.example^\$document,redirect=noop", "||pop.example^", "@@||pop.example^\$generichide"))
        }

        assertThat(engine.opens("https://ads.example/")).isTrue()
        assertThat(engine.opens("https://pop.example/")).isFalse()
    }

    @Test
    fun `given a cancelled rule when its page opens then it is not blocked`() {
        val engine = AdblockEngine().apply { loadRules(listOf("||ads.example^", "||ads.example^\$badfilter")) }

        assertThat(engine.opens("https://ads.example/")).isTrue()
    }

    @Test
    fun `given an exception for a host when its page opens then it is not blocked`() {
        val engine = AdblockEngine().apply { loadRules(listOf("||ads.example^", "@@||ads.example^")) }

        assertThat(engine.opens("https://ads.example/")).isTrue()
    }

    private fun AdblockEngine.opens(url: String): Boolean = !shouldBlock(
        url = url,
        documentUrl = "https://publisher.example/story",
        requestType = "main_frame",
    )
}
