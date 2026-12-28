package com.tony.incognitall.data.browser

import android.content.Context
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.repository.SessionResidueCleaner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * Deletes cache-backed Gecko state and plaintext exports on the injected I/O dispatcher.
 *
 * @property context Application context used to locate the temporary export directory.
 * @property geckoProfileWiper Owner of Gecko's cache-backed profile paths.
 * @property ioDispatcher Dispatcher used for blocking filesystem deletion.
 */
class SessionResidueCleanerImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val geckoProfileWiper: GeckoProfileWiper,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SessionResidueCleaner {

    /** Deletes Gecko's profile and generated startup configuration before returning. */
    override suspend fun deleteGeckoProfile(): Unit = withContext(ioDispatcher) {
        geckoProfileWiper.wipe()
    }

    /** Deletes every file below `cacheDir/temp_exports` before returning. */
    override suspend fun deleteTemporaryExports(): Unit = withContext(ioDispatcher) {
        val exportDirectory = File(context.cacheDir, TEMP_EXPORT_DIRECTORY)
        if (exportDirectory.exists() && !exportDirectory.deleteRecursively()) {
            throw IllegalStateException("Temporary export cleanup did not complete")
        }
    }

    private companion object {
        private const val TEMP_EXPORT_DIRECTORY = "temp_exports"
    }
}
