package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstracts the underlying browser engine so that domain and presentation layers
 * remain decoupled from GeckoView and other Android framework internals.
 *
 * The data-layer implementation holds Gecko sessions and wraps their delegate callbacks
 * in a `callbackFlow` (per AGENTS.md §10.4)
 * before emitting them through [pageState].
 *
 * **Context note:** the original interface specification included `initialize(context: Context)`.
 * `Context` is an Android framework type forbidden in the domain layer (AGENTS.md §1).
 * Implementations receive `Context` via constructor injection in the data layer; this
 * interface therefore exposes a no-arg `initialize()`.
 */
interface BrowserEngine {

    /**
     * Whether backward navigation is currently available for the active session.
     *
     * This is intended for system-level back handling where the host must decide
     * whether consuming the back gesture should trigger [goBack].
     */
    val canGoBack: Boolean

    /**
     * Prepares the engine for use with Gecko's native browser identity.
     *
     * Must be called before any navigation. Calling it more than once while a session is active
     * is a no-op.
     */
    fun initialize()

    /**
     * Navigates to the given absolute URL.
     *
     * @param url Absolute URL including scheme (e.g. `https://example.com`).
     */
    fun navigate(url: String)

    /**
     * Navigates one step back if [BrowserTab.canGoBack] is `true`: to the previous page of the tab
     * or, from its first page, to the tab that opened it, which closes this one.
     */
    fun goBack()

    /** Navigates one step forward in the session history if [BrowserTab.canGoForward] is `true`. */
    fun goForward()

    /** Reloads the current page. */
    fun reload()

    /** Cancels any in-flight page load. */
    fun stopLoading()

    /**
     * Closes every private Gecko session and zeroes in-memory tab thumbnails.
     *
     * The operation does not create a replacement tab and returns only after the tab
     * registry is empty.
     */
    suspend fun closeSessions()

    /**
     * Requests deletion of every Gecko storage bucket and awaits the asynchronous result.
     */
    suspend fun clearBrowsingData()

    /**
     * Shuts down the process-scoped Gecko runtime after sessions and storage are cleared.
     *
     * Returns once the engine has confirmed that it stopped, so its profile can be deleted safely.
     * The wait is bounded: an engine that never confirms fails the call instead of blocking it.
     */
    suspend fun shutdown()

    /**
     * Hot stream of the current tab's navigation and loading state.
     *
     * Emits a new [BrowserTab] snapshot whenever any field changes. Backed by a
     * `callbackFlow` in the data layer so the scope that collects this flow
     * automatically detaches Gecko delegates on cancellation.
     */
    val pageState: Flow<BrowserTab>

    /**
     * Hot stream of the element the user last long-pressed in the viewport.
     *
     * Emits a non-null [ContextMenuTarget] when GeckoView fires `onContextMenu` for a
     * link, image, or image-inside-link. Resets to `null` after [clearContextMenuTarget]
     * is called, allowing the same element to trigger the menu again on a subsequent
     * long-press.
     */
    val contextMenuTarget: StateFlow<ContextMenuTarget?>

    /**
     * `true` while the active page has entered full-screen mode (e.g. a full-screen video).
     *
     * Transitions to `false` when the page calls `document.exitFullscreen()`, when
     * [exitFullScreen] is called, or when the session is destroyed.
     */
    val isFullScreen: StateFlow<Boolean>

    /**
     * `true` when Gecko requests the browser chrome to stay fully visible.
     *
     * Emits `false` when page scrolling should collapse the dynamic toolbar area and `true`
     * when reverse scrolling or page state changes should expand it again.
     */
    val isDynamicToolbarVisible: StateFlow<Boolean>

    /**
     * Instructs the engine to leave full-screen mode programmatically.
     *
     * Use this when the system back-press should exit full-screen rather than navigate
     * back in history. Safe to call when [isFullScreen] is already `false` (no-op).
     */
    fun exitFullScreen()

    /**
     * Resets [contextMenuTarget] to `null`, signalling that the context menu has been
     * dismissed or its action has been handled.
     *
     * Call after every context-menu action (copy, save, open in new tab) and on explicit
     * dismiss so the same element can re-trigger the menu on the next long-press.
     */
    fun clearContextMenuTarget()

    /**
     * Applies [mode]'s cookie-blocking policy to the running GeckoView runtime.
     *
     * The change takes effect immediately without requiring a session restart.
     *
     * @param mode The [CookieBlockingMode] selected by the user.
     */
    fun applyCookieBlocking(mode: CookieBlockingMode)

    /**
     * Enables or disables the in-app ad-blocking engine for subsequent network requests.
     *
     * @param enabled `true` to activate blocking; `false` to let all requests through.
     */
    fun setAdblockEnabled(enabled: Boolean)

    /**
     * Enables or disables GeckoView Safe Browsing for malicious and deceptive pages.
     *
     * The change takes effect on the shared runtime immediately and must not modify the
     * user's DNS-over-HTTPS configuration.
     *
     * @param enabled `true` to enable Safe Browsing; `false` to disable it.
     */
    fun setSafeBrowsingEnabled(enabled: Boolean)

    /**
     * Applies every level-controlled runtime setting described by [policy].
     *
     * Implementations must apply the whole policy on each call — including the settings that
     * did not change — so the engine state can always be reconstructed from the active policy
     * alone. Settings the level leaves user-adjustable are carried inside [policy] as well, so
     * this is the only path that may weaken a protection.
     *
     * Must be called before the first navigation of a session, and again on every level change.
     *
     * @param policy The resolved protection policy to enforce.
     */
    suspend fun applyProtectionPolicy(policy: ProtectionPolicy)

    /**
     * Reloads every live session so newly applied preferences take effect on documents that
     * are already loaded.
     *
     * Gecko preference changes do not apply retroactively to a rendered document: a page loaded
     * while JavaScript was enabled keeps running its scripts until it is reloaded.
     */
    fun reloadActiveSessions()

    /**
     * Reports the height of the collapsing top chrome so the engine can inset page content
     * below it (preventing the toolbar from overlapping web content at the top of the page).
     *
     * The data-layer implementation delivers this to the built-in WebExtension, which applies
     * a top inset to the document. Safe to call repeatedly; the latest value wins.
     *
     * @param devicePx Top-chrome height in device pixels (0 to clear the inset).
     */
    fun setTopContentInset(devicePx: Int)
}
