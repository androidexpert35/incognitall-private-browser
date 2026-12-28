package com.tony.incognitall.domain.model

/**
 * Describes whether blocklists must be refreshed before the browser session starts.
 */
sealed interface BlocklistStartupRequirement {

    /**
     * Persisted lists are present and still inside the weekly freshness window.
     */
    data object UpToDate : BlocklistStartupRequirement

    /**
     * Persisted lists exist and can be used immediately, but a background refresh is recommended
     * because the last successful sync is at least one week old.
     */
    data object RefreshRecommended : BlocklistStartupRequirement

    /**
     * One or more persisted lists are missing, so a blocking refresh is required before the
     * browser can rely on the protection engines.
     */
    data object RefreshRequired : BlocklistStartupRequirement
}
