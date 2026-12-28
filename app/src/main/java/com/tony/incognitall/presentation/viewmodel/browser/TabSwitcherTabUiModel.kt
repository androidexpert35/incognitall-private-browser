package com.tony.incognitall.presentation.viewmodel.browser

import androidx.compose.runtime.Immutable
import java.util.UUID

/**
 * Represents one rendered tab tile inside the tab switcher grid.
 *
 * @property id Stable identifier of the tab.
 * @property title Primary text shown in the card header.
 * @property subtitle Secondary text shown under the title, usually the host name.
 * @property thumbnailBytes PNG snapshot for the tab preview, or `null` when unavailable.
 * @property isActive `true` when this tile represents the foreground tab.
 * @property isClosable `true` when the tile can be dismissed by swipe or close button.
 */
@Immutable
data class TabSwitcherTabUiModel(
    val id: UUID,
    val title: String,
    val subtitle: String,
    val thumbnailBytes: ByteArray? = null,
    val isActive: Boolean,
    val isClosable: Boolean = true,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TabSwitcherTabUiModel) return false

        return id == other.id &&
            title == other.title &&
            subtitle == other.subtitle &&
            thumbnailBytes.contentEquals(other.thumbnailBytes) &&
            isActive == other.isActive &&
            isClosable == other.isClosable
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + subtitle.hashCode()
        result = 31 * result + (thumbnailBytes?.contentHashCode() ?: 0)
        result = 31 * result + isActive.hashCode()
        result = 31 * result + isClosable.hashCode()
        return result
    }
}
