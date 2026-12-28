package com.tony.incognitall.presentation.viewmodel.browser

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/**
 * Represents the full render state of the Brave-style tab switcher screen.
 *
 * @property searchQuery Current text in the tab-search field.
 * @property visibleTabs Tabs matching the active search query.
 * @property allTabsCount Total number of open tabs before filtering.
 * @property filteredTabsCount Number of tabs currently visible after filtering.
 * @property activeTabId ID of the currently selected tab, or `null` when not yet available.
 */
@Immutable
data class TabSwitcherUiModel(
    val searchQuery: String = "",
    val visibleTabs: ImmutableList<TabSwitcherTabUiModel> = persistentListOf(),
    val allTabsCount: Int = 0,
    val filteredTabsCount: Int = 0,
    val activeTabId: UUID? = null,
) {
    /**
     * @return `true` when the user entered a query but no tab matched it.
     */
    val isSearchResultEmpty: Boolean
        get() = searchQuery.isNotBlank() && filteredTabsCount == 0
}
