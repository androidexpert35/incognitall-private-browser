package com.tony.incognitall.domain.model

/**
 * Outcome of a blocklist update operation.
 *
 * Returned by [com.tony.incognitall.domain.repository.BlocklistRepository.downloadAndSave]
 * and [com.tony.incognitall.domain.repository.BlocklistRepository.checkForUpdates].
 */
sealed class BlocklistUpdateResult {

    /**
     * At least one list was downloaded and saved successfully.
     *
     * @property lists Metadata snapshots for every list that was checked
     *           (including lists that were already up to date).
     */
    data class Updated(val lists: List<BlocklistMeta>) : BlocklistUpdateResult()

    /** All lists are already at their latest known version — no download performed. */
    data object AlreadyUpToDate : BlocklistUpdateResult()

    /**
     * The update could not be completed due to a network or I/O error.
     *
     * @property reason Failure category that presentation can map to localized copy.
     */
    data class Failed(val reason: BlocklistFailureReason) : BlocklistUpdateResult()
}
