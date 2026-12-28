package com.tony.incognitall.domain.repository

/** Persists only whether the preceding private session completed its wipe successfully. */
interface SessionMarkerRepository {

    /**
     * @return `true` after a clean wipe, `false` after an interrupted session, or `null` initially.
     */
    suspend fun wasPreviousSessionClosedCleanly(): Boolean?

    /** Marks a new session as open before Gecko creation so abnormal death remains detectable. */
    suspend fun markSessionOpen()

    /** Marks the preceding session clean only after every mandatory wipe step succeeds. */
    suspend fun markSessionClosedCleanly()
}
