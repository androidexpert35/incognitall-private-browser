package com.tony.incognitall.presentation.screen.settings.components

import androidx.annotation.StringRes
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.ProtectionLevel

/** Name of the level as shown to the user. */
@StringRes
internal fun ProtectionLevel.labelRes(): Int = when (this) {
    ProtectionLevel.PRIVATE -> R.string.settings_protection_level_private
    ProtectionLevel.HARDENED -> R.string.settings_protection_level_hardened
    ProtectionLevel.MAXIMUM -> R.string.settings_protection_level_maximum
}

/** One line about the level, for the card of the settings home. */
@StringRes
internal fun ProtectionLevel.cardSummaryRes(): Int = when (this) {
    ProtectionLevel.PRIVATE -> R.string.settings_protection_level_private_card
    ProtectionLevel.HARDENED -> R.string.settings_protection_level_hardened_card
    ProtectionLevel.MAXIMUM -> R.string.settings_protection_level_maximum_card
}

/** What the level is for, above its list of values. */
@StringRes
internal fun ProtectionLevel.summaryRes(): Int = when (this) {
    ProtectionLevel.PRIVATE -> R.string.settings_protection_level_private_summary
    ProtectionLevel.HARDENED -> R.string.settings_protection_level_hardened_summary
    ProtectionLevel.MAXIMUM -> R.string.settings_protection_level_maximum_summary
}
