package com.tony.incognitall.domain.model

/** Identifies the non-sensitive trigger responsible for terminal session cleanup. */
enum class SessionTerminationReason {
    /** User explicitly requested the emergency privacy exit. */
    PANIC_CLOSE,

    /** The configured background privacy timeout elapsed. */
    BACKGROUND_TIMEOUT,

    /** An orderly host exit explicitly requested secure cleanup. */
    SECURE_EXIT,
}
