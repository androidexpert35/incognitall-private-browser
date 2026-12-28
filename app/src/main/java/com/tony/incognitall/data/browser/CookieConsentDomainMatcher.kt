package com.tony.incognitall.data.browser

import java.net.IDN
import java.net.URI
import java.util.Locale

/**
 * Resolves hostnames to registrable domains and evaluates allowlist patterns.
 *
 * The matcher keeps the public-suffix surface intentionally small and focused on the
 * domains required by the browser's shipped allowlist. This keeps the matching logic
 * dependency-free while still correctly handling the most common multi-label suffixes
 * used by banking, government, and media properties.
 */
internal object CookieConsentDomainMatcher {

    private val multiLabelSuffixes = setOf(
        "ac.uk",
        "co.jp",
        "co.nz",
        "co.uk",
        "com.au",
        "com.br",
        "com.mx",
        "com.tr",
        "edu.au",
        "gov.au",
        "gov.br",
        "gov.it",
        "gov.uk",
        "net.au",
        "org.au",
        "org.uk",
    )

    /**
     * Extracts the registrable domain (eTLD+1) from [urlOrHost].
     *
     * Returns an empty string when the input is blank, malformed, or resolves to a host
     * that cannot participate in cookie-banner policy matching (for example an IP literal).
     */
    fun extractRegistrableDomain(urlOrHost: String): String {
        val host = normalizeHost(urlOrHost) ?: return ""
        if (host.isBlank() || host.matches(IPV4_REGEX) || host.contains(':')) return ""

        if (host.endsWith(".gov")) {
            val parts = host.split('.')
            return if (parts.size >= 2) {
                parts.takeLast(2).joinToString(".")
            } else {
                host
            }
        }

        val parts = host.split('.')
        if (parts.size <= 2) return host

        val candidateSuffix = parts.takeLast(2).joinToString(".")
        return if (candidateSuffix in multiLabelSuffixes && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    /**
     * Returns `true` when [urlOrHost] matches any shipped or user-configured allowlist rule.
     */
    fun isAllowlisted(
        urlOrHost: String,
        exactRegistrableDomains: Set<String>,
        prefixPatterns: Set<String>,
        suffixPatterns: Set<String>,
    ): Boolean {
        val registrableDomain = extractRegistrableDomain(urlOrHost)
        if (registrableDomain.isBlank()) return false

        if (registrableDomain in exactRegistrableDomains) return true
        if (prefixPatterns.any(registrableDomain::startsWith)) return true
        if (suffixPatterns.any(registrableDomain::endsWith)) return true
        return false
    }

    private fun normalizeHost(urlOrHost: String): String? {
        val trimmed = urlOrHost.trim()
        if (trimmed.isBlank()) return null

        val host = runCatching {
            if (trimmed.contains("://")) {
                // Without the path, where pages use characters that URI refuses.
                URI(trimmed.substringBefore('?').substringBefore('#').split('/').take(3).joinToString("/")).host
            } else {
                trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
            }
        }.getOrNull()
            ?: return null

        val normalized = runCatching { IDN.toASCII(host) }.getOrDefault(host)
            .lowercase(Locale.ROOT)
            .trim()
            .trimEnd('.')
            .removePrefix("www.")

        return normalized.takeIf(String::isNotBlank)
    }

    private val IPV4_REGEX = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
}
