package com.tony.incognitall.presentation.screen.browser.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.FingerprintingProtectionMode
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.presentation.navigation.SettingsPage

/** How strongly one protection of the summary is running. */
internal enum class ProtectionStrength { FULL, BASIC, OFF }

/** Value shown by a summary tile. */
internal sealed interface TileValue {
    data class Label(@param:StringRes val textRes: Int) : TileValue
    data class Minutes(val count: Int) : TileValue
}

/** One protection of the summary, in the order of the tiles and of the ring arcs. */
internal data class ProtectionTile(
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val labelRes: Int,
    val value: TileValue,
    val strength: ProtectionStrength,
    /** Settings page holding the setting behind this protection. */
    val page: SettingsPage,
)

/** Describes [this] policy as the six tiles of the protection summary. */
internal fun ProtectionPolicy.tiles(): List<ProtectionTile> = listOf(
    ProtectionTile(
        iconRes = R.drawable.ic_cookie,
        labelRes = R.string.protection_tile_cookies,
        value = TileValue.Label(
            when (cookieBlockingMode) {
                CookieBlockingMode.STRICT -> R.string.protection_value_cookies_all
                CookieBlockingMode.STANDARD -> R.string.protection_value_cookies_trackers
                CookieBlockingMode.DISABLED -> R.string.protection_value_allowed
            },
        ),
        strength = strengthOf(cookieBlockingMode != CookieBlockingMode.DISABLED),
        page = SettingsPage.COOKIES,
    ),
    ProtectionTile(
        iconRes = R.drawable.ic_block,
        labelRes = R.string.protection_tile_ads,
        value = blockedValue(adblockEnabled),
        strength = strengthOf(adblockEnabled),
        page = SettingsPage.ADBLOCK,
    ),
    ProtectionTile(
        iconRes = R.drawable.ic_alert,
        labelRes = R.string.protection_tile_sites,
        value = blockedValue(safeBrowsingEnabled),
        strength = strengthOf(safeBrowsingEnabled),
        page = SettingsPage.HOME,
    ),
    // The engine is always started with HTTPS-only connections; no level or setting changes it.
    ProtectionTile(
        iconRes = R.drawable.ic_lock,
        labelRes = R.string.protection_tile_connections,
        value = TileValue.Label(R.string.protection_value_https_only),
        strength = ProtectionStrength.FULL,
        page = SettingsPage.HOME,
    ),
    ProtectionTile(
        iconRes = R.drawable.ic_finger,
        labelRes = R.string.protection_tile_fingerprinting,
        value = TileValue.Label(
            when (fingerprintingProtectionMode) {
                FingerprintingProtectionMode.BASELINE -> R.string.protection_value_fingerprinting_basic
                FingerprintingProtectionMode.FULL -> R.string.protection_value_fingerprinting_full
            },
        ),
        strength = when (fingerprintingProtectionMode) {
            FingerprintingProtectionMode.BASELINE -> ProtectionStrength.BASIC
            FingerprintingProtectionMode.FULL -> ProtectionStrength.FULL
        },
        page = SettingsPage.LEVEL,
    ),
    ProtectionTile(
        iconRes = R.drawable.ic_clock,
        labelRes = R.string.protection_tile_wipe,
        value = wipeValue(backgroundWipePolicy),
        strength = strengthOf(backgroundWipePolicy != BackgroundWipePolicy.Disabled),
        page = SettingsPage.LEVEL,
    ),
)

private fun strengthOf(isOn: Boolean): ProtectionStrength =
    if (isOn) ProtectionStrength.FULL else ProtectionStrength.OFF

private fun blockedValue(isBlocked: Boolean): TileValue = TileValue.Label(
    if (isBlocked) R.string.protection_value_blocked else R.string.protection_value_not_blocked,
)

/** Whole minutes of the wipe timer, which every level sets to a round number. */
internal fun wipeValue(policy: BackgroundWipePolicy): TileValue = when (policy) {
    BackgroundWipePolicy.Immediate -> TileValue.Label(R.string.protection_value_wipe_immediately)
    BackgroundWipePolicy.Disabled -> TileValue.Label(R.string.protection_value_wipe_never)
    is BackgroundWipePolicy.After -> TileValue.Minutes((policy.timeoutMillis / 60_000L).toInt())
}
