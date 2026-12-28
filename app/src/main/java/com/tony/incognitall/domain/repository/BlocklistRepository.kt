package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.model.BlocklistUpdateResult
import kotlinx.coroutines.flow.Flow

/**
 * Manages the lifecycle of all privacy blocklists used by the browser.
 *
 * Responsibilities:
 * - Downloading lists from their canonical URLs and persisting them encrypted on disk.
 * - Loading persisted lists into the in-memory [com.tony.incognitall.data.blocklist.AdblockEngine]
 *   and the built-in extension on every app start.
 * - Performing silent version checks and downloading newer lists in the background.
 * - Reporting metadata (version, rule count, last-updated timestamp) to the UI.
 */
interface BlocklistRepository {

    /**
     * Evaluates the persisted list files and the weekly freshness policy used during app start.
     *
     * @return [BlocklistStartupRequirement.UpToDate] when the current on-disk lists are still
     *         fresh, [BlocklistStartupRequirement.RefreshRecommended] when existing lists can be
     *         used immediately but should be refreshed, or
     *         [BlocklistStartupRequirement.RefreshRequired] when protected startup cannot proceed
     *         without downloading missing lists first.
     */
    suspend fun getStartupRefreshRequirement(): BlocklistStartupRequirement

    /**
     * Downloads every configured list from its remote URL, compares its version with the
     * stored version, and saves any newer list to encrypted disk storage.
     *
     * Also loads newly downloaded rules into the in-memory engines so that
     * [reloadRuntime] need not be called separately.
     *
     * @return [BlocklistUpdateResult.Updated] when at least one list was refreshed,
     *         [BlocklistUpdateResult.AlreadyUpToDate] when all stored versions match,
     *         [BlocklistUpdateResult.Failed] on any unrecoverable network or I/O error.
     */
    suspend fun downloadAndSave(): BlocklistUpdateResult

    /**
     * Reads all encrypted list files from disk and loads their rules into the
     * in-memory [com.tony.incognitall.data.blocklist.AdblockEngine] and the built-in extension.
     *
     * If any list file is absent [downloadAndSave] is called first to obtain the missing
     * file before continuing.
     *
     * @return Merged list of all rule strings (network + cosmetic) for diagnostic purposes.
     */
    suspend fun loadFromDisk(): List<String>

    /**
     * Performs a lightweight version check — fetches only the first 500 bytes of each
     * list using an HTTP Range request — and downloads any list whose stored version is
     * outdated.
     *
     * When all managed list files already exist on internal storage, implementations may
     * skip the network work while the last successful remote sync is still inside the
     * configured freshness window.
     *
     * @return [BlocklistUpdateResult.Updated] when any list was refreshed,
     *         [BlocklistUpdateResult.AlreadyUpToDate] when all are current,
     *         [BlocklistUpdateResult.Failed] on network error.
     */
    suspend fun checkForUpdates(): BlocklistUpdateResult

    /**
     * Refreshes startup blocklists while emitting user-facing progress updates.
     *
     * Used by the browser startup overlay instead of WorkManager so the caller can render a
     * determinate progress bar and cancel the operation when cached lists already exist.
     */
    fun refreshForStartup(): Flow<BlocklistRefreshState>

    /**
     * Reloads all encrypted list files from disk into the in-memory engines without
     * requiring an app restart or re-download.
     *
     * Runs on [kotlinx.coroutines.Dispatchers.IO]; the caller need not switch dispatchers.
     * The rule-set swap inside each engine is atomic.
     */
    fun reloadRuntime()

    /**
     * @return `true` when all managed lists have been loaded into the in-memory engines
     *         during the current process lifetime.
     */
    fun isReady(): Boolean

    /**
     * Returns a cached snapshot of each list's metadata (version, rule count,
     * last-updated timestamp). The cache is refreshed after every [downloadAndSave]
     * or [loadFromDisk] call.
     *
     * Non-suspending so callers can read the current value without a coroutine.
     */
    fun getMetadata(): List<BlocklistMeta>

    /**
     * Emits the current metadata immediately upon subscription and re-emits every time
     * [downloadAndSave] or [loadFromDisk] updates the cache, so observers always reflect
     * the true loaded state without polling.
     */
    fun observeMetadata(): Flow<List<BlocklistMeta>>
}
