package com.tony.incognitall.domain.model

/**
 * Snapshot of a single managed blocklist's on-disk and in-memory state.
 *
 * @property key Stable identifier used as the storage key (for example `"easylist"`).
 * @property lastUpdated Epoch-millisecond timestamp of the last successful download.
 *           Zero when the list has never been downloaded.
 * @property version Version string parsed from the list header (for example `"202405140812"`).
 *           Set to the download timestamp as a fallback when the header is absent.
 * @property ruleCount Total number of network and cosmetic rules loaded from this list.
 * @property isLoaded `true` when the rules have been loaded into the in-memory engines
 *           for the current process lifetime.
 */
data class BlocklistMeta(
    val key: String,
    val lastUpdated: Long,
    val version: String,
    val ruleCount: Int,
    val isLoaded: Boolean,
)
