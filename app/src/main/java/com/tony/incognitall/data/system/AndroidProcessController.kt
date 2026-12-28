package com.tony.incognitall.data.system

import android.os.Process
import com.tony.incognitall.domain.repository.ProcessController
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android-backed [ProcessController] that terminates the current app process.
 */
@Singleton
class AndroidProcessController @Inject constructor() : ProcessController {

    /** Kills the current Android process using its own PID. */
    override fun killCurrentProcess() {
        Process.killProcess(Process.myPid())
    }
}
