package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.NavigationTarget
import java.net.IDN
import java.net.URI
import java.net.URLEncoder
import javax.inject.Inject

/**
 * Resolves raw address-bar input into either a direct URL load or a search query.
 *
 * The active search engine is resolved at call time via [GetSearchEngineUseCase], so a change
 * to the user's engine preference takes effect on the next navigation without restarting.
 *
 * @property getSearchEngineUseCase Provides the user's currently selected search engine.
 */
class ResolveNavigationTargetUseCase @Inject constructor(
    private val getSearchEngineUseCase: GetSearchEngineUseCase,
) {

    /**
     * Converts [rawInput] into a concrete [NavigationTarget].
     *
     * Inputs that already include `http`/`https`, or that look like a web host with a valid
     * top-level domain and no spaces, are treated as direct URLs. Everything else is routed
     * to the active search engine.
     *
     * @param rawInput User-entered address-bar text.
     * @return A [NavigationTarget.Url] for direct navigation, or a [NavigationTarget.Search]
     *         containing the raw query and the fully constructed search URL.
     */
    suspend operator fun invoke(rawInput: String): NavigationTarget {
        val normalizedInput = rawInput.trim()
        return if (isDirectUrl(normalizedInput)) {
            NavigationTarget.Url(normalizeUrl(normalizedInput))
        } else {
            val engine = getSearchEngineUseCase()
            NavigationTarget.Search(
                query = normalizedInput,
                resolvedUrl = buildSearchUrl(normalizedInput, engine.queryUrl),
            )
        }
    }

    private fun isDirectUrl(input: String): Boolean {
        if (input.isBlank() || input.any(Char::isWhitespace)) return false

        return if (HTTP_SCHEME_REGEX.containsMatchIn(input)) {
            parseHttpUri(input) != null
        } else {
            val uri = parseHttpUri("$HTTPS_SCHEME$input") ?: return false
            hostHasValidTopLevelDomain(uri.host)
        }
    }

    private fun normalizeUrl(input: String): String =
        if (HTTP_SCHEME_REGEX.containsMatchIn(input)) input else "$HTTPS_SCHEME$input"

    private fun parseHttpUri(value: String): URI? = runCatching {
        URI(value).takeIf { uri ->
            uri.scheme?.lowercase() in SUPPORTED_SCHEMES && !uri.host.isNullOrBlank()
        }
    }.getOrNull()

    private fun hostHasValidTopLevelDomain(host: String?): Boolean {
        if (host.isNullOrBlank() || '.' !in host) return false

        val asciiHost = runCatching { IDN.toASCII(host) }.getOrNull() ?: return false
        val tld = asciiHost.substringAfterLast('.', missingDelimiterValue = "")
        return VALID_TLD_REGEX.matches(tld)
    }

    private fun buildSearchUrl(query: String, queryUrl: String): String {
        val encodedQuery = URLEncoder.encode(query, UTF_8_NAME)
        return queryUrl + encodedQuery
    }

    private companion object {
        private val HTTP_SCHEME_REGEX = Regex("^https?://", RegexOption.IGNORE_CASE)
        private val VALID_TLD_REGEX = Regex("^(?:[a-zA-Z]{2,63}|xn--[a-zA-Z0-9-]{2,59})$")
        private val SUPPORTED_SCHEMES = setOf("http", "https")
        private const val HTTPS_SCHEME = "https://"
        private const val UTF_8_NAME = "UTF-8"
    }
}
