package com.tony.incognitall.domain.model

/**
 * Reports the observable state of a startup blocklist refresh sequence.
 */
sealed interface BlocklistRefreshState {

    /**
     * The app is deciding whether a remote refresh is needed and preparing the sequence.
     */
    data object Checking : BlocklistRefreshState

    /**
     * A remote list download is currently in progress.
     *
     * @property listKey Stable key of the list currently being refreshed.
     * @property currentListIndex One-based position of the active list in the refresh cycle.
     * @property totalLists Total number of managed lists in the cycle.
     * @property progressPercent Approximate whole-sequence completion percentage in `0..100`.
     */
    data class Downloading(
        val listKey: String,
        val currentListIndex: Int,
        val totalLists: Int,
        val progressPercent: Int,
    ) : BlocklistRefreshState

    /**
     * Downloaded files are being loaded into the in-memory rule engines.
     *
     * @property progressPercent Approximate whole-sequence completion percentage in `0..100`.
     */
    data class Applying(
        val progressPercent: Int,
    ) : BlocklistRefreshState

    /**
     * The refresh finished successfully.
     *
     * @property result Final repository outcome after the refresh completed.
     */
    data class Completed(
        val result: BlocklistUpdateResult,
    ) : BlocklistRefreshState

    /**
     * The refresh failed due to network or storage issues.
     *
     * @property reason Failure category that presentation can map to localized copy.
     */
    data class Failed(
        val reason: BlocklistFailureReason,
    ) : BlocklistRefreshState
}
