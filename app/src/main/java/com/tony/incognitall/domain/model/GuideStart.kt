package com.tony.incognitall.domain.model

/**
 * What the introductory guide opens with.
 *
 * @property isFirstRun `true` until the guide has been completed once.
 * @property activeLevel Level in use now.
 * @property suggestedLevel Level selected when the guide opens.
 * @property backgroundWipeDelay Wipe after leaving the app selected when the guide opens, or `null`
 *           for the one recommended for [suggestedLevel].
 */
data class GuideStart(
    val isFirstRun: Boolean,
    val activeLevel: ProtectionLevel,
    val suggestedLevel: ProtectionLevel,
    val backgroundWipeDelay: BackgroundWipeDelay?,
)
