package com.tony.incognitall.data.blocklist

/**
 * Determines whether a freshly downloaded list must be written to encrypted storage.
 */
internal fun shouldPersistDownloadedList(
    storedVersion: String,
    remoteVersion: String,
    hasPersistedFile: Boolean,
): Boolean = remoteVersion != storedVersion || !hasPersistedFile
