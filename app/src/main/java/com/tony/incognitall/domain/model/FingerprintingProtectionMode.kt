package com.tony.incognitall.domain.model

/**
 * Selects which native Gecko fingerprinting-protection tier the runtime applies.
 *
 * Only Gecko's own protections are used. The application deliberately adds no custom farbling
 * or persona spoofing.
 */
enum class FingerprintingProtectionMode {

    /**
     * Gecko's baseline protection set, chosen for broad site compatibility.
     */
    BASELINE,

    /**
     * Gecko's full fingerprinting protection for private browsing, on top of the baseline set.
     *
     * Measured effectiveness against real fingerprinting suites is Phase 5 work; enabling this
     * tier is not by itself evidence of anonymity-set improvement.
     */
    FULL,
}
