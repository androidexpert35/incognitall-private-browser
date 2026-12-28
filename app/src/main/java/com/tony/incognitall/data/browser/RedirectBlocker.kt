package com.tony.incognitall.data.browser

import android.content.Context
import android.util.Log
import com.tony.incognitall.BuildConfig
import com.tony.incognitall.data.blocklist.AdblockEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoSession
import java.net.IDN
import java.util.LinkedHashMap
import java.util.Locale
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enforces redirect and popup policy for GeckoView sessions.
 *
 * The blocker keeps the fast-path decision logic in-process so `onLoadRequest` remains
 * cheap, while delegating gesture and redirect-chain telemetry to the existing built-in
 * WebExtension transport.
 *
 * @property context Application context used to load shipped JSON allowlists.
 * @property adblockEngine Shared EasyList / EasyPrivacy matcher reused for redirect targets.
 * @property cookieConsentController Shared extension transport used for native messaging.
 */
@Singleton
class RedirectBlocker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val adblockEngine: AdblockEngine,
    private val cookieConsentController: CookieConsentController,
) {

    private val popupAllowlist by lazy { loadPopupAllowlist() }
    private val videoPlayerDomains by lazy { loadVideoPlayerDomains() }

    private val sessionStates = WeakHashMap<GeckoSession, SessionState>()
    private val recentGestures = object : LinkedHashMap<String, TrustedGesture>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TrustedGesture>?): Boolean =
            size > MAX_GESTURES
    }

    init {
        cookieConsentController.addMessageListener(::handleExtensionMessage)
        pushExtensionConfig()
    }

    /**
     * Shares the current popup/video allowlists with the extension background page.
     */
    fun pushExtensionConfig() {
        cookieConsentController.pushExtensionMessage(
            JSONObject().apply {
                put("type", EXTENSION_CONFIG_MESSAGE)
                put("popupAllowlistDomains", JSONArray(popupAllowlist.alwaysAllowedDomains.sorted()))
                put("videoPlayerDomains", JSONArray(videoPlayerDomains.sorted()))
                put("suppressionTtlMs", SESSION_REDIRECT_SUPPRESSION_TTL_MS)
            },
        )
    }

    /**
     * Registers [session] for redirect-suppression state tracking.
     */
    fun registerSession(session: GeckoSession) {
        sessionStates.getOrPut(session) { SessionState() }
    }

    /**
     * Removes all policy state associated with [session].
     */
    fun clearSession(session: GeckoSession) {
        sessionStates.remove(session)
    }

    /**
     * Clears all live redirect-suppression and popup-observation state.
     */
    fun clearAllSessions() {
        sessionStates.clear()
    }

    /**
     * Evaluates a top-level [request] and returns `true` when Gecko should deny it.
     *
     * Deny reasons are intentionally documented inline against the matching section of the
     * implementation spec so production debugging can map each drop to the correct rule.
     */
    fun shouldDenyLoadRequest(
        session: GeckoSession,
        request: GeckoSession.NavigationDelegate.LoadRequest,
    ): Boolean {
        val sessionState = sessionStates.getOrPut(session) { SessionState() }

        if (request.isDirectNavigation) {
            sessionState.redirectSuppressions.clear()
            sessionState.pendingPopupRequestUrl = null
            sessionState.isLoadAskedByUser = true
            return false
        }

        if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
            return !shouldAllowPopupRequest(sessionState, request)
        }

        if (leavesAfterOpeningTab(sessionState, request)) {
            debugLog("Denied load to ${request.uri} by a page that just opened a tab.")
            return true
        }

        val sourceUrl = request.triggerUri.orEmpty()
        val destinationUrl = request.uri
        val sourceDomain = registrableDomain(sourceUrl)
        val destinationDomain = registrableDomain(destinationUrl)

        if (sourceDomain.isBlank() || destinationDomain.isBlank()) {
            return false
        }

        if (sourceDomain == destinationDomain) {
            return false
        }

        val now = System.currentTimeMillis()
        val suppressionTimestamp = sessionState.redirectSuppressions[sourceDomain]
        if (suppressionTimestamp != null) {
            val elapsed = now - suppressionTimestamp
            if (elapsed in 0 until SESSION_REDIRECT_SUPPRESSION_TTL_MS) {
                debugLog(
                    "Denied cross-domain load from $sourceDomain to $destinationUrl " +
                        "per Section 5 session suppression (${SESSION_REDIRECT_SUPPRESSION_TTL_MS - elapsed}ms remaining).",
                )
                return true
            }
            sessionState.redirectSuppressions.remove(sourceDomain)
        }

        if (!request.isRedirect) {
            return false
        }

        if (adblockEngine.shouldBlock(
                url = destinationUrl,
                documentUrl = sourceUrl,
                requestType = MAIN_FRAME_REQUEST_TYPE,
            )
        ) {
            // Section 4 / Layer 2: cross-domain top-level redirect to a tracker/ad blocklist target.
            recordDeniedRedirect(sessionState, sourceDomain, destinationUrl)
            debugLog(
                "Denied redirect from $sourceDomain to $destinationUrl " +
                    "per Section 4 Layer 2 cross-domain redirect rule.",
            )
            return true
        }

        return false
    }

    /**
     * Marks [session]'s current committed page as [url].
     */
    fun onLocationCommitted(session: GeckoSession, url: String?, hasUserGesture: Boolean) {
        val sessionState = sessionStates.getOrPut(session) { SessionState() }
        sessionState.currentUrl = url.orEmpty()
        sessionState.lastCommittedAtMs = System.currentTimeMillis()

        val popupObservation = sessionState.popupObservation ?: return
        val currentDomain = registrableDomain(url.orEmpty())
        if (currentDomain.isBlank()) return

        val expectedDomain = popupObservation.expectedDomain
        if (expectedDomain == null) {
            popupObservation.expectedDomain = currentDomain
            return
        }
        if (hasUserGesture || currentDomain in popupAllowlist.alwaysAllowedDomains) {
            sessionState.popupObservation = null
            return
        }
        if (currentDomain == expectedDomain) return

        sessionState.popupObservation = null
        val elapsed = System.currentTimeMillis() - popupObservation.openedAtMs
        if (popupObservation.permission == PopupPermission.SAME_SITE ||
            elapsed in 0 until POPUP_STABILITY_WINDOW_MS
        ) {
            popupObservation.onViolation()
            debugLog(
                "Closed popup that navigated from ${popupObservation.initialUrl} to ${url.orEmpty()} " +
                    "by itself.",
            )
        }
    }

    /**
     * Prepares [session] to accept a Gecko-created popup/new-tab session.
     */
    fun markPopupSessionCandidate(
        session: GeckoSession,
        initialUrl: String,
    ) {
        val sessionState = sessionStates.getOrPut(session) { SessionState() }
        sessionState.pendingPopupRequestUrl = initialUrl
    }

    /**
     * Uses up the permission of [session] to open a new Gecko session for [uri].
     *
     * @return Why the popup is allowed, or `null` when it is not.
     */
    fun takePopupPermission(session: GeckoSession, uri: String): PopupPermission? {
        val sessionState = sessionStates[session] ?: return null
        val pendingUrl = sessionState.pendingPopupRequestUrl ?: return null
        val pendingDomain = registrableDomain(pendingUrl)
        val requestedDomain = registrableDomain(uri)
        val matches = pendingUrl == uri || (pendingDomain.isNotBlank() && pendingDomain == requestedDomain)
        if (!matches) return null

        sessionState.pendingPopupRequestUrl = null
        val permission = sessionState.pendingPopupPermission
        // Sign-in and payment pages may move on while their window is open.
        if (permission != PopupPermission.KNOWN_SITE) {
            sessionState.openedTab = OpenedTab(
                sourceSite = siteOf(sessionState.currentUrl),
                openedAtMs = System.currentTimeMillis(),
            )
        }
        return permission
    }

    /**
     * Whether a page that just opened a tab now goes to another site by itself. Ad scripts open the
     * tapped link in a new tab and turn the page behind it, where Back returns, into an ad.
     */
    private fun leavesAfterOpeningTab(
        sessionState: SessionState,
        request: GeckoSession.NavigationDelegate.LoadRequest,
    ): Boolean {
        val openedTab = sessionState.openedTab ?: return false
        if (System.currentTimeMillis() - openedTab.openedAtMs !in 0 until OPENED_TAB_GUARD_MS) {
            sessionState.openedTab = null
            return false
        }
        // The address the user chose may lead on to another site.
        if (request.isRedirect && sessionState.isLoadAskedByUser) return false
        if (!isHttpLikeUrl(request.uri)) return false
        // Gecko does not name the source of a link marked noreferrer.
        val sourceUrl = request.triggerUri.orEmpty().ifBlank { sessionState.currentUrl }
        if (siteOf(sourceUrl) != openedTab.sourceSite) return false

        // The user is back on the page and touched another link.
        val isTouchedLink = matchesTrustedGesture(sourceUrl, request.uri, allowDomainMatch = false)
        val isRefused = !isTouchedLink &&
            siteOf(request.uri) != openedTab.sourceSite &&
            registrableDomain(request.uri) !in popupAllowlist.alwaysAllowedDomains
        // A refused load leaves the one before it as it was.
        if (!isRefused) sessionState.isLoadAskedByUser = isTouchedLink
        return isRefused
    }

    /**
     * Starts the check of where an allowed popup [session] goes by itself.
     *
     * A tapped link may pass through other sites at once, so the first page it shows is the
     * expected one. A page of the same site was not asked for by a visible link: it is watched
     * until the user acts in it.
     */
    fun beginPopupObservation(
        session: GeckoSession,
        initialUrl: String,
        permission: PopupPermission,
        onViolation: () -> Unit,
    ) {
        val sessionState = sessionStates.getOrPut(session) { SessionState() }
        sessionState.popupObservation = PopupObservation(
            initialUrl = initialUrl,
            permission = permission,
            expectedDomain = registrableDomain(initialUrl)
                .takeUnless { permission == PopupPermission.TAPPED_LINK },
            openedAtMs = System.currentTimeMillis(),
            onViolation = onViolation,
        )
    }

    private fun shouldAllowPopupRequest(
        sessionState: SessionState,
        request: GeckoSession.NavigationDelegate.LoadRequest,
    ): Boolean {
        // Gecko does not name the source of links marked noopener or noreferrer: it is the page
        // open in this tab.
        val sourceUrl = request.triggerUri.orEmpty().ifBlank { sessionState.currentUrl }

        if (!request.hasUserGesture) {
            debugLog(
                "Denied popup without user gesture from $sourceUrl to ${request.uri}.",
            )
            return false
        }

        if (!isHttpLikeUrl(request.uri)) {
            return true
        }

        if (adblockEngine.shouldBlock(
                url = request.uri,
                documentUrl = sourceUrl,
                requestType = MAIN_FRAME_REQUEST_TYPE,
                isPopupLike = true,
            )
        ) {
            debugLog(
                "Denied popup from $sourceUrl to ${request.uri} because the " +
                    "target matched an adblock rule.",
            )
            return false
        }

        val destinationDomain = registrableDomain(request.uri)
        if (destinationDomain in popupAllowlist.alwaysAllowedDomains) {
            sessionState.allowPopup(request.uri, PopupPermission.KNOWN_SITE)
            return true
        }

        // First, because a tapped link needs the least watching.
        if (matchesTrustedGesture(
                sourceUrl = sourceUrl,
                destinationUrl = request.uri,
                allowDomainMatch = false,
            )
        ) {
            sessionState.allowPopup(request.uri, PopupPermission.TAPPED_LINK)
            return true
        }

        // The exact host: hosts of one registrable domain can belong to different people.
        val sourceHost = hostOf(sourceUrl)
        if (sourceHost.isNotBlank() && sourceHost == hostOf(request.uri)) {
            sessionState.allowPopup(request.uri, PopupPermission.SAME_SITE)
            return true
        }

        val sourceDomain = registrableDomain(sourceUrl)
        if (sourceDomain in videoPlayerDomains &&
            matchesTrustedGesture(
                sourceUrl = sourceUrl,
                destinationUrl = request.uri,
                allowDomainMatch = true,
            )
        ) {
            sessionState.allowPopup(request.uri, PopupPermission.KNOWN_SITE)
            return true
        }

        debugLog(
            "Denied popup from $sourceDomain to ${request.uri} because it did not match the allowlist " +
                "or a trusted gesture token.",
        )
        return false
    }

    private fun matchesTrustedGesture(
        sourceUrl: String,
        destinationUrl: String,
        allowDomainMatch: Boolean,
    ): Boolean {
        val now = System.currentTimeMillis()
        val sourceDomain = registrableDomain(sourceUrl)
        // The newest: a page can change its address without Gecko naming the new one as the source.
        val candidate = synchronized(recentGestures) {
            listOfNotNull(recentGestures[sourceUrl], recentGestures[sourceDomain])
                .maxByOrNull(TrustedGesture::timestampMs)
        } ?: return false

        if (now - candidate.timestampMs > TRUSTED_GESTURE_WINDOW_MS) return false

        val gestureHref = candidate.href
        if (gestureHref.isBlank()) return false

        val hrefDomain = registrableDomain(gestureHref)
        val matches = withAsciiHost(gestureHref) == withAsciiHost(destinationUrl) ||
            (allowDomainMatch && hrefDomain.isNotBlank() &&
                hrefDomain == registrableDomain(destinationUrl))
        if (matches) {
            // One tap opens one tab.
            synchronized(recentGestures) { recentGestures.values.removeAll { it == candidate } }
        }
        return matches
    }

    private fun SessionState.allowPopup(url: String, permission: PopupPermission) {
        pendingPopupRequestUrl = url
        pendingPopupPermission = permission
    }

    private fun recordDeniedRedirect(
        sessionState: SessionState,
        sourceDomain: String,
        destinationUrl: String,
    ) {
        sessionState.redirectSuppressions[sourceDomain] = System.currentTimeMillis()
        while (sessionState.redirectSuppressions.size > MAX_SUPPRESSION_ENTRIES) {
            val eldestKey = sessionState.redirectSuppressions.entries.firstOrNull()?.key ?: break
            sessionState.redirectSuppressions.remove(eldestKey)
        }
        debugLog("Recorded denied redirect source $sourceDomain for destination $destinationUrl.")
    }

    private fun handleExtensionMessage(payload: JSONObject) {
        when (payload.optString("type")) {
            EXTENSION_GESTURE_MESSAGE -> {
                val sourceUrl = payload.optString("sourceUrl")
                val sourceDomain = registrableDomain(sourceUrl)
                val gesture = TrustedGesture(
                    sourceUrl = sourceUrl,
                    href = payload.optString("href"),
                    timestampMs = payload.optLong("timestamp", 0L),
                )
                synchronized(recentGestures) {
                    if (sourceUrl.isNotBlank()) {
                        recentGestures[sourceUrl] = gesture
                    }
                    if (sourceDomain.isNotBlank()) {
                        recentGestures[sourceDomain] = gesture
                    }
                }
            }

            EXTENSION_CHAIN_MESSAGE -> {
                val sourceDomain = payload.optString("sourceDomain")
                if (sourceDomain.isBlank()) return
                sessionStates.values.forEach { state ->
                    state.redirectSuppressions[sourceDomain] = System.currentTimeMillis()
                }
            }
        }
    }

    private fun loadPopupAllowlist(): PopupAllowlist {
        val rawJson = context.assets.open(POPUP_ALLOWLIST_ASSET_PATH).bufferedReader().use { it.readText() }
        val json = JSONObject(rawJson)
        return PopupAllowlist(
            alwaysAllowedDomains = buildSet {
                addAll(json.optJSONArray("oauthDomains").toStringSet())
                addAll(json.optJSONArray("paymentDomains").toStringSet())
                addAll(json.optJSONArray("alwaysAllowRegistrableDomains").toStringSet())
            },
        )
    }

    private fun loadVideoPlayerDomains(): Set<String> {
        val rawJson = context.assets.open(VIDEO_PLAYER_DOMAINS_ASSET_PATH).bufferedReader().use { it.readText() }
        val json = JSONObject(rawJson)
        return json.optJSONArray("exactRegistrableDomains").toStringSet()
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()

        val domains = linkedSetOf<String>()
        for (index in 0 until length()) {
            optString(index)
                .lowercase(Locale.ROOT)
                .trim()
                .takeIf(String::isNotBlank)
                ?.let(domains::add)
        }
        return domains
    }

    private fun registrableDomain(urlOrHost: String): String =
        CookieConsentDomainMatcher.extractRegistrableDomain(urlOrHost)

    /** The registrable domain, or the host itself when it has none, as an IP address. */
    private fun siteOf(url: String): String = registrableDomain(url).ifBlank { hostOf(url) }

    private fun isHttpLikeUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun hostOf(url: String): String =
        HostPattern.find(url)?.groupValues?.get(2).orEmpty().let(::asciiHost)

    /** Gecko names a site in its own alphabet, a page's link in the ASCII form. */
    private fun withAsciiHost(url: String): String =
        HostPattern.replace(url) { match -> match.groupValues[1] + asciiHost(match.groupValues[2]) }

    private fun asciiHost(host: String): String =
        runCatching { IDN.toASCII(host) }.getOrDefault(host).lowercase(Locale.ROOT)

    private fun debugLog(message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(LOG_TAG, message)
        }
    }

    private data class PopupAllowlist(
        val alwaysAllowedDomains: Set<String>,
    )

    private data class TrustedGesture(
        val sourceUrl: String,
        val href: String,
        val timestampMs: Long,
    )

    private data class PopupObservation(
        val initialUrl: String,
        val permission: PopupPermission,
        var expectedDomain: String?,
        val openedAtMs: Long,
        val onViolation: () -> Unit,
    )

    /** The last tab that a page of [sourceSite] opened. */
    private data class OpenedTab(
        val sourceSite: String,
        val openedAtMs: Long,
    )

    private data class SessionState(
        var currentUrl: String = "",
        var lastCommittedAtMs: Long = 0L,
        var pendingPopupRequestUrl: String? = null,
        var pendingPopupPermission: PopupPermission? = null,
        var popupObservation: PopupObservation? = null,
        var openedTab: OpenedTab? = null,
        /** The current load started from the app or from a touched link, not from a script. */
        var isLoadAskedByUser: Boolean = false,
        val redirectSuppressions: LinkedHashMap<String, Long> =
            LinkedHashMap(MAX_SUPPRESSION_ENTRIES, 0.75f, true),
    )

    private companion object {
        /** The scheme and any user info, then the host. */
        val HostPattern = Regex("^(https?://(?:[^/?#@]*@)?)([^/?#:]*)", RegexOption.IGNORE_CASE)
        const val LOG_TAG = "RedirectBlocker"
        const val MAIN_FRAME_REQUEST_TYPE = "main_frame"
        const val TRUSTED_GESTURE_WINDOW_MS = 1_500L
        const val POPUP_STABILITY_WINDOW_MS = 2_000L
        const val OPENED_TAB_GUARD_MS = 5_000L
        const val SESSION_REDIRECT_SUPPRESSION_TTL_MS = 60_000L
        const val MAX_SUPPRESSION_ENTRIES = 500
        const val MAX_GESTURES = 128
        const val EXTENSION_CONFIG_MESSAGE = "redirect-blocker/config"
        const val EXTENSION_GESTURE_MESSAGE = "redirect-blocker/gesture"
        const val EXTENSION_CHAIN_MESSAGE = "redirect-blocker/chain-detected"
        const val POPUP_ALLOWLIST_ASSET_PATH = "farbling_extension/popup-allowlist.json"
        const val VIDEO_PLAYER_DOMAINS_ASSET_PATH = "farbling_extension/video-player-domains.json"
    }
}

/** Why a page may open a new tab. */
enum class PopupPermission {
    /** The user touched a visible link to this address. */
    TAPPED_LINK,

    /** The page belongs to the host that opens it. */
    SAME_SITE,

    /** A sign-in, payment or video site listed in the app. */
    KNOWN_SITE,
}
