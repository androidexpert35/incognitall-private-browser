package com.tony.incognitall.data.system

import android.content.ClipboardManager
import android.content.Context
import com.tony.incognitall.domain.repository.ClipboardController
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android-backed [ClipboardController] that clears the process-wide clipboard.
 *
 * @property context Application context used to obtain the platform clipboard service.
 */
@Singleton
class AndroidClipboardController @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ClipboardController {

    /** Clears the current primary clip if the system clipboard service is available. */
    override fun clearPrimaryClip() {
        val clipboardManager = context.getSystemService(ClipboardManager::class.java)
        clipboardManager?.clearPrimaryClip()
    }
}
