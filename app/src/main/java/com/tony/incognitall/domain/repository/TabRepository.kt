package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.TabEvent
import com.tony.incognitall.domain.model.TabManagerState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * Manages the full lifecycle of browser tabs and exposes reactive tab state.
 *
 * All state is held in memory only — nothing is persisted to disk, satisfying the
 * incognito-first privacy guarantee.
 *
 * **Invariants:**
 * - A minimum of 1 tab is always present. Closing the last open tab silently opens a new
 *   blank tab rather than leaving the collection empty.
 * - A maximum of [TabManagerState.MAX_TABS] (15) tabs may be open simultaneously.
 *   Callers must check [TabManagerState.tabCount] before invoking [addTab] if they want
 *   to surface a capacity error to the user; implementations are not required to throw.
 *
 * All mutating functions operate synchronously on the in-memory state. Callers on a
 * background thread must ensure thread safety at the call site, or rely on an
 * implementation that serialises mutations internally.
 *
 */
interface TabRepository {

    /**
     * Hot stream of one-shot events that cannot be expressed through [getState].
     *
     * Subscribe in the ViewModel and forward to the UI via a one-shot effect channel.
     * Uses a small buffer so emissions are never dropped when there is no active collector.
     */
    val tabEvents: SharedFlow<TabEvent>

    /**
     * Hot stream of the current tab manager state.
     *
     * Emits a new [TabManagerState] snapshot on every mutation (add, close, switch, update).
     * Collect with `collectAsStateWithLifecycle` in the presentation layer.
     */
    fun getState(): StateFlow<TabManagerState>

    /**
     * Opens a new blank tab and makes it the active tab.
     *
     * If [TabManagerState.MAX_TABS] tabs are already open, implementations may either
     * ignore the call or replace the oldest background tab — document the chosen policy.
     *
     * @return The [UUID] assigned to the newly created tab.
     */
    fun addTab(): UUID

    /**
     * Closes the tab identified by [id].
     *
     * If [id] is the last remaining tab, a new blank tab is opened instead so the
     * minimum-1-tab invariant is preserved. If [id] is the active tab, the implementation
     * must activate an adjacent tab automatically.
     *
     * @param id ID of the tab to close. No-op if no tab with this ID exists.
     */
    fun closeTab(id: UUID)

    /**
     * Opens the page of the tab that was closed last in a new tab, and forgets it.
     *
     * No-op when no closed tab is remembered or the tab limit is reached. Closed tabs are
     * remembered in memory only, and forgotten by [closeAllTabs], by every wipe and by every change
     * of the protection level.
     */
    fun reopenClosedTab()

    /**
     * Makes the tab identified by [id] the active (foreground) tab.
     *
     * @param id ID of the tab to bring to the foreground. No-op if already active or not found.
     */
    fun switchToTab(id: UUID)

    /**
     * Replaces the stored [BrowserTab] snapshot for the tab matching [tab].id.
     *
     * Used by the browser engine to push navigation and loading-state changes into the
     * tab manager without exposing WebView types past the Data layer.
     *
     * @param tab Updated snapshot. No-op if no tab with [tab].id exists.
     */
    fun updateTab(tab: BrowserTab)

    /**
     * Stores a PNG-encoded thumbnail for the tab identified by [id].
     *
     * Called by the Data layer after the browser engine captures a page snapshot (e.g., on
     * tab switch or backgrounding). The Data layer is responsible for encoding `Bitmap →
     * ByteArray` before calling this function. The new bytes replace any previously stored
     * thumbnail.
     *
     * @param id ID of the tab whose thumbnail should be updated.
     * @param pngBytes PNG-encoded page snapshot. No-op if no tab with [id] exists.
     */
    fun updateThumbnail(id: UUID, pngBytes: ByteArray)

    /**
     * Closes all open tabs and forgets the tabs closed before.
     *
     * Because at least 1 tab must always exist, this opens a single new blank tab after
     * clearing, leaving [TabManagerState.tabCount] == 1.
     */
    fun closeAllTabs()

    /**
     * The currently active tab, or `null` if no tab is focused.
     *
     * Equivalent to `getState().value.tabs.find { it.id == getState().value.activeTabId }`,
     * provided as a convenience for callers that do not need the full state stream.
     */
    val activeTab: BrowserTab?
}
