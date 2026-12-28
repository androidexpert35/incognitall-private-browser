package com.tony.incognitall.data.browser

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Verifies registrable-domain extraction and allowlist matching for cookie suppression.
 */
class CookieConsentDomainMatcherTest {

    @Test
    fun `given multi label suffix when extracting registrable domain then etld plus one is returned`() {
        val registrableDomain =
            CookieConsentDomainMatcher.extractRegistrableDomain("https://www.service.barclays.co.uk/accounts")

        assertThat(registrableDomain).isEqualTo("barclays.co.uk")
    }

    @Test
    fun `given gov hostname when extracting registrable domain then government etld is preserved`() {
        val registrableDomain =
            CookieConsentDomainMatcher.extractRegistrableDomain("https://sub.agency.va.gov/briefing")

        assertThat(registrableDomain).isEqualTo("va.gov")
    }

    @Test
    fun `given exact allowlist match when checking site then site is allowlisted`() {
        val allowlisted = CookieConsentDomainMatcher.isAllowlisted(
            urlOrHost = "https://checkout.chase.com/pay",
            exactRegistrableDomains = setOf("chase.com"),
            prefixPatterns = emptySet(),
            suffixPatterns = emptySet(),
        )

        assertThat(allowlisted).isTrue()
    }

    @Test
    fun `given gov prefix rule when checking site then site is allowlisted`() {
        val allowlisted = CookieConsentDomainMatcher.isAllowlisted(
            urlOrHost = "https://gov.it/servizi",
            exactRegistrableDomains = emptySet(),
            prefixPatterns = setOf("gov."),
            suffixPatterns = emptySet(),
        )

        assertThat(allowlisted).isTrue()
    }

    @Test
    fun `given unmatched media domain when checking site then suppression stays enabled`() {
        val allowlisted = CookieConsentDomainMatcher.isAllowlisted(
            urlOrHost = "https://www.bbc.com/news",
            exactRegistrableDomains = setOf("chase.com"),
            prefixPatterns = setOf("gov."),
            suffixPatterns = setOf(".gov"),
        )

        assertThat(allowlisted).isFalse()
    }
}
