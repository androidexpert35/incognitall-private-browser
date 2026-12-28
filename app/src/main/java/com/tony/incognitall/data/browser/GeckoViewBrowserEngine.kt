package com.tony.incognitall.data.browser

import android.os.SystemClock
import android.util.Log
import com.tony.incognitall.data.blocklist.AdblockEngine
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.FingerprintingProtectionMode
import com.tony.incognitall.domain.model.FindInPageResult
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.PageTools
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * [BrowserEngine] implementation backed by Mozilla GeckoView.
 *
 * ## Session lifecycle
 * [GeckoRuntime] is a singleton shared for the process lifetime. [GeckoSession] is
 * created fresh on each [initialize] call (i.e., once per app start) and permanently
 * closed by [closeSessions]. GeckoModule forces the runtime profile into
 * `cacheDir/gecko_profile` via a generated startup config file, and that directory is
 * deleted during teardown. Neither the session state nor history is ever written
 * to app-persistent storage.
 *
 * ## Privacy guarantees
 * - Private mode is forced (`usePrivateMode = true`) — Gecko discards cookies,
 *   cache, and history the moment the session is closed.
 * - Tracking protection is active at the runtime level (STRICT anti-tracking plus the
 *   app-selected cookie policy); the
 *   session-level flag doubles the guard.
 * - No [GeckoSession.HistoryDelegate] is registered, so Gecko never builds an
 *   in-memory or on-disk navigation history list.
 * - Gecko's native identity is left intact: the app does not override Navigator, Screen,
 *   WebGL, canvas, or the session user agent with a contradictory Chromium persona.
 *
 * ## Network integration
 * Gecko's internal Necko stack handles all browser traffic and cannot be replaced
 * with OkHttp. Privacy enforcement at the network layer is done through the runtime's
 * [org.mozilla.geckoview.ContentBlocking.Settings] plus the built-in WebExtension's
 * `webRequest` listener for EasyList/EasyPrivacy-derived request cancellation
 * (see [com.tony.incognitall.di.GeckoModule]).
 * The OkHttp client from [com.tony.incognitall.di.NetworkModule] is independent and
 * handles app-level requests (DoH, etc.) only.
 *
 * ## Thread model
 * All [GeckoSession] calls and delegate callbacks are dispatched on the main thread.
 * [pageState] emissions originate on the main thread via `trySend` (non-suspending,
 * thread-safe), and are collected on whichever dispatcher the caller uses.
 *
 * ## Privacy WebExtension
 * A built-in extension at `resource://android/assets/farbling_extension/` is installed
 * once by [CookieConsentController]. The legacy resource path and native application ID are
 * retained for compatibility, but the extension handles only blocking, cookie consent,
 * popup, redirect, and viewport behavior. It does not inject browser-identity overrides.
 *
 * ## View attachment
 * The underlying [GeckoSession] is exposed via [currentSession] so the Presentation
 * layer can attach it to a `GeckoView` widget through `AndroidView`. The session
 * reference must never be passed beyond the Presentation layer or retained across
 * recompositions.
 *
 * ## Terminal teardown
 * [closeSessions] closes all sessions via [TabManagerImpl], [clearBrowsingData] awaits Gecko's
 * storage clear, and [shutdown] awaits the runtime's exit. The process-scoped session coordinator owns
 * their ordering and emits the terminal [SessionState.Wiped] state.
 *
 * ## Content-process loss
 * Android may kill the process that renders a page, and a page may crash it. Gecko then closes the
 * session. The visible tab is reopened with its original private settings and reloaded at once; a
 * hidden tab is recovered when it is next shown. [TabCrashPolicy] stops reload loops.
 *
 * @property geckoRuntimeProvider Lazy access to the process-scoped [GeckoRuntime].
 * @property promptQueue Holds the active page's prompts until they are answered.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class GeckoViewBrowserEngine @Inject constructor(
    private val geckoRuntimeProvider: Provider<GeckoRuntime>,
    private val adblockEngine: AdblockEngine,
    private val cookieConsentController: CookieConsentController,
    private val redirectBlocker: RedirectBlocker,
    private val tabManager: TabManagerImpl,
    private val geckoPreferenceWriter: GeckoPreferenceWriter,
    private val promptQueue: BrowserPromptQueue,
) : BrowserEngine, PageTools {
    private companion object {
        const val PlaceholderUrl = "about:blank"
        const val LOG_TAG = "GeckoBrowserEngine"

        /* Gecko prefs without a typed GeckoRuntimeSettings API, driven by the protection level. */
        const val PREF_WEBGL_DISABLED = "webgl.disabled"
        const val PREF_WEBRTC_PEER_CONNECTION = "media.peerconnection.enabled"
        const val PREF_WEBRTC_DEVICE_ENUMERATION = "media.navigator.enabled"
        const val PREF_WEB_AUDIO = "dom.webaudio.enabled"

        /** Longest wait for each Gecko teardown step before the wipe moves on without it. */
        const val TEARDOWN_TIMEOUT_MILLIS = 5_000L

        /*
         * Verification checklist for zero disk persistence after a browsing session:
         * 1. Browse normally for several minutes.
         * 2. Trigger panic close.
         * 3. Confirm `cacheDir/gecko_profile/` is missing or empty.
         * 4. Confirm `filesDir/` contains no Gecko profile artefacts.
         * 5. Relaunch the app and verify Gecko starts with no cached pages or restored state.
         */
    }

    /**
     * Tracks whether the active session can currently navigate backward.
     *
     * Kept as a synchronous property so the Activity can handle system back presses
     * without waiting for a Flow collection round-trip.
     */
    override var canGoBack: Boolean = false
        private set

    /**
     * Stable identifier for the single tab managed by this engine instance.
     * Regenerated each time a new [GeckoViewBrowserEngine] is instantiated (i.e., each
     * app start), which aligns with the "no session persistence" requirement.
     */
    private val tabId: UUID = UUID.randomUUID()

    /** Cached only after the session coordinator completes mandatory startup cleanup. */
    private var runtimeInstance: GeckoRuntime? = null

    /**
     * Coroutine scope tied to the engine's lifetime. Uses [Dispatchers.Main.immediate]
     * because all GeckoView work is anchored to the main thread.
     */
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * The active [GeckoSession], or null when the engine is not initialised.
     *
     * Delegates to [TabManagerImpl.activeGeckoSession] so that tab switches performed by
     * [TabManagerImpl] are reflected here immediately without a separate field.
     * Must be read on the main thread.
     */
    val currentSession: GeckoSession?
        get() = tabManager.activeGeckoSession.value

    /**
     * Hot stream of [BrowserTab] snapshots.
     *
     * Switches automatically to the new [GeckoSession] whenever the active tab changes in
     * [TabManagerImpl]. Each session has one [SessionObserver] that keeps its state, also while
     * the tab is hidden; this flow follows the observer of the visible one.
     *
     * Emits the last known snapshot to new collectors (`replay = 1`). Stops emitting
     * after [closeSessions]. Terminally destroyed sessions cannot be reinitialised in-process.
     */
    override val pageState: Flow<BrowserTab> = tabManager.activeGeckoSession
        .flatMapLatest { session ->
            if (session == null) {
                canGoBack = false
                kotlinx.coroutines.flow.emptyFlow()
            } else {
                observeActiveSession(observerOf(session))
            }
        }
        .shareIn(engineScope, SharingStarted.Eagerly, replay = 1)

    /**
     * Backing store for [contextMenuTarget]. Set to a [ContextMenuTarget] when the user
     * long-presses a link, image, or image-inside-link. Reset to `null` by
     * [clearContextMenuTarget] after the menu action is handled or dismissed.
     *
     * Mutated only on the main thread (all GeckoSession delegate callbacks fire there),
     * so no additional synchronisation is needed.
     */
    private val _contextMenuTarget = MutableStateFlow<ContextMenuTarget?>(null)

    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = _contextMenuTarget.asStateFlow()

    override fun clearContextMenuTarget() {
        _contextMenuTarget.value = null
    }

    private val _isFullScreen = MutableStateFlow(false)

    override val isFullScreen: StateFlow<Boolean> = _isFullScreen.asStateFlow()

    /**
     * Reflects Gecko's dynamic-toolbar visibility requests for the active page.
     *
     * `true` means browser chrome should be fully expanded; `false` means it may collapse
     * to maximise page space while scrolling.
     */
    private val _isDynamicToolbarVisible = MutableStateFlow(true)

    override val isDynamicToolbarVisible: StateFlow<Boolean> =
        _isDynamicToolbarVisible.asStateFlow()

    override fun exitFullScreen() {
        tabManager.activeGeckoSession.value?.exitFullScreen()
    }

    /**
     * Whether sensitive device-capability requests may reach the user as a prompt.
     *
     * Covers geolocation, desktop notifications, XR, local device/network access, and
     * third-party storage access. Read by each session's permission delegate, so a protection-level change applies to already-open
     * sessions without rebuilding delegates.
     */
    @Volatile private var devicePermissionsAllowed: Boolean = true

    // ── Content-process recovery ──────────────────────────────────────────────

    private val promptDelegate = GeckoPromptDelegate(promptQueue)
    private val crashPolicy = TabCrashPolicy()

    private val _reopenedSessions = MutableSharedFlow<GeckoSession>(extraBufferCapacity = 1)

    /**
     * Sessions reopened after losing their content process. A view that was already showing one
     * must attach it again, because a reopened session has no drawing surface of its own.
     */
    val reopenedSessions: SharedFlow<GeckoSession> = _reopenedSessions.asSharedFlow()

    /** Observer of the visible tab; set only while [pageState] follows it. */
    private var activeObserver: SessionObserver? = null

    private var isHostVisible: Boolean = false
    private var isClosing: Boolean = false

    /**
     * Reports whether the browser is on screen, so a page killed in the background is reloaded
     * only once the user returns. Must be called on the main thread.
     *
     * @param isVisible `true` while the host activity is started.
     */
    fun setHostVisible(isVisible: Boolean) {
        isHostVisible = isVisible
        if (isVisible) activeObserver?.recoverIfLost()
    }

    // ── Privacy extension state ───────────────────────────────────────────────

    init {
        tabManager.onSessionRegistered = { tabId, session -> SessionObserver(tabId, session).attach() }
        tabManager.onOpenerClosed = { session -> observerOf(session).refreshCanGoBack() }
        cookieConsentController.addMessageListener { payload ->
            if (payload.optString("type") == "content-blocker/blocked") {
                adblockEngine.recordBlocked(payload.optInt("count"))
            }
        }
    }

    // ── BrowserEngine ─────────────────────────────────────────────────────────

    /**
     * Creates and opens a new [GeckoSession] configured for maximum privacy and registers
     * it with [TabManagerImpl] as the first tab.
     *
     * Settings applied:
     * - `usePrivateMode = true` — Gecko discards all session data on close.
     * - `useTrackingProtection = true` — session-level tracker blocking.
     * - No user-agent override — Gecko reports an identity consistent with its actual engine.
     *
     * Calling [initialize] more than once is a no-op while a session is active.
     * Must be called on the main thread.
     */
    override fun initialize() {
        if (tabManager.activeGeckoSession.value != null) return

        val runtime = requireRuntime()
        cookieConsentController.initialize()
        installPopupBlockingGuards(runtime)
        canGoBack = false

        val session = GeckoSession(buildSessionSettings())
        session.open(runtime)
        redirectBlocker.registerSession(session)

        // Register the session with TabManagerImpl so that it becomes the active session
        // and drives the GeckoView widget.  With Dispatchers.Main.immediate the launch
        // block executes inline (same call stack), so activeGeckoSession.value is set
        // before this function returns.
        tabManager.registerInitialSession(tabId, session)
    }

    /**
     * Navigates the session to [url].
     *
     * @param url Absolute URL including scheme (e.g. `https://example.com`).
     *            The runtime is constructed with Gecko's strict HTTPS-only mode, so plain HTTP
     *            loads are upgraded or rejected by Gecko without a persistent bypass.
     */
    override fun navigate(url: String) {
        tabManager.activeGeckoSession.value?.loadUri(url)
    }

    /**
     * Navigates one step backward in the session's in-memory history. On the first page of a tab
     * that another page opened, closes the tab and returns to that page.
     * No-op if the session is not initialised or [BrowserTab.canGoBack] is `false`.
     */
    override fun goBack() {
        tabManager.activeGeckoSession.value?.let(::observerOf)?.goBack()
    }

    /**
     * Navigates one step forward in the session's in-memory history.
     * No-op if the session is not initialised or [BrowserTab.canGoForward] is `false`.
     */
    override fun goForward() {
        tabManager.activeGeckoSession.value?.goForward(false)
    }

    /** Reloads the currently loaded page. No-op if the session is not initialised. */
    override fun reload() {
        tabManager.activeGeckoSession.value?.reload()
    }

    /** Cancels the in-flight page load. No-op if the session is not initialised. */
    override fun stopLoading() {
        tabManager.activeGeckoSession.value?.stop()
    }

    /**
     * Closes every [GeckoSession] and releases all tab-owned in-memory resources.
     *
     * After this call:
     * - [currentSession] returns `null`.
     * - [pageState] emits nothing until a new [initialize] call.
     * - No replacement tab is created.
     *
     * Gecko storage clearing, runtime shutdown, and filesystem cleanup are separate awaited
     * coordinator steps so a failure in one cannot skip the others.
     */
    override suspend fun closeSessions() {
        isClosing = true
        canGoBack = false
        _contextMenuTarget.value = null
        searchedSession = null
        promptQueue.dismissAll()
        val redirectFailure = runCatching { redirectBlocker.clearAllSessions() }.exceptionOrNull()
        val sessionFailure = runCatching { tabManager.destroySessions() }.exceptionOrNull()
        redirectFailure?.let { throw it }
        sessionFailure?.let { throw it }
    }

    /**
     * Clears what Gecko stored and the addresses of closed tabs. Every change of the protection
     * level goes through here.
     */
    override suspend fun clearBrowsingData() {
        tabManager.forgetClosedTabs()
        val runtime = runtimeInstance ?: return
        withTimeoutOrNull(TEARDOWN_TIMEOUT_MILLIS) {
            runtime.storageController
                .clearData(StorageController.ClearFlags.ALL)
                .awaitCompletion()
        } ?: error("Gecko did not confirm the storage clear in time")
    }

    /**
     * Stops Gecko and waits for its `onShutdown` callback, which fires only after Gecko's main
     * loop has returned and its storage threads have been joined.
     */
    override suspend fun shutdown() {
        val runtime = runtimeInstance ?: return
        val exited = CompletableDeferred<Unit>()
        runtime.delegate = GeckoRuntime.Delegate { exited.complete(Unit) }
        runtime.shutdown()
        withTimeoutOrNull(TEARDOWN_TIMEOUT_MILLIS) { exited.await() }
            ?: error("Gecko did not confirm its shutdown in time")
    }

    // ── Page tools ────────────────────────────────────────────────────────────

    /** The session with the highlights of the last search. */
    private var searchedSession: GeckoSession? = null

    override suspend fun findInPage(query: String, backwards: Boolean): FindInPageResult? {
        val session = tabManager.activeGeckoSession.value?.takeIf { it.isOpen } ?: return null
        if (searchedSession !== session) clearFindInPage()
        searchedSession = session
        session.finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
        val direction = if (backwards) {
            GeckoSession.FINDER_FIND_BACKWARDS
        } else {
            GeckoSession.FINDER_FIND_FORWARD
        }
        val result = session.finder.find(query, direction).awaitValue() ?: return null
        return if (result.found) {
            // Gecko stops counting at a limit and then reports -1.
            FindInPageResult(result.current, result.total.takeIf { it >= 0 })
        } else {
            FindInPageResult(currentMatch = 0, matchCount = 0)
        }
    }

    override fun clearFindInPage() {
        searchedSession?.takeIf { it.isOpen }?.finder?.clear()
        searchedSession = null
    }

    /**
     * Changes the User-Agent and the width sites lay out for. Fingerprinting protection is a
     * runtime setting and stays as the level has it.
     */
    override fun setDesktopSite(enabled: Boolean) {
        activeObserver?.setDesktopSite(enabled)
    }

    /** Gecko scales pages as a whole and lays them out again for the width that is left. */
    override fun setTextSize(percent: Int) {
        requireRuntime().settings
            // Otherwise Gecko follows the system font size and ignores the factor.
            .setAutomaticFontSizeAdjustment(false)
            .setFontSizeFactor(percent / 100f)
    }

    // ── Farbling extension ────────────────────────────────────────────────────

    /**
     * Installs runtime-level delegates that deny attempts to spawn unsolicited browsing
     * surfaces outside the single active Gecko session.
     *
     * Service worker `openWindow()` requests are rejected outright. Popup windows created
     * through `target="_blank"` or `window.open()` are handled per-session inside
     * [SessionObserver].
     */
    private fun installPopupBlockingGuards(runtime: GeckoRuntime) {
        runtime.setServiceWorkerDelegate { GeckoResult.fromValue(null) }
    }

    // ── Cookie blocking & adblock toggle ─────────────────────────────────────

    /**
     * Applies [mode]'s cookie-blocking policy to the running GeckoView runtime.
     *
     * The change propagates to all open sessions immediately — no restart required.
     * Must be called on the main thread.
     *
     * @param mode The user-selected [CookieBlockingMode].
     */
    override fun applyCookieBlocking(mode: CookieBlockingMode) {
        requireRuntime().settings.contentBlocking.cookieBehavior = mode.geckoCookieBehavior
    }

    /**
     * Enables or disables the ad and tracker lists for subsequent requests.
     *
     * @param enabled `true` to activate blocking; `false` to let all requests through.
     */
    override fun setAdblockEnabled(enabled: Boolean) {
        adblockEngine.setEnabled(enabled)
        cookieConsentController.setAdBlockingOn(enabled)
        redirectBlocker.pushExtensionConfig()
    }

    /**
     * Applies GeckoView's built-in Safe Browsing categories without changing DNS settings.
     *
     * @param enabled `true` to block or warn on known unsafe pages; `false` to disable
     *        GeckoView Safe Browsing checks.
     */
    override fun setSafeBrowsingEnabled(enabled: Boolean) {
        val category = if (enabled) {
            ContentBlocking.SafeBrowsing.DEFAULT
        } else {
            ContentBlocking.SafeBrowsing.NONE
        }
        requireRuntime().settings.contentBlocking.setSafeBrowsing(category)
    }

    /**
     * Applies every level-controlled runtime setting in [policy] to the live Gecko runtime.
     *
     * Order matters: typed runtime settings are applied first because they are synchronous and
     * cannot fail, then the pref batch, then the per-session settings.
     *
     * Engine invariants that no level may weaken — private mode, STRICT anti-tracking, HTTPS-only,
     * disabled disk cache, in-memory media cache — are set at runtime creation and deliberately
     * not touched here. Site storage (IndexedDB, Cache Storage, localStorage, service workers)
     * stays on at every level: in private mode Gecko encrypts what it writes to disk with keys
     * held only in RAM.
     *
     * @param policy The resolved protection policy to enforce.
     */
    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) {
        runCatching { applyProtectionPolicyInternal(policy) }
            .onFailure { throwable ->
                // Only the level name and exception class are logged. Without this, a failed
                // level change surfaced as an opaque "previous level is still active" with no
                // way to tell which step the engine rejected.
                Log.e(
                    LOG_TAG,
                    "Protection policy ${policy.level.name} rejected " +
                            "(${throwable.javaClass.simpleName})",
                )
                throw throwable
            }
    }

    private suspend fun applyProtectionPolicyInternal(policy: ProtectionPolicy) {
        val runtime = requireRuntime()
        val settings = runtime.settings

        settings.javaScriptEnabled = policy.javaScriptEnabled
        settings.contentBlocking.cookieBehavior = policy.cookieBlockingMode.geckoCookieBehavior
        setSafeBrowsingEnabled(policy.safeBrowsingEnabled)

        when (policy.fingerprintingProtectionMode) {
            FingerprintingProtectionMode.BASELINE -> {
                settings.setBaselineFingerprintingProtection(true)
                settings.setFingerprintingProtectionPrivateBrowsing(false)
            }

            FingerprintingProtectionMode.FULL -> {
                settings.setBaselineFingerprintingProtection(true)
                settings.setFingerprintingProtectionPrivateBrowsing(true)
            }
        }

        devicePermissionsAllowed = policy.devicePermissionsAllowed

        val prefsAccepted = geckoPreferenceWriter.applyBooleanPreferences(
            mapOf(
                PREF_WEBGL_DISABLED to !policy.webGlEnabled,
                PREF_WEBRTC_PEER_CONNECTION to policy.webRtcEnabled,
                PREF_WEBRTC_DEVICE_ENUMERATION to policy.webRtcEnabled,
                PREF_WEB_AUDIO to policy.webAudioEnabled,
            )
        )

        // These prefs are the only mechanism that disables WebGL, WebRTC, and Web Audio. If the
        // batch was rejected, a level that promises them off is not actually in force, so the
        // transition must fail loudly instead of leaving the user on an over-stated posture.
        // A level that disables nothing is unaffected: Gecko's defaults already match it.
        val requiresApiRestrictions =
            !policy.webGlEnabled || !policy.webRtcEnabled || !policy.webAudioEnabled
        check(prefsAccepted || !requiresApiRestrictions) {
            "Gecko rejected the preference batch required by the ${policy.level.name} level"
        }

        tabManager.applySessionJavaScriptPolicy(policy.javaScriptEnabled)
        tabManager.applyTabCapacityPolicy(
            maxTabs = policy.maxTabs,
            thumbnailsEnabled = policy.thumbnailsEnabled,
            closedTabMemoryEnabled = policy.closedTabMemoryEnabled,
        )

        setAdblockEnabled(policy.adblockEnabled)
    }

    /**
     * Reloads every open session so preference changes reach already-rendered documents.
     */
    override fun reloadActiveSessions() {
        tabManager.reloadAllSessions()
    }

    /**
     * Offers the top-chrome height to the built-in WebExtension; not delivered at present, see
     * [CookieConsentController]. The extension would inset page content
     * below the collapsing toolbar so it does not overlap web content.
     *
     * The value is stored in the extension's `browser.storage.session` and read by the
     * `viewport-inset` content script at `document_start` on every page.
     *
     * @param devicePx Top-chrome height in device pixels (0 clears the inset).
     */
    override fun setTopContentInset(devicePx: Int) {
        cookieConsentController.pushExtensionMessage(
            JSONObject().apply {
                put("type", "viewport-inset")
                put("topDevicePx", devicePx)
            },
        )
    }

    // ── Page-state flow ───────────────────────────────────────────────────────

    /** Follows [observer] while its tab is the visible one. */
    private fun observeActiveSession(observer: SessionObserver): Flow<BrowserTab> = callbackFlow {
        activeObserver = observer
        observer.show { state -> trySend(state) }
        awaitClose {
            observer.hide()
            activeObserver = null
        }
    }

    private fun observerOf(session: GeckoSession): SessionObserver =
        checkNotNull(session.progressDelegate as? SessionObserver) { "Session without an observer" }

    /** Answers permission requests of the visible tab. */
    private val permissionDelegate = object : GeckoSession.PermissionDelegate {
        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission,
        ): GeckoResult<Int>? {
            val denied = perm.isPersistentStoragePermission() ||
                    (!devicePermissionsAllowed && perm.isSensitivePermission())
            return if (denied) {
                GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            } else {
                GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT)
            }
        }

        override fun onMediaPermissionRequest(
            session: GeckoSession,
            uri: String,
            video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            callback: GeckoSession.PermissionDelegate.MediaCallback,
        ) {
            // Engine invariant, not a level choice: the app declares neither CAMERA nor
            // RECORD_AUDIO, so capture can never succeed. Rejecting explicitly keeps the
            // guarantee in application code instead of relying on a GeckoView default.
            callback.reject()
        }
    }

    /**
     * Keeps the true state of one session, from its creation until it is closed.
     *
     * It stays attached while the tab is hidden. Setting a progress delegate again makes GeckoView
     * report a load of `about:blank` that never happened, which would replace the address, title and
     * history state of the page. Being attached also keeps a tab current when its page goes on
     * loading in the background.
     *
     * Everything the user can see or answer (menus, prompts, full screen, new tabs) is limited to
     * the visible tab. All calls happen on the main thread.
     */
    private inner class SessionObserver(
        private val tabId: UUID,
        private val session: GeckoSession,
    ) : GeckoSession.NavigationDelegate, GeckoSession.ProgressDelegate, GeckoSession.ContentDelegate {
        private var tab = BrowserTab(
            id = tabId,
            url = "",
            title = "",
            isLoading = false,
            progress = 0,
            canGoBack = false,
            canGoForward = false,
        )

        /** Receives the state while the tab is visible. */
        private var onState: ((BrowserTab) -> Unit)? = null

        private val isActive: Boolean get() = onState != null

        /** Whether the history of the session has a page before this one. */
        private var hasPreviousPage = false

        /** The content process is gone and the session was not reopened yet. */
        private var isLost = false

        /**
         * A reopened session first reports the blank document it starts with. That report is left
         * out while the lost page is being loaded again, so the tab does not flash as a new one.
         */
        private var isAwaitingRestoredPage = false

        /** The page on screen while the next one is loading and has not taken its place yet. */
        private var pageBeforeLoad: BrowserTab? = null

        /**
         * A load was refused or given up. Gecko still reports its start and end, maybe after the
         * request for another one, so this holds until a load ends.
         */
        private var isLoadDropped = false

        fun attach() {
            redirectBlocker.registerSession(session)
            session.navigationDelegate = this
            session.progressDelegate = this
            session.contentDelegate = this
        }

        fun show(onState: (BrowserTab) -> Unit) {
            this.onState = onState
            session.promptDelegate = promptDelegate
            session.permissionDelegate = permissionDelegate
            refreshCanGoBack()
            recoverIfLost()
        }

        fun goBack() {
            if (hasPreviousPage) {
                // `true` skips the pages the user never touched: one that forwards by itself would
                // send the user straight back here. hasPreviousPage counts the same way.
                session.goBack(true)
            } else if (tab.isLoading && !pageBeforeLoad?.url.isNullOrEmpty()) {
                // The next page has not replaced the first one yet: Back only gives it up.
                isLoadDropped = true
                session.stop()
            } else {
                tabManager.returnToOpener(tabId)
            }
        }

        /** Reports the state again, with what is behind the page now. */
        fun refreshCanGoBack() {
            val canGoBack = hasPreviousPage || tabManager.hasOpener(tabId)
            if (isActive) this@GeckoViewBrowserEngine.canGoBack = canGoBack
            update(tab.copy(canGoBack = canGoBack))
        }

        fun setDesktopSite(enabled: Boolean) {
            if (tab.isDesktopSite == enabled) return
            session.settings.userAgentMode = if (enabled) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            session.settings.viewportMode = if (enabled) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            update(tab.copy(isDesktopSite = enabled))
            if (tab.url.isNotEmpty()) session.reload()
        }

        fun hide() {
            onState = null
            session.promptDelegate = null
            session.permissionDelegate = null
            resetPageOverlays()
        }

        private fun resetPageOverlays() {
            promptQueue.dismissAll()
            _contextMenuTarget.value = null
            _isFullScreen.value = false
            _isDynamicToolbarVisible.value = true
        }

        private fun update(state: BrowserTab) {
            tab = state
            onState?.invoke(state) ?: tabManager.updateTab(state)
        }

        // ── Content process ──────────────────────────────────────────────────

        /** Reopens a lost session and loads its page again, once the user can see the tab. */
        fun recoverIfLost() {
            if (!isLost || !isActive || !isHostVisible || isClosing) return
            isLost = false
            session.open(requireRuntime())
            session.setActive(true)
            _reopenedSessions.tryEmit(session)
            // A page that keeps crashing is left on a blank tab instead of being loaded again.
            if (tab.url.isNotEmpty() && crashPolicy.tryReload(tabId, SystemClock.elapsedRealtime())) {
                isAwaitingRestoredPage = true
                update(tab.copy(isLoading = true, progress = 0))
                session.loadUri(tab.url)
            } else {
                update(tab.copy(url = "", title = ""))
            }
        }

        private fun onContentProcessLost() {
            isLost = true
            isAwaitingRestoredPage = false
            pageBeforeLoad = null
            isLoadDropped = false
            hasPreviousPage = false
            if (isActive) resetPageOverlays()
            update(tab.copy(isLoading = false, canGoForward = false))
            refreshCanGoBack()
            recoverIfLost()
        }

        override fun onCrash(session: GeckoSession) = onContentProcessLost()

        override fun onKill(session: GeckoSession) = onContentProcessLost()

        // ── Navigation ───────────────────────────────────────────────────────

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny>? {
            val isRefused = redirectBlocker.shouldDenyLoadRequest(session, request)
            if (isRefused && request.target != GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                isLoadDropped = true
            }
            return if (isRefused) {
                GeckoResult.fromValue(AllowOrDeny.DENY)
            } else {
                null
            }
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
            if (!isActive) return null
            val permission = redirectBlocker.takePopupPermission(session, uri) ?: return null
            if (tabManager.isSingleTab) {
                // The link still works, in this tab. Other schemes are dropped: loading them
                // from here would give a page-supplied address the app's own privileges.
                if (uri.startsWith("https://") || uri.startsWith("http://")) {
                    session.loadUri(uri)
                }
                return null
            }

            val popupSession = GeckoSession(buildSessionSettings())
            val popupTabId = UUID.randomUUID()
            redirectBlocker.registerSession(popupSession)
            redirectBlocker.beginPopupObservation(
                session = popupSession,
                initialUrl = uri,
                permission = permission,
                onViolation = { tabManager.discardTab(popupTabId) },
            )
            tabManager.registerPopupSession(popupTabId, popupSession, openerId = tabId)
            return GeckoResult.fromValue(popupSession)
        }

        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            if (isAwaitingRestoredPage && url == PlaceholderUrl) return
            pageBeforeLoad = null
            update(tab.movedTo(url))
            redirectBlocker.onLocationCommitted(session, url, hasUserGesture)
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            hasPreviousPage = canGoBack
            refreshCanGoBack()
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            update(tab.copy(canGoForward = canGoForward))
        }

        // ── Progress ─────────────────────────────────────────────────────────

        override fun onPageStart(session: GeckoSession, url: String) {
            if (isAwaitingRestoredPage && url == PlaceholderUrl) return
            isAwaitingRestoredPage = false
            if (pageBeforeLoad == null) pageBeforeLoad = tab
            val next = tab.movedTo(url)
            // The title of the page before must not stand for this one until its own arrives.
            val isSamePage = next.url.substringBefore('#') == tab.url.substringBefore('#')
            update(
                next.copy(
                    title = if (isSamePage) next.title else "",
                    isLoading = true,
                    progress = 0,
                ),
            )
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            update(tab.copy(progress = progress))
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            if (isAwaitingRestoredPage) {
                isAwaitingRestoredPage = false
                return
            }
            // After a dropped load the page before it is still there, with its address and title.
            val page = pageBeforeLoad?.takeIf { isLoadDropped } ?: tab
            pageBeforeLoad = null
            isLoadDropped = false
            update(
                tab.copy(
                    url = page.url,
                    title = page.title,
                    isHome = page.isHome,
                    isLoading = false,
                    progress = 100,
                ),
            )
        }

        // ── Content ──────────────────────────────────────────────────────────

        override fun onTitleChange(session: GeckoSession, title: String?) {
            update(tab.copy(title = if (tab.isHome) "" else title.orEmpty()))
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            if (isActive) _isFullScreen.value = fullScreen
        }

        override fun onShowDynamicToolbar(session: GeckoSession) {
            if (isActive) _isDynamicToolbarVisible.value = true
        }

        override fun onHideDynamicToolbar(session: GeckoSession) {
            if (isActive) _isDynamicToolbarVisible.value = false
        }

        override fun onContextMenu(
            session: GeckoSession,
            screenX: Int,
            screenY: Int,
            element: GeckoSession.ContentDelegate.ContextElement,
        ) {
            if (!isActive) return
            val linkUri = element.linkUri
            val target: ContextMenuTarget? = when {
                element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
                        && linkUri != null ->
                    ContextMenuTarget.LinkAndImage(
                        linkUrl = linkUri,
                        imageUrl = element.srcUri.orEmpty(),
                    )
                element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE ->
                    ContextMenuTarget.Image(element.srcUri.orEmpty())
                element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_NONE ->
                    ContextMenuTarget.Link(element.linkUri.orEmpty())
                else -> null
            }
            if (target != null) {
                _contextMenuTarget.value = target
            }
        }
    }

    private fun buildSessionSettings(): GeckoSessionSettings {
        return GeckoSessionSettings.Builder()
            .usePrivateMode(true)
            .useTrackingProtection(true)
            .build()
    }

    /**
     * Requests to exempt a site's storage from eviction. Always denied silently: nothing outlives
     * the session here, and ordinary private-mode storage works without the permission.
     */
    private fun GeckoSession.PermissionDelegate.ContentPermission.isPersistentStoragePermission(): Boolean =
        permission == GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE

    /**
     * Device-capability and cross-site storage permissions that hardened levels deny without
     * prompting, so a page cannot surface a dialog the user might accept by reflex.
     */
    private fun GeckoSession.PermissionDelegate.ContentPermission.isSensitivePermission(): Boolean =
        permission == GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS ||
                permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION ||
                permission == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION ||
                permission == GeckoSession.PermissionDelegate.PERMISSION_XR ||
                permission == GeckoSession.PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS ||
                permission == GeckoSession.PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS

    private fun String?.normalizeSessionUrl(): String =
        this
            ?.takeUnless { it == PlaceholderUrl || it == BrowserTab.HOME_URL }
            .orEmpty()

    private fun BrowserTab.movedTo(url: String?): BrowserTab {
        val isHome = url == BrowserTab.HOME_URL
        return copy(
            url = url.normalizeSessionUrl(),
            title = if (isHome) "" else title,
            isHome = isHome,
        )
    }

    private fun requireRuntime(): GeckoRuntime = runtimeInstance
        ?: geckoRuntimeProvider.get().also { runtime -> runtimeInstance = runtime }

    private suspend fun GeckoResult<*>.awaitCompletion() {
        awaitValue()
    }

    private suspend fun <T> GeckoResult<T>.awaitValue(): T? =
        suspendCancellableCoroutine { continuation ->
            accept(
                { value ->
                    if (continuation.isActive) {
                        continuation.resume(value)
                    }
                },
                { throwable ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            throwable ?: IllegalStateException("Gecko operation failed")
                        )
                    }
                },
            )
            continuation.invokeOnCancellation { cancel() }
        }
}
