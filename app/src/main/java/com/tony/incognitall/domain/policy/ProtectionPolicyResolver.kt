package com.tony.incognitall.domain.policy

import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.FingerprintingProtectionMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.TabManagerState
import com.tony.incognitall.domain.model.UserProtectionPreferences
import javax.inject.Inject

/**
 * Turns a [ProtectionLevel] plus the persisted user preferences into the single
 * [ProtectionPolicy] every other component reads.
 *
 * This is the only place in the application allowed to branch on [ProtectionLevel]. Adding a
 * fourth level, or moving a control between "locked" and "user-adjustable", is therefore a
 * one-file change with one corresponding test table.
 *
 * Controls that are unconditional across all levels — Gecko private mode, STRICT anti-tracking,
 * disabled disk cache, HTTPS-only, RAM-keyed site storage, denied camera and
 * microphone capture, and the absence of external-intent handoff and plaintext exports — are
 * deliberately absent: they are engine invariants, not level choices, and must never become
 * weakenable.
 */
class ProtectionPolicyResolver @Inject constructor() {

    /**
     * @param level The active protection level.
     * @param preferences Persisted user settings, consulted only for slots [level] leaves open.
     * @return The fully resolved policy for [level].
     */
    fun resolve(
        level: ProtectionLevel,
        preferences: UserProtectionPreferences,
    ): ProtectionPolicy = when (level) {
        ProtectionLevel.PRIVATE -> ProtectionPolicy(
            level = level,
            cookieBlockingMode = preferences.cookieBlockingMode,
            isCookieBlockingUserAdjustable = true,
            adblockEnabled = preferences.adblockEnabled,
            isAdblockUserAdjustable = true,
            safeBrowsingEnabled = preferences.safeBrowsingEnabled,
            javaScriptEnabled = true,
            isJavaScriptUserAdjustable = false,
            fingerprintingProtectionMode = FingerprintingProtectionMode.BASELINE,
            webGlEnabled = true,
            webRtcEnabled = true,
            webAudioEnabled = true,
            devicePermissionsAllowed = true,
            thumbnailsEnabled = true,
            closedTabMemoryEnabled = true,
            clipboardActionsEnabled = true,
            maxTabs = TabManagerState.MAX_TABS,
            backgroundWipePolicy = backgroundWipePolicy(level, preferences.backgroundWipeDelay),
        )

        ProtectionLevel.HARDENED -> ProtectionPolicy(
            level = level,
            cookieBlockingMode = CookieBlockingMode.STRICT,
            isCookieBlockingUserAdjustable = false,
            adblockEnabled = true,
            isAdblockUserAdjustable = false,
            safeBrowsingEnabled = preferences.safeBrowsingEnabled,
            javaScriptEnabled = true,
            isJavaScriptUserAdjustable = false,
            fingerprintingProtectionMode = FingerprintingProtectionMode.FULL,
            webGlEnabled = true,
            webRtcEnabled = false,
            webAudioEnabled = true,
            devicePermissionsAllowed = false,
            thumbnailsEnabled = false,
            closedTabMemoryEnabled = true,
            clipboardActionsEnabled = true,
            maxTabs = TabManagerState.MAX_TABS,
            backgroundWipePolicy = backgroundWipePolicy(level, preferences.backgroundWipeDelay),
        )

        ProtectionLevel.MAXIMUM -> ProtectionPolicy(
            level = level,
            cookieBlockingMode = CookieBlockingMode.STRICT,
            isCookieBlockingUserAdjustable = false,
            adblockEnabled = true,
            isAdblockUserAdjustable = false,
            safeBrowsingEnabled = preferences.safeBrowsingEnabled,
            javaScriptEnabled = preferences.ultraJavaScriptEnabled,
            isJavaScriptUserAdjustable = true,
            fingerprintingProtectionMode = FingerprintingProtectionMode.FULL,
            webGlEnabled = false,
            webRtcEnabled = false,
            webAudioEnabled = false,
            devicePermissionsAllowed = false,
            thumbnailsEnabled = false,
            closedTabMemoryEnabled = false,
            clipboardActionsEnabled = false,
            maxTabs = 1,
            backgroundWipePolicy = backgroundWipePolicy(level, preferences.backgroundWipeDelay),
        )
    }

    /**
     * Tells when a session is wiped after the user leaves the app.
     *
     * @param level The protection level in use.
     * @param delay The choice of the user, or `null` for the delay recommended for [level]. A
     *        delay that [level] does not offer becomes the shortest one it does.
     * @return When the wipe runs.
     */
    fun backgroundWipePolicy(
        level: ProtectionLevel,
        delay: BackgroundWipeDelay?,
    ): BackgroundWipePolicy {
        val options = BackgroundWipeDelay.optionsFor(level)
        val chosen = delay ?: BackgroundWipeDelay.recommendedFor(level)
        return (if (chosen in options) chosen else options.first()).policy
    }
}
