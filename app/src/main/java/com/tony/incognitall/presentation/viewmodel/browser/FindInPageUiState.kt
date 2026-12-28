package com.tony.incognitall.presentation.viewmodel.browser

import androidx.compose.runtime.Immutable
import com.tony.incognitall.domain.model.FindInPageResult

/**
 * State of the find bar, which exists only while it is open. The text stays in memory.
 *
 * @property query Text being looked for.
 * @property result Match reached for [query], or `null` while there is none to report.
 */
@Immutable
data class FindInPageUiState(
    val query: String = "",
    val result: FindInPageResult? = null,
)
