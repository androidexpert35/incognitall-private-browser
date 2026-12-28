package com.tony.incognitall.domain.model

import java.util.UUID

/**
 * Immutable snapshot of the tab manager's current state.
 *
 * [tabCount] is derived from [tabs] and provided as a convenience to avoid repeated
 * size lookups in the presentation layer.
 *
 * Invariants enforced by [com.tony.incognitall.domain.repository.TabRepository]:
 * - At least 1 tab is always present ([tabs] is never empty).
 * - At most [MAX_TABS] tabs may exist simultaneously.
 * - [activeTabId] is `null` only in the brief window between tab close and new-tab creation;
 *   normal steady state always has a non-null active tab.
 *
 * @property tabs Ordered list of all open tabs, oldest-first.
 * @property activeTabId ID of the tab currently displayed, or `null` if no tab is focused.
 * @property tabCount Total number of open tabs; always equals [tabs].size.
 * @property canReopenClosedTab `true` while the address of a closed tab is remembered.
 */
data class TabManagerState(
    val tabs: List<BrowserTab>,
    val activeTabId: UUID?,
    val tabCount: Int = tabs.size,
    val canReopenClosedTab: Boolean = false,
) {
    companion object {
        /** Privacy constraint: caps memory footprint and forensic surface area. */
        const val MAX_TABS = 15
    }
}
