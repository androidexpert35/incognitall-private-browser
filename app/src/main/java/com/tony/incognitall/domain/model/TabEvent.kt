package com.tony.incognitall.domain.model

/**
 * One-shot events emitted by the tab manager for situations that cannot be
 * expressed through [TabManagerState] alone.
 *
 * Collect from [com.tony.incognitall.domain.repository.TabRepository.tabEvents]
 * in the ViewModel and forward to the UI as a one-shot effect.
 */
sealed interface TabEvent {

    /**
     * Emitted when [com.tony.incognitall.domain.repository.TabRepository.addTab] is
     * invoked but [TabManagerState.MAX_TABS] tabs are already open.
     *
     * The caller must not assume a new tab was created — the count remains at the
     * maximum and the active tab is unchanged.
     */
    data object MaxTabsReached : TabEvent
}
