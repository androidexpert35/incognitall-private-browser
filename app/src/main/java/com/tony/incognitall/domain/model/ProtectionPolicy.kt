package com.tony.incognitall.domain.model

/**
 * Fully resolved set of browser controls for the active [ProtectionLevel].
 *
 * This is the only protection type the rest of the application reads. Values the level owns are
 * fixed here; values the level leaves to the user are copied from the persisted preferences by
 * [com.tony.incognitall.domain.policy.ProtectionPolicyResolver].
 *
 * The `is*UserAdjustable` flags let the settings UI disable a control instead of silently
 * ignoring taps, so the screen can never claim a protection the engine is not enforcing.
 *
 * @property level The level this policy was resolved from.
 * @property cookieBlockingMode Third-party cookie policy applied to the Gecko runtime.
 * @property isCookieBlockingUserAdjustable `true` when the user may change [cookieBlockingMode].
 * @property adblockEnabled Whether the in-app blocking engine filters requests.
 * @property isAdblockUserAdjustable `true` when the user may change [adblockEnabled].
 * @property safeBrowsingEnabled Whether Gecko Safe Browsing blocks known malicious pages. Left
 *           user-adjustable at every level: it is an anti-malware control whose value does not
 *           vary with the residue posture, so no level overrides the user's choice.
 * @property javaScriptEnabled Whether Gecko executes page scripts.
 * @property isJavaScriptUserAdjustable `true` when the user may change [javaScriptEnabled].
 * @property fingerprintingProtectionMode Native Gecko fingerprinting-protection tier.
 * @property webGlEnabled Whether the WebGL rendering API is exposed to pages.
 * @property webRtcEnabled Whether WebRTC peer connections and device enumeration are available.
 * @property webAudioEnabled Whether the Web Audio API is available.
 * @property devicePermissionsAllowed `false` denies geolocation, desktop-notification, XR,
 *           local device/network, and third-party storage-access requests without prompting. Camera and microphone are always
 *           denied at every level because the application declares no capture permissions.
 * @property thumbnailsEnabled Whether tab screenshots may be captured and held in memory.
 * @property closedTabMemoryEnabled Whether the addresses of closed tabs may be held in memory, so
 *           that the user can open one again.
 * @property clipboardActionsEnabled Whether copy actions are offered in the context menu.
 *
 * Handing a URL to another application is not represented here: the app launches no external
 * intents at any level, so it is an engine invariant rather than a level choice.
 * @property maxTabs Maximum number of concurrently open tabs.
 * @property backgroundWipePolicy When the terminal wipe runs after backgrounding.
 */
data class ProtectionPolicy(
    val level: ProtectionLevel,
    val cookieBlockingMode: CookieBlockingMode,
    val isCookieBlockingUserAdjustable: Boolean,
    val adblockEnabled: Boolean,
    val isAdblockUserAdjustable: Boolean,
    val safeBrowsingEnabled: Boolean,
    val javaScriptEnabled: Boolean,
    val isJavaScriptUserAdjustable: Boolean,
    val fingerprintingProtectionMode: FingerprintingProtectionMode,
    val webGlEnabled: Boolean,
    val webRtcEnabled: Boolean,
    val webAudioEnabled: Boolean,
    val devicePermissionsAllowed: Boolean,
    val thumbnailsEnabled: Boolean,
    val closedTabMemoryEnabled: Boolean,
    val clipboardActionsEnabled: Boolean,
    val maxTabs: Int,
    val backgroundWipePolicy: BackgroundWipePolicy,
) {
    /**
     * `true` when [other] relaxes at least one protection compared with this policy.
     *
     * The caller uses this to clear browsing data **before** loosening any control, so nothing
     * collected under the stricter posture survives into the weaker one.
     *
     * @param other The policy that would replace this one.
     */
    fun isRelaxedBy(other: ProtectionPolicy): Boolean =
        other.level.ordinal < level.ordinal ||
                (!javaScriptEnabled && other.javaScriptEnabled) ||
                (!webGlEnabled && other.webGlEnabled) ||
                (!webRtcEnabled && other.webRtcEnabled) ||
                (!webAudioEnabled && other.webAudioEnabled) ||
                (!thumbnailsEnabled && other.thumbnailsEnabled) ||
                (!closedTabMemoryEnabled && other.closedTabMemoryEnabled) ||
                (!devicePermissionsAllowed && other.devicePermissionsAllowed)
}
