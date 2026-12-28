package com.tony.incognitall.domain.model

/** Names mandatory session cleanup operations without containing sensitive data. */
enum class SessionWipeStep {
    /** Close every Gecko session and zero in-memory tab thumbnails. */
    SESSION_CLOSE,

    /** Await Gecko storage-controller deletion. */
    GECKO_CLEAR,

    /** Shut down the process-scoped Gecko runtime. */
    GECKO_SHUTDOWN,

    /** Delete the cache-backed Gecko profile and runtime configuration. */
    PROFILE_DELETE,

    /** Delete every plaintext temporary export. */
    EXPORT_DELETE,


    /** Clear the Android system clipboard. */
    CLIPBOARD_CLEAR,

    /** Zero and release the in-memory session encryption key. */
    KEY_ZERO,

    /** Persist the non-sensitive clean/unclean session marker. */
    CLOSURE_MARKER,

    /** Create and configure the new private Gecko session. */
    SESSION_START,
}
