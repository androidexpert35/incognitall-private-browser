package com.tony.incognitall.data.blocklist

import java.util.concurrent.TimeUnit

/**
 * Encapsulates the cadence used to refresh persisted blocklists from the network.
 *
 * The app keeps loading the on-disk rule files into memory on every launch, but it should
 * contact the network only when the local files are missing or the last successful remote
 * sync is at least one week old.
 */
internal object BlocklistSyncPolicy {

    internal val syncIntervalMillis: Long = TimeUnit.DAYS.toMillis(7)

    /**
     * @param lastSuccessfulSyncAt Epoch-millisecond timestamp of the last completed remote
     *        sync cycle. Zero means the app has never completed one.
     * @param hasPersistedLists `true` when every managed list file exists on internal storage.
     * @param nowMillis Current epoch-millisecond timestamp.
     * @return `true` when the repository should contact the network for a refresh cycle.
     */
    internal fun shouldSync(
        lastSuccessfulSyncAt: Long,
        hasPersistedLists: Boolean,
        nowMillis: Long,
    ): Boolean {
        if (!hasPersistedLists) return true
        if (lastSuccessfulSyncAt <= 0L) return true
        return nowMillis - lastSuccessfulSyncAt >= syncIntervalMillis
    }
}
