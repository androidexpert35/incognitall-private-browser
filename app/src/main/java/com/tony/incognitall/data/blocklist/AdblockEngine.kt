package com.tony.incognitall.data.blocklist

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.URI
import java.util.Locale
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * Tells whether a page the browser is about to open belongs to an advertiser or tracker.
 *
 * It judges redirects and popups. The requests of a page are judged by the built-in extension
 * (`network-filter.js`), which reads the same lists.
 *
 * Rules are loaded atomically via [loadRules], so [shouldBlock] always sees a consistent set. The
 * lists hold over 100,000 rules: those for a host are found by the host of the request, and a
 * pattern is compiled only when first needed.
 *
 * Supported ABP rule features:
 * - `||domain.com^` host-anchored rules, optionally with a path suffix
 * - `|https://...` absolute-start prefix rules
 * - Plain substring rules
 * - Exception rules starting with `@@`
 * - `domain=...`, `third-party`, `popup`, and common resource-type options
 *
 * A rule with any other option is dropped: applied without it, the rule would match too much.
 */
class AdblockEngine {

    private val lock = ReentrantReadWriteLock()

    private var rules = RuleSet()

    /** Controls whether [shouldBlock] performs rule matching. Defaults to `true`. */
    @Volatile private var enabled: Boolean = true

    private val _blockedRequests = MutableSharedFlow<Int>(extraBufferCapacity = 64)

    /**
     * Hot stream with the number of requests blocked since the previous element.
     *
     * No replay — late collectors miss past events. Overflow drops silently, so that blocking
     * is never delayed by its observers.
     */
    val blockedRequests: SharedFlow<Int> = _blockedRequests.asSharedFlow()

    /**
     * Atomically replaces the current rule set with the parsed [networkRules].
     *
     * Comment lines (`!`, `[`) and cosmetic rules (`##`) should have been stripped
     * before this call, but a defensive check is included.
     *
     * @param networkRules Raw network-filter lines from the downloaded list files.
     */
    fun loadRules(networkRules: List<String>) {
        val filteredRules = LinkedHashSet<String>(networkRules.size)
        val disabledRules = linkedSetOf<String>()

        for (line in networkRules) {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith('!') || t.startsWith('[') || COSMETIC_SEPARATORS.any(t::contains)) continue
            stripBadfilterRule(t)?.let(disabledRules::add)
            filteredRules.add(t)
        }

        val nextRules = RuleSet()
        for (rawRule in filteredRules) {
            if (stripBadfilterRule(rawRule) != null) continue
            if (disabledRules.isNotEmpty() && normalizeRuleForBadfilter(rawRule) in disabledRules) continue
            nextRules.add(rawRule)
        }

        lock.write { rules = nextRules }
    }

    private fun RuleSet.add(rawRule: String) {
        if (WHOLE_HOST_PATTERN.matches(rawRule)) {
            hosts += rawRule.substring(2, rawRule.length - 1).lowercase(Locale.ROOT)
            return
        }
        val rule = parseRule(rawRule) ?: return
        val host = HOST_PREFIX_PATTERN.find(rule.pattern.rawPattern)?.groupValues?.get(1)
        when {
            rule.isException -> exceptions += rule
            host != null -> byHost.getOrPut(host.lowercase(Locale.ROOT), ::mutableListOf) += rule
            else -> others += rule
        }
    }

    private fun stripBadfilterRule(rawRule: String): String? {
        val options = rawRule.substringAfter('$', missingDelimiterValue = "")
        if (options.isBlank()) return null

        val normalizedOptions = options.split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
        if (normalizedOptions.none { it.equals("badfilter", ignoreCase = true) }) return null

        val remainingOptions = normalizedOptions.filterNot { it.equals("badfilter", ignoreCase = true) }
        val normalizedRule = buildString {
            append(rawRule.substringBefore('$').trim())
            if (remainingOptions.isNotEmpty()) {
                append('$')
                append(remainingOptions.joinToString(","))
            }
        }
        return normalizeRuleForBadfilter(normalizedRule)
    }

    private fun normalizeRuleForBadfilter(rawRule: String): String =
        rawRule.lowercase(Locale.ROOT).trim()

    /**
     * Enables or disables rule matching globally.
     *
     * @param enabled `true` to activate blocking; `false` to let all requests through.
     */
    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    /** @return `true` when the engine is currently active. */
    fun isEnabled(): Boolean = enabled

    /**
     * Returns `true` when [url] matches at least one network filter rule **and** the
     * engine is enabled. Counts it in [blockedRequests] when a match is found.
     *
     * @param url Absolute URL of the request being evaluated.
     */
    fun shouldBlock(url: String): Boolean = shouldBlock(
        url = url,
        documentUrl = null,
        requestType = null,
        isPopupLike = false,
    )

    /**
     * Returns `true` when [url] matches at least one network filter rule for the supplied
     * request context.
     *
     * @param url Absolute URL of the request being evaluated.
     * @param documentUrl Absolute URL of the page that initiated the request, when known.
     * @param requestType Gecko/WebExtension-style resource type such as `script`,
     *        `image`, `stylesheet`, `sub_frame`, or `main_frame`.
     * @param isPopupLike `true` when the request is known to represent popup-style
     *        navigation rather than a same-tab load.
     */
    fun shouldBlock(
        url: String,
        documentUrl: String?,
        requestType: String?,
        isPopupLike: Boolean = false,
    ): Boolean {
        if (!enabled) return false

        val snapshot = lock.read { rules }
        val requestHost = extractHost(url)
        val contextHost = extractHost(documentUrl).ifBlank { requestHost }
        val matches = { rule: NetworkRule ->
            rule.matches(
                url = url,
                requestHost = requestHost,
                contextHost = contextHost,
                requestType = requestType,
                isPopupLike = isPopupLike,
            )
        }

        val isBlocked = hostAndParents(url).any { host ->
            host in snapshot.hosts || snapshot.byHost[host].orEmpty().any(matches)
        } || snapshot.others.any(matches)
        if (!isBlocked || snapshot.exceptions.any(matches)) return false

        recordBlocked(1)
        return true
    }

    /**
     * Adds [count] requests refused by the built-in extension, which judges the parts of a page.
     */
    fun recordBlocked(count: Int) {
        _blockedRequests.tryEmit(count)
    }

    /** `a.b.example` gives `a.b.example`, `b.example` and `example`. */
    private fun hostAndParents(url: String): Sequence<String> =
        generateSequence(extractHost(url, keepsWww = true).ifEmpty { null }) { host ->
            host.substringAfter('.', missingDelimiterValue = "").ifEmpty { null }
        }

    // ── Private ───────────────────────────────────────────────────────────────

    private fun parseRule(rawRule: String): NetworkRule? {
        val isException = rawRule.startsWith("@@")
        val ruleBody = if (isException) rawRule.removePrefix("@@") else rawRule
        val optionsMatch = OPTIONS_PATTERN.find(ruleBody)
        val barePattern = ruleBody.substring(0, optionsMatch?.range?.first ?: ruleBody.length).trim()
        if (barePattern.isEmpty()) return null

        val options = optionsMatch?.groupValues?.get(1).orEmpty()
        val resourceTypes = linkedSetOf<String>()
        val excludedResourceTypes = linkedSetOf<String>()
        val includedDomains = linkedSetOf<String>()
        val excludedDomains = linkedSetOf<String>()
        var thirdParty: Boolean? = null
        var popupOnly = false
        var hasUnknownOption = false
        var matchCase = false

        if (options.isNotBlank()) {
            options.split(',')
                .map(String::trim)
                .filter(String::isNotEmpty)
                .forEach { option ->
                    val normalizedOption = option.lowercase(Locale.ROOT)
                    when {
                        normalizedOption == "third-party" -> thirdParty = true
                        normalizedOption == "~third-party" -> thirdParty = false
                        normalizedOption == "popup" -> popupOnly = true
                        normalizedOption == "match-case" -> matchCase = true
                        normalizedOption.startsWith("domain=") -> {
                            normalizedOption.removePrefix("domain=")
                                .split('|')
                                .map(String::trim)
                                .filter(String::isNotEmpty)
                                .forEach { token ->
                                    if (token.startsWith('~')) {
                                        normalizeDomainToken(token.removePrefix("~"))?.let(excludedDomains::add)
                                    } else {
                                        normalizeDomainToken(token)?.let(includedDomains::add)
                                    }
                                }
                        }
                        normalizedOption.startsWith("~") -> {
                            normalizeResourceType(normalizedOption.removePrefix("~"))
                                ?.let(excludedResourceTypes::add)
                        }
                        else -> {
                            val resourceType = normalizeResourceType(normalizedOption)
                            if (resourceType != null) {
                                resourceTypes.add(resourceType)
                            } else if (normalizedOption !in WHOLE_PAGE_OPTIONS) {
                                hasUnknownOption = true
                            }
                        }
                    }
                }
        }

        if (hasUnknownOption) return null

        return NetworkRule(
            isException = isException,
            pattern = Pattern(barePattern, matchCase),
            // Most rules have none of these; the shared empty set keeps the lists small in memory.
            resourceTypes = resourceTypes.ifEmpty { emptySet() },
            excludedResourceTypes = excludedResourceTypes.ifEmpty { emptySet() },
            includedDomains = includedDomains.ifEmpty { emptySet() },
            excludedDomains = excludedDomains.ifEmpty { emptySet() },
            thirdParty = thirdParty,
            popupOnly = popupOnly,
            isWholeHost = WHOLE_HOST_PATTERN.matches(barePattern),
        )
    }

    private fun normalizeResourceType(option: String): String? = when (option) {
        "document" -> "main_frame"
        "subdocument" -> "sub_frame"
        "xhr" -> "xmlhttprequest"
        "beacon" -> "ping"
        "imageset" -> "image"
        "object-subrequest" -> "object"
        "main_frame",
        "sub_frame",
        "xmlhttprequest",
        "script",
        "image",
        "stylesheet",
        "media",
        "font",
        "object",
        "ping",
        "websocket",
        "popup",
        "other",
        "manifest",
        -> option
        else -> null
    }

    private fun normalizeDomainToken(token: String): String? {
        val normalized = token
            .lowercase(Locale.ROOT)
            .removePrefix("www.")
            .trim()
            .trimEnd('.')
        return normalized.takeIf(String::isNotBlank)
    }

    private fun extractHost(url: String?, keepsWww: Boolean = false): String {
        if (url.isNullOrBlank()) return ""
        return runCatching {
            // Without the path, where pages use characters that URI refuses.
            URI(url.substringBefore('?').substringBefore('#').split('/').take(3).joinToString("/")).host
                ?.lowercase(Locale.ROOT)
                ?.let { if (keepsWww) it else it.removePrefix("www.") }
                ?.trimEnd('.')
                .orEmpty()
        }.getOrElse { "" }
    }

    /** The rules of all lists, by the way they are found. */
    private class RuleSet {
        /** Hosts refused without conditions, which are most of the rules. */
        val hosts = HashSet<String>()
        val byHost = HashMap<String, MutableList<NetworkRule>>()
        val others = mutableListOf<NetworkRule>()
        val exceptions = mutableListOf<NetworkRule>()
    }

    /** The address part of a rule. An invalid one matches nothing. */
    private class Pattern(val rawPattern: String, private val matchCase: Boolean) {
        private val regex by lazy(LazyThreadSafetyMode.PUBLICATION) { compilePattern(rawPattern, matchCase) }

        fun matches(url: String): Boolean = regex?.containsMatchIn(url) == true
    }

    private class NetworkRule(
        val isException: Boolean,
        val pattern: Pattern,
        val resourceTypes: Set<String>,
        val excludedResourceTypes: Set<String>,
        val includedDomains: Set<String>,
        val excludedDomains: Set<String>,
        val thirdParty: Boolean?,
        val popupOnly: Boolean,
        val isWholeHost: Boolean,
    ) {
        fun matches(
            url: String,
            requestHost: String,
            contextHost: String,
            requestType: String?,
            isPopupLike: Boolean,
        ): Boolean {
            if (!isException && !canBlock(requestType)) return false
            if (!pattern.matches(url)) return false

            if (excludedDomains.any { hostsMatch(contextHost, it) }) return false
            if (includedDomains.isNotEmpty() && includedDomains.none { hostsMatch(contextHost, it) }) {
                return false
            }

            thirdParty?.let { expectedThirdParty ->
                if (isThirdParty(requestHost, contextHost) != expectedThirdParty) return false
            }

            if (popupOnly && !isPopupLike) return false

            val effectiveType = requestType?.lowercase(Locale.ROOT)
            if (excludedResourceTypes.isNotEmpty() && effectiveType != null && effectiveType in excludedResourceTypes) {
                return false
            }
            if (resourceTypes.isNotEmpty()) {
                val typeMatches = (effectiveType != null && effectiveType in resourceTypes) ||
                    (popupOnly && isPopupLike && "popup" in resourceTypes)
                if (!typeMatches) return false
            }

            return true
        }

        /**
         * Rules without a type are written for the parts of a page. Applied to a whole page they
         * would refuse ordinary links, so there only rules for an entire host count, besides those
         * that name documents or popups.
         */
        private fun canBlock(requestType: String?): Boolean =
            !requestType.equals(MAIN_FRAME_TYPE, ignoreCase = true) ||
                popupOnly || isWholeHost || MAIN_FRAME_TYPE in resourceTypes
    }

    private companion object {
        const val MAIN_FRAME_TYPE = "main_frame"

        /** Options outside the resource types that keep a host rule a refusal of the whole host. */
        val WHOLE_PAGE_OPTIONS = setOf("all", "important")
        val OPTIONS_PATTERN = Regex("""\$(~?[\w-]+(?:=[^,]*)?(?:,~?[\w-]+(?:=[^,]*)?)*)$""")
        val HOST_PREFIX_PATTERN = Regex("^\\|\\|([a-z0-9.-]+)[\\^/:?]", RegexOption.IGNORE_CASE)
        val WHOLE_HOST_PATTERN = Regex("\\|\\|[a-z0-9.-]+\\^", RegexOption.IGNORE_CASE)
        val COSMETIC_SEPARATORS = listOf("##", "#@#", "#?#", "#@?#", "#$#", "#@$#")

        fun compilePattern(rawPattern: String, matchCase: Boolean): Regex? {
            val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
            if (rawPattern.length >= 2 && rawPattern.startsWith('/') && rawPattern.endsWith('/')) {
                val body = rawPattern.substring(1, rawPattern.length - 1)
                if (body.isBlank()) return null
                return runCatching { Regex(body, options) }.getOrNull()
            }

            var patternBody = rawPattern
            val domainAnchored = patternBody.startsWith("||")
            if (domainAnchored) {
                patternBody = patternBody.removePrefix("||")
            }

            val startAnchored = !domainAnchored && patternBody.startsWith("|")
            if (startAnchored) {
                patternBody = patternBody.removePrefix("|")
            }

            val endAnchored = patternBody.endsWith("|")
            if (endAnchored) {
                patternBody = patternBody.dropLast(1)
            }

            val regex = buildString {
                if (domainAnchored) {
                    append("^[a-z][a-z0-9+.-]*://(?:[^/?#]*\\.)?")
                } else if (startAnchored) {
                    append("^")
                }

                patternBody.forEach { char ->
                    when (char) {
                        '*' -> append(".*")
                        '^' -> append("(?:[^a-zA-Z0-9_\\-.%]|$)")
                        '.' -> append("\\.")
                        '?' -> append("\\?")
                        '+' -> append("\\+")
                        '(' -> append("\\(")
                        ')' -> append("\\)")
                        '[' -> append("\\[")
                        ']' -> append("\\]")
                        '{' -> append("\\{")
                        '}' -> append("\\}")
                        '$' -> append("\\$")
                        '|' -> append("\\|")
                        '\\' -> append("\\\\")
                        else -> append(char)
                    }
                }

                if (endAnchored) {
                    append("$")
                }
            }

            return runCatching { Regex(regex, options) }.getOrNull()
        }

        fun hostsMatch(candidateHost: String, ruleHost: String): Boolean {
            if (candidateHost.isBlank() || ruleHost.isBlank()) return false
            return candidateHost == ruleHost || candidateHost.endsWith(".$ruleHost")
        }

        fun isThirdParty(requestHost: String, contextHost: String): Boolean {
            if (requestHost.isBlank() || contextHost.isBlank()) return false
            return !hostsMatch(requestHost, contextHost) && !hostsMatch(contextHost, requestHost)
        }
    }
}
