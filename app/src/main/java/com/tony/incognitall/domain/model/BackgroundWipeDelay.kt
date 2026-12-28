package com.tony.incognitall.domain.model

/**
 * How long after leaving the app the session is wiped, as the user can choose it. Each level offers
 * the choices of [optionsFor].
 *
 * The names are stored, so they must not change.
 *
 * @property policy What the session coordinator does with this choice.
 */
enum class BackgroundWipeDelay(val policy: BackgroundWipePolicy) {
    /** Wipes as soon as the user leaves. Only Ultra ([ProtectionLevel.MAXIMUM]) offers it. */
    IMMEDIATE(BackgroundWipePolicy.Immediate),
    ONE_MINUTE(BackgroundWipePolicy.After(60 * 1_000L)),
    FIVE_MINUTES(BackgroundWipePolicy.After(5 * 60 * 1_000L)),
    THIRTY_MINUTES(BackgroundWipePolicy.After(30 * 60 * 1_000L)),

    /** Keeps the session until it is wiped by hand or the app closes. */
    NEVER(BackgroundWipePolicy.Disabled);

    companion object {
        /**
         * Used when the choice of the user cannot be read. A level that does not offer it uses its
         * own shortest delay instead.
         */
        val shortest: BackgroundWipeDelay = IMMEDIATE

        /**
         * @param level A protection level.
         * @return The delays the user can choose from at [level], shortest first.
         */
        fun optionsFor(level: ProtectionLevel): List<BackgroundWipeDelay> = when (level) {
            ProtectionLevel.PRIVATE, ProtectionLevel.HARDENED -> entries - IMMEDIATE
            ProtectionLevel.MAXIMUM -> entries
        }

        /**
         * @param level A protection level.
         * @return The delay used until the user chooses another one.
         */
        fun recommendedFor(level: ProtectionLevel): BackgroundWipeDelay = when (level) {
            ProtectionLevel.PRIVATE -> FIVE_MINUTES
            ProtectionLevel.HARDENED -> ONE_MINUTE
            ProtectionLevel.MAXIMUM -> IMMEDIATE
        }
    }
}
