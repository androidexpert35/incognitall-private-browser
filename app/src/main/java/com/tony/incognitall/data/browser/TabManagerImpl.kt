package com.tony.incognitall.data.browser

import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.TabEvent
import com.tony.incognitall.domain.model.TabManagerState
import com.tony.incognitall.domain.repository.TabRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * [TabRepository] implementation that owns one [GeckoSession] per tab and coordinates
 * session activation/deactivation when the user switches tabs.
 *
 * ## Privacy guarantees
 * Every session is opened with `usePrivateMode = true` and `useTrackingProtection = true`,
 * matching the settings in [GeckoViewBrowserEngine]. Closing a session causes Gecko to
 * discard all in-memory cookies, cache, and history for that session immediately.
 * No tab state is ever persisted to disk.
 *
 * ## Capacity
 * At most [TabManagerState.MAX_TABS] (15) sessions may coexist. Attempting to add a tab
 * beyond that limit emits [TabEvent.MaxTabsReached] and is otherwise a no-op.
 * At least 1 tab is always present: closing the last tab or calling [closeAllTabs]
 * opens a fresh blank tab before publishing the new state.
 *
 * ## Thread model
 * [GeckoSession] calls must occur on the main thread. All mutations run inside
 * [scope] (pinned to [Dispatchers.Main.immediate]) and are serialised through [mutex]
 * so that compound read-modify-write operations are always atomic.
 *
 * [MutableStateFlow.value] writes are thread-safe by themselves; the extra guard of
 * [mutex] ensures the surrounding map mutations and the state snapshot are published
 * as a single atomic unit, eliminating any window where [sessions] and [_state] could
 * be inconsistent.
 *
 * ## Thumbnail storage
 * Thumbnail bytes are held in [thumbnails] separately from [tabSnapshots] so that a
 * thumbnail update does not invalidate the full tab snapshot unnecessarily. On
 * [closeAllTabs] each byte array is zero-filled before removal to reduce the forensic
 * surface area in memory.
 *
 * @property geckoRuntimeProvider Lazy access to the process-scoped Gecko runtime.
 */
@Singleton
class TabManagerImpl @Inject constructor(
    private val geckoRuntimeProvider: Provider<GeckoRuntime>,
) : TabRepository {

    /**
     * Coroutine scope that anchors all GeckoSession work to the main thread.
     *
     * [Dispatchers.Main.immediate] means: if the calling coroutine is already on the main
     * thread, run the block inline without posting to the event queue. This avoids
     * unnecessary frame-boundary delays for internal state updates.
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * Serialises all state mutations. Every public method that reads-then-writes
     * the session/snapshot maps acquires this lock before touching shared state.
     */
    private val mutex = Mutex()

    /**
     * Ordered map of tab ID → [GeckoSession]. Insertion order defines list position
     * in [TabManagerState.tabs]; oldest tab is first.
     */
    private val sessions = LinkedHashMap<UUID, GeckoSession>()

    /**
     * Ordered map of tab ID → [BrowserTab] snapshot. Key set always mirrors [sessions].
     */
    private val tabSnapshots = LinkedHashMap<UUID, BrowserTab>()

    /**
     * PNG-encoded thumbnails keyed by tab ID. Stored separately to avoid unnecessary
     * snapshot copies on non-thumbnail updates. Zeroed in [closeAllTabs] and [destroySessions].
     */
    private val thumbnails = HashMap<UUID, ByteArray>()

    /**
     * Tab ID → ID of the tab whose page opened it. Holds only pairs of open tabs, so that going
     * back from the first page of such a tab can return to the page the user came from.
     */
    private val openers = HashMap<UUID, UUID>()

    /** Emptied by every way of ending or clearing the session. */
    private val closedTabs = ClosedTabMemory()

    /** Prevents queued tab mutations from recreating sessions after terminal teardown. */
    private var isDestroyed: Boolean = false

    /**
     * Highest number of concurrently open tabs the active protection level permits.
     *
     * Starts at the structural maximum and is narrowed by
     * [applyTabCapacityPolicy]; [com.tony.incognitall.domain.model.ProtectionLevel.MAXIMUM]
     * lowers it to a single tab.
     */
    @Volatile private var maxTabs: Int = TabManagerState.MAX_TABS

    /** `true` while the active level allows one tab, so that a page may not open another. */
    val isSingleTab: Boolean get() = maxTabs == 1

    /**
     * Whether tab screenshots may be retained. When `false`, [updateThumbnail] discards the
     * incoming bytes after zeroing them, so no page pixels linger in the heap.
     */
    @Volatile private var thumbnailsEnabled: Boolean = true

    /** JavaScript policy applied to newly created sessions; see [applySessionJavaScriptPolicy]. */
    @Volatile private var javaScriptEnabled: Boolean = true

    private val _state = MutableStateFlow(TabManagerState(tabs = emptyList(), activeTabId = null))

    /**
     * Buffered to avoid losing events emitted before a collector subscribes.
     * 8 slots are sufficient for any burst of rapid tab operations.
     */
    private val _tabEvents = MutableSharedFlow<TabEvent>(extraBufferCapacity = 8)

    override val tabEvents: SharedFlow<TabEvent> = _tabEvents.asSharedFlow()

    /**
     * The [GeckoSession] for the currently active tab. Updated synchronously in
     * [activateSessionLocked] so that callers on [Dispatchers.Main.immediate] always
     * read the correct session after [addTab] or [switchToTab] returns.
     *
     * Observed by [GeckoViewBrowserEngine] to drive the single [GeckoView] widget.
     * Null before [registerInitialSession] is called.
     */
    private val _activeGeckoSession = MutableStateFlow<GeckoSession?>(null)

    /** @see _activeGeckoSession */
    val activeGeckoSession: StateFlow<GeckoSession?> = _activeGeckoSession.asStateFlow()

    /**
     * Called with every new session before it becomes the visible one, so that the engine observes
     * it from the start and never misses or repeats a page event.
     */
    internal var onSessionRegistered: (id: UUID, session: GeckoSession) -> Unit = { _, _ -> }

    /** Called with the session of a tab that can no longer return to the tab that opened it. */
    internal var onOpenerClosed: (session: GeckoSession) -> Unit = {}

    init {
        // The initial session is created by GeckoViewBrowserEngine.initialize() via
        // registerInitialSession() after startup cleanup and privacy settings are applied.
        // No session or Gecko runtime is created here.
    }

    // ── Public API ────────────────────────────────────────────────────────────

    override fun getState(): StateFlow<TabManagerState> = _state.asStateFlow()

    override val activeTab: BrowserTab?
        get() = _state.value.run { tabs.find { it.id == activeTabId } }

    /**
     * Opens a new blank private tab and switches to it immediately.
     *
     * If [TabManagerState.MAX_TABS] tabs are already open, emits [TabEvent.MaxTabsReached]
     * and returns the ID pre-generated for the (rejected) new tab; callers must not assume
     * a tab with that ID exists in state. The active tab is unchanged on rejection.
     *
     * @return [UUID] assigned to the new tab, or a discarded UUID if capacity was reached.
     */
    override fun addTab(): UUID {
        val newId = UUID.randomUUID()
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                // Only GeckoViewBrowserEngine may create the first runtime/session after the
                // coordinator completes startup cleanup. A UI action must never bypass it.
                if (sessions.isEmpty()) return@withLock
                if (tabSnapshots.size >= maxTabs) {
                    _tabEvents.emit(TabEvent.MaxTabsReached)
                    return@withLock
                }
                openTabLocked(newId)
            }
        }
        return newId
    }

    /**
     * Closes the tab identified by [id] and its associated [GeckoSession].
     *
     * - If [id] is not found, this is a no-op.
     * - If [id] was the active tab, the adjacent previous tab becomes active (falling
     *   back to the next tab if there is no previous one).
     * - If [id] was the last tab, a new blank tab is opened first to maintain the ≥1
     *   tab invariant, and that new tab becomes active.
     *
     * The page can be opened again with [reopenClosedTab].
     */
    override fun closeTab(id: UUID) = closeTab(id, isRemembered = true)

    /** Closes a tab that the user did not ask to close, and does not remember it. */
    fun discardTab(id: UUID) = closeTab(id, isRemembered = false)

    override fun reopenClosedTab() {
        scope.launch {
            mutex.withLock {
                if (isDestroyed || sessions.isEmpty()) return@withLock
                if (tabSnapshots.size >= maxTabs) {
                    _tabEvents.emit(TabEvent.MaxTabsReached)
                    return@withLock
                }
                val address = closedTabs.takeLast() ?: return@withLock
                val id = UUID.randomUUID()
                openTabLocked(id)
                sessions[id]?.loadUri(address)
            }
        }
    }

    /** Forgets every closed tab. Returns once they are gone. */
    suspend fun forgetClosedTabs() {
        mutex.withLock {
            closedTabs.clear()
            publishStateLocked()
        }
    }

    /** Whether the tab that opened [id] is still open. Must be read on the main thread. */
    fun hasOpener(id: UUID): Boolean = id in openers

    /**
     * Closes [id] and shows the tab that opened it. The page can be opened again with
     * [reopenClosedTab]. No-op if [id] is not the visible tab or its opener is gone.
     */
    fun returnToOpener(id: UUID) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed || _state.value.activeTabId != id) return@withLock
                val openerId = openers[id] ?: return@withLock
                closedTabs.remember(tabSnapshots.getValue(id).url)
                releaseSessionLocked(id)
                activateSessionLocked(openerId)
            }
        }
    }

    private fun closeTab(id: UUID, isRemembered: Boolean) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                if (!tabSnapshots.containsKey(id)) return@withLock

                val wasActive = _state.value.activeTabId == id
                val orderedIds = tabSnapshots.keys.toList()
                val closedIndex = orderedIds.indexOf(id)
                if (isRemembered) closedTabs.remember(tabSnapshots.getValue(id).url)

                releaseSessionLocked(id)

                when {
                    tabSnapshots.isEmpty() -> {
                        // Last tab closed — open a replacement to uphold the invariant.
                        openTabLocked()
                    }
                    wasActive -> {
                        // Make the previous tab active; fall back to index 0 if closed
                        // tab was the first in the list.
                        val nextIndex = (closedIndex - 1).coerceAtLeast(0)
                        val nextId = tabSnapshots.keys.elementAt(nextIndex)
                        activateSessionLocked(nextId)
                    }
                    else -> publishStateLocked()
                }
            }
        }
    }

    /**
     * Makes [id] the foreground tab by suspending the current active session and
     * activating [id]'s session. No-op if [id] is already active or not found.
     */
    override fun switchToTab(id: UUID) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                if (!tabSnapshots.containsKey(id)) return@withLock
                if (_state.value.activeTabId == id) return@withLock
                activateSessionLocked(id)
            }
        }
    }

    /**
     * Replaces the stored [BrowserTab] snapshot for the tab identified by [tab].id.
     *
     * Called by the browser engine to push navigation and load-state changes.
     * No-op if no tab with [tab].id exists.
     */
    override fun updateTab(tab: BrowserTab) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                if (!tabSnapshots.containsKey(tab.id)) return@withLock
                // The New tab screen must not keep the picture of the page before it.
                if (tab.isHome) thumbnails.remove(tab.id)?.fill(0)
                // The engine's state has no screenshot; this class owns those.
                tabSnapshots[tab.id] = tab.copy(thumbnailBytes = thumbnails[tab.id])
                publishStateLocked()
            }
        }
    }

    /**
     * Stores PNG thumbnail bytes for [id], replacing any previously stored value.
     *
     * Also updates the [BrowserTab] snapshot so that [TabManagerState.tabs] always
     * reflects the latest thumbnail without requiring a separate [updateTab] call.
     * No-op if no tab with [id] exists.
     */
    override fun updateThumbnail(id: UUID, pngBytes: ByteArray) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                if (!thumbnailsEnabled) {
                    // A capture may already be in flight when the level changes; zero the bytes
                    // rather than simply dropping the reference to the page pixels.
                    pngBytes.fill(0)
                    return@withLock
                }
                if (!tabSnapshots.containsKey(id)) return@withLock
                if (tabSnapshots.getValue(id).isHome) {
                    pngBytes.fill(0)
                    return@withLock
                }
                thumbnails[id] = pngBytes
                tabSnapshots[id] = tabSnapshots.getValue(id).copy(thumbnailBytes = pngBytes)
                publishStateLocked()
            }
        }
    }

    /**
     * Registers the engine-created initial [GeckoSession] as the first tab.
     *
     * Called once by [GeckoViewBrowserEngine.initialize] immediately after the session is
     * opened, after the coordinator has completed mandatory startup residue cleanup.
     *
     * @param id The stable [UUID] assigned to the initial tab by the engine.
     * @param session The already-opened [GeckoSession] to register.
     */
    fun registerInitialSession(id: UUID, session: GeckoSession) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                sessions[id] = session
                onSessionRegistered(id, session)
                tabSnapshots[id] = BrowserTab(
                    id = id,
                    url = "",
                    title = "",
                    isLoading = false,
                    progress = 0,
                    canGoBack = false,
                    canGoForward = false,
                )
                activateSessionLocked(id)
            }
        }
    }

    /**
     * Registers a newly-created Gecko popup/new-tab [session] and makes it the active tab.
     *
     * The session must be a fresh instance returned from `NavigationDelegate.onNewSession`.
     *
     * @param id Stable ID to assign to the new tab.
     * @param session The unopened Gecko session Gecko will attach to the new browsing context.
     * @param openerId The tab whose page asked for the new one.
     */
    fun registerPopupSession(id: UUID, session: GeckoSession, openerId: UUID) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                if (openerId in tabSnapshots) openers[id] = openerId
                sessions[id] = session
                onSessionRegistered(id, session)
                tabSnapshots[id] = BrowserTab(
                    id = id,
                    url = "",
                    title = "",
                    isLoading = false,
                    progress = 0,
                    canGoBack = false,
                    canGoForward = false,
                )
                activateSessionLocked(id)
            }
        }
    }

    /**
     * Closes all [GeckoSession] instances and clears in-memory tab state without opening
     * a replacement tab.
     *
     * Must be called by [GeckoViewBrowserEngine.closeSessions] **before** the [GeckoRuntime] is
     * shut down so that Gecko performs an orderly session teardown. Holding [mutex] makes the
     * terminal transition wait for queued tab mutations and prevents any later mutation from
     * recreating a session.
     */
    suspend fun destroySessions() {
        mutex.withLock {
            if (isDestroyed) return@withLock
            isDestroyed = true
            closedTabs.clear()
            var closeFailed = false
            sessions.values.forEach { session ->
                runCatching { session.close() }
                    .onFailure { closeFailed = true }
            }
            sessions.clear()
            openers.clear()
            thumbnails.forEach { (_, bytes) -> bytes.fill(0) }
            thumbnails.clear()
            tabSnapshots.clear()
            _activeGeckoSession.value = null
            _state.value = TabManagerState(tabs = emptyList(), activeTabId = null)
            if (closeFailed) {
                throw IllegalStateException("One or more Gecko sessions did not close cleanly")
            }
        }
    }

    /**
     * Closes all open sessions, zero-fills every thumbnail, and opens one blank tab.
     *
     * Called by [com.tony.incognitall.domain.usecase.PanicCloseUseCase] as part of the
     * emergency privacy teardown sequence. After this call, [TabManagerState.tabCount]
     * is 1 and the single tab has no URL, title, or thumbnail.
     */
    override fun closeAllTabs() {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                closedTabs.clear()
                sessions.values.forEach { runCatching { it.close() } }
                sessions.clear()
                openers.clear()

                thumbnails.forEach { (_, bytes) -> bytes.fill(0) }
                thumbnails.clear()

                tabSnapshots.clear()
                _activeGeckoSession.value = null

                openTabLocked()
            }
        }
    }

    // ── Private helpers (all require mutex to be held by the caller) ──────────

    /**
     * Creates a fresh private [GeckoSession], registers it under [id], and immediately
     * makes it the active tab. Publishes a new state snapshot before returning.
     */
    private fun openTabLocked(id: UUID = UUID.randomUUID()) {
        val session = createPrivateSession()
        sessions[id] = session
        onSessionRegistered(id, session)

        tabSnapshots[id] = BrowserTab(
            id = id,
            url = "",
            title = "",
            isLoading = false,
            progress = 0,
            canGoBack = false,
            canGoForward = false,
        )

        activateSessionLocked(id)
    }

    /**
     * Suspends the currently active session (if any) and activates [newActiveId]'s session.
     * The state is published first: collectors of [_activeGeckoSession] run at once on the main
     * thread and must already find the new tab as the active one.
     */
    private fun activateSessionLocked(newActiveId: UUID) {
        val previousActiveId = _state.value.activeTabId
        if (previousActiveId != null && previousActiveId != newActiveId) {
            sessions[previousActiveId]?.setActive(false)
        }
        sessions[newActiveId]?.setActive(true)
        publishStateLocked(activeTabId = newActiveId)
        _activeGeckoSession.value = sessions[newActiveId]
    }

    /**
     * Closes [id]'s [GeckoSession] and removes it from [sessions], [tabSnapshots],
     * [thumbnails] and [openers]. The thumbnail bytes are zeroed before removal.
     */
    private fun releaseSessionLocked(id: UUID) {
        sessions[id]?.close()
        sessions.remove(id)
        tabSnapshots.remove(id)
        thumbnails[id]?.fill(0)
        thumbnails.remove(id)
        openers.remove(id)
        val openedTabs = openers.filterValues { it == id }.keys
        openers.keys.removeAll(openedTabs)
        openedTabs.mapNotNull(sessions::get).forEach(onOpenerClosed)
    }

    /**
     * Publishes a new [TabManagerState] snapshot derived from the current in-memory maps.
     *
     * @param activeTabId The tab to mark as active in the snapshot; defaults to the
     *        currently tracked active ID so callers that do not change the active tab
     *        need not pass this parameter.
     */
    private fun publishStateLocked(activeTabId: UUID? = _state.value.activeTabId) {
        _state.value = TabManagerState(
            tabs = tabSnapshots.values.toList(),
            activeTabId = activeTabId,
            canReopenClosedTab = !closedTabs.isEmpty,
        )
    }

    /**
     * Constructs a [GeckoSession] with the same privacy settings used by
     * [GeckoViewBrowserEngine]:
     * - `usePrivateMode = true` — Gecko discards cookies, cache, and in-memory history
     *   the instant the session is closed.
     * - `useTrackingProtection = true` — per-session tracker blocking supplements the
     *   runtime-level [org.mozilla.geckoview.ContentBlocking.Settings] from
     *   [com.tony.incognitall.di.GeckoModule].
     */
    /**
     * Applies the active protection level's tab-capacity and thumbnail rules.
     *
     * Tightening the rules acts immediately on existing state: tabs beyond [maxTabs] are closed
     * newest-first (the active tab is always kept) and every retained thumbnail is zero-filled
     * before being dropped. Relaxing the rules only raises the ceiling for future tabs.
     *
     * @param maxTabs Highest number of concurrently open tabs the level permits.
     * @param thumbnailsEnabled `false` to stop retaining tab screenshots and discard existing ones.
     * @param closedTabMemoryEnabled `false` to forget closed tabs and remember no more of them.
     */
    fun applyTabCapacityPolicy(
        maxTabs: Int,
        thumbnailsEnabled: Boolean,
        closedTabMemoryEnabled: Boolean,
    ) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                this@TabManagerImpl.maxTabs = maxTabs
                this@TabManagerImpl.thumbnailsEnabled = thumbnailsEnabled
                closedTabs.isEnabled = closedTabMemoryEnabled

                if (!thumbnailsEnabled) {
                    thumbnails.forEach { (_, bytes) -> bytes.fill(0) }
                    thumbnails.clear()
                    tabSnapshots.keys.toList().forEach { id ->
                        tabSnapshots[id] = tabSnapshots.getValue(id).copy(thumbnailBytes = null)
                    }
                }

                val activeId = _state.value.activeTabId
                while (tabSnapshots.size > maxTabs) {
                    val victim = tabSnapshots.keys.lastOrNull { it != activeId }
                        ?: tabSnapshots.keys.lastOrNull()
                        ?: break
                    releaseSessionLocked(victim)
                }

                if (tabSnapshots.isEmpty()) {
                    publishStateLocked(activeTabId = null)
                } else if (activeId != null && tabSnapshots.containsKey(activeId)) {
                    activateSessionLocked(activeId)
                } else {
                    activateSessionLocked(tabSnapshots.keys.first())
                }
            }
        }
    }

    /**
     * Applies the active protection level's JavaScript policy to every open session and to
     * sessions created afterwards.
     *
     * @param enabled `true` to let pages execute scripts.
     */
    fun applySessionJavaScriptPolicy(enabled: Boolean) {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                javaScriptEnabled = enabled
                sessions.values.forEach { session -> session.settings.allowJavascript = enabled }
            }
        }
    }

    /**
     * Reloads every open session.
     *
     * Gecko preference changes do not affect an already-rendered document, so a level change
     * must reload the pages that were loaded under the previous policy. This is the last step of a
     * level change, so it also forgets the tabs that were closed while the change was under way.
     */
    fun reloadAllSessions() {
        scope.launch {
            mutex.withLock {
                if (isDestroyed) return@withLock
                closedTabs.clear()
                publishStateLocked()
                sessions.values.forEach { session -> session.reload() }
            }
        }
    }

    private fun createPrivateSession(): GeckoSession {
        val builder = GeckoSessionSettings.Builder()
            .usePrivateMode(true)
            .useTrackingProtection(true)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .allowJavascript(javaScriptEnabled)
        val session = GeckoSession(builder.build())
        session.open(geckoRuntimeProvider.get())
        return session
    }
}
