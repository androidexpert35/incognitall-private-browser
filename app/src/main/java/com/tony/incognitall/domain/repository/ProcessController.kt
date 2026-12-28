package com.tony.incognitall.domain.repository

/**
 * Terminates the current app process through a platform-specific implementation.
 */
interface ProcessController {

    /** Kills the current process immediately. */
    fun killCurrentProcess()
}
