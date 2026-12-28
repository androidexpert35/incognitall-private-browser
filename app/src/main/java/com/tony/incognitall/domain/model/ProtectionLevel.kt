package com.tony.incognitall.domain.model

import com.tony.incognitall.domain.model.ProtectionLevel.Companion.default


/**
 * User-selectable privacy posture that owns every level-controlled browser setting.
 *
 * The level is the single source of truth for the controls it locks. Code outside
 * [com.tony.incognitall.domain.policy.ProtectionPolicyResolver] must never branch on this enum:
 * read the resolved [ProtectionPolicy] instead, so level semantics stay in one testable place.
 *
 * The entry names are the stored keys, so they must not be renamed. The user sees them as Daily
 * ([PRIVATE]), Hardened ([HARDENED]), and Ultra ([MAXIMUM]).
 */
enum class ProtectionLevel {

    /**
     * Shown as Daily. Baseline private browsing: every persistent-data protection stays on, but the user keeps
     * control over compatibility-sensitive settings and all web platform APIs remain available.
     */
    PRIVATE,

    /**
     * Locks cookie and blocking settings, removes tab thumbnails, denies device and cross-site
     * storage-access permissions, disables WebRTC, and shortens the background wipe timeout.
     */
    HARDENED,

    /**
     * Shown as Ultra. Residue-minimisation posture: WebGL, WebRTC, and WebAudio are disabled,
     * the link menu offers no copy actions, only one tab may exist, and leaving the
     * foreground triggers an immediate terminal wipe unless the user chooses a delay. JavaScript is on by default, so that videos
     * and most sites work; the user can turn it off for this level.
     *
     * Expected to break some websites. It reduces on-device residue and does **not** defeat
     * live volatile-memory acquisition.
     */
    MAXIMUM;

    companion object {

        /**
         * Level applied when no preference has been saved.
         *
         * [PRIVATE] keeps a fresh install behaviourally identical to the pre-Phase-3 build, so
         * hardening is an explicit user opt-in rather than a silent capability regression.
         */
        val default: ProtectionLevel = PRIVATE

        /** Level the introductory guide suggests. */
        val recommended: ProtectionLevel = HARDENED

        /** Used when the user's choice cannot be read, so an error never lowers the protection. */
        val strictest: ProtectionLevel = MAXIMUM

        /** @return The level whose [name] matches [key], or [strictest] if there is none. */
        fun fromKey(key: String): ProtectionLevel =
            entries.firstOrNull { it.name == key } ?: strictest
    }
}
