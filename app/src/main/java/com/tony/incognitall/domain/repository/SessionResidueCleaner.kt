package com.tony.incognitall.domain.repository

/** Deletes session artefacts that are outside Gecko's storage-controller API. */
interface SessionResidueCleaner {

    /** Deletes the cache-backed Gecko profile and generated runtime configuration. */
    suspend fun deleteGeckoProfile()

    /** Deletes the complete plaintext temporary-export directory. */
    suspend fun deleteTemporaryExports()
}
