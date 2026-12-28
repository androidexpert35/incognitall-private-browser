package com.tony.incognitall.domain.model

/**
 * One row of a page's selection menu.
 *
 * @property id Engine identifier returned when the row is selected.
 * @property label Text supplied by the page.
 * @property isSelected Whether the page currently has the row selected.
 * @property isEnabled Whether the user may select the row.
 * @property isGroupLabel `true` for an option-group heading, which is never selectable.
 */
data class PromptChoice(
    val id: String,
    val label: String,
    val isSelected: Boolean,
    val isEnabled: Boolean,
    val isGroupLabel: Boolean,
)
