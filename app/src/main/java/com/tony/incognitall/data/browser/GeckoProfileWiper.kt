package com.tony.incognitall.data.browser

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns Gecko's ephemeral profile directory and startup config file under [Context.cacheDir].
 *
 * GeckoView 150 does not expose a public `profilePath(...)` or generic `setPreference(...)`
 * API on [org.mozilla.geckoview.GeckoRuntimeSettings]. The supported way to force a cache-backed
 * profile and pre-start privacy prefs is to generate a Gecko startup config file and point
 * `configFilePath(...)` at it before [org.mozilla.geckoview.GeckoRuntime.create] runs.
 *
 * The profile is recreated fresh for every app session and wiped on teardown so Gecko never
 * retains meaningful state in the app's persistent storage area.
 *
 * @property appContext Application context that exposes the process cache directory.
 */
@Singleton
class GeckoProfileWiper @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {

    private val profileDir = File(appContext.cacheDir, PROFILE_DIR_NAME)
    private val runtimeConfigFile = File(appContext.cacheDir, RUNTIME_CONFIG_FILE_NAME)

    /**
     * Removes the current Gecko profile directory and the startup config file.
     *
     * Files are unlinked, never truncated or overwritten first. Gecko maps some profile files
     * into memory, and shrinking a mapped file makes the next access to it fail with `SIGBUS`,
     * whereas an unlinked file stays valid until its last mapping goes away. Overwriting would
     * not help anyway: flash storage remaps writes, so old blocks are not reliably erased.
     *
     * Both paths are always attempted, even when deleting the first one fails.
     *
     * @throws IllegalStateException when any entry could not be deleted.
     */
    fun wipe() {
        val profileDeletion = runCatching { wipePath(profileDir) }
        wipePath(runtimeConfigFile)
        profileDeletion.getOrThrow()
    }

    /**
     * Recreates the empty Gecko profile directory so runtime startup can bind to it.
     */
    fun recreate() {
        profileDir.mkdirs()
    }

    /**
     * Clears any leftover state, recreates the profile directory, and writes Gecko's
     * startup configuration file with the forced profile location and privacy prefs.
     *
     * @return The absolute path to the generated Gecko startup config file.
     */
    fun prepareFreshConfig(): String {
        wipe()
        recreate()
        runtimeConfigFile.writeText(buildRuntimeConfig())
        return runtimeConfigFile.absolutePath
    }

    private fun buildRuntimeConfig(): String = buildString {
        appendLine("args:")
        appendLine("  - --profile")
        appendLine("  - \"${profileDir.absolutePath}\"")
        appendLine("prefs:")
        appendLine("  browser.cache.disk.enable: false")
        appendLine("  browser.cache.disk.capacity: 0")
        appendLine("  browser.cache.memory.enable: true")
        // Private-mode media would otherwise be buffered in a temporary file on disk. Each stream
        // gets its own memory cache, so the cap is only doubled from Gecko's 8 MiB default:
        // enough read-ahead for HD video without exhausting Gecko's combined media-cache limit.
        appendLine("  browser.privatebrowsing.forceMediaMemoryCache: true")
        appendLine("  media.memory_cache_max_size: $MEDIA_MEMORY_CACHE_MAX_KIB")
        // Release builds of Gecko end their shutdown with _exit(), which would kill this process
        // before the profile is deleted. Stage 0 makes Gecko return normally and report its exit.
        appendLine("  toolkit.shutdown.fastShutdownStage: 0")
        appendLine("  toolkit.crashreporter.enabled: false")
        appendLine("  toolkit.telemetry.enabled: false")
        appendLine("  toolkit.telemetry.unified: false")
        appendLine("  datareporting.policy.dataSubmissionEnabled: false")
        appendLine("  datareporting.healthreport.uploadEnabled: false")
        appendLine("  browser.ping-centre.telemetry: false")
        appendLine("  network.dnsCacheExpiration: 0")
        appendLine("  network.dnsCacheEntries: 0")
        appendLine("  browser.formfill.enable: false")
        appendLine("  signon.rememberSignons: false")
        appendLine("  signon.autofillForms: false")
        appendLine("  extensions.formautofill.available: \"off\"")
        appendLine("  network.http.speculative-parallel-limit: 0")
        appendLine("  network.dns.disablePrefetch: true")
        appendLine("  network.prefetch-next: false")
        appendLine("  network.preconnect: false")
        // Scroll physics (APZ) — make fling/overscroll feel like Chromium/Brave. These are
        // independent of the in-app collapsing-toolbar logic and only shape page scrolling.
        appendLine("  apz.android.chrome_fling_physics.enable: true")
        appendLine("  apz.overscroll.enabled: true")
    }

    private fun wipePath(path: File) {
        val rootPath = path.toPath()
        if (!rootPath.existsWithoutFollowingLinks()) return

        var failed = false
        runCatching {
            // walkFileTree does not follow symbolic links unless FOLLOW_LINKS is requested.
            // Gecko creates a dangling `lock` symlink, so following File.exists()/isFile would
            // incorrectly classify it as absent and leave the profile directory non-empty.
            Files.walkFileTree(
                rootPath,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(
                        file: Path,
                        attributes: BasicFileAttributes,
                    ): FileVisitResult {
                        runCatching {
                            deleteWithoutFollowingLinks(file)
                        }.onFailure {
                            failed = true
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(
                        file: Path,
                        exception: IOException,
                    ): FileVisitResult {
                        failed = true
                        runCatching { deleteWithoutFollowingLinks(file) }
                        return FileVisitResult.CONTINUE
                    }

                    override fun postVisitDirectory(
                        directory: Path,
                        exception: IOException?,
                    ): FileVisitResult {
                        if (exception != null) {
                            failed = true
                        }
                        runCatching {
                            deleteWithoutFollowingLinks(directory)
                        }.onFailure {
                            failed = true
                        }
                        return FileVisitResult.CONTINUE
                    }
                }
            )
        }.onFailure {
            failed = true
        }

        if (rootPath.existsWithoutFollowingLinks()) {
            failed = true
        }
        if (failed) {
            throw IllegalStateException("Gecko profile cleanup did not complete")
        }
    }

    private fun deleteWithoutFollowingLinks(path: Path) {
        Files.deleteIfExists(path)
        if (path.existsWithoutFollowingLinks()) {
            throw IllegalStateException("Gecko profile entry cleanup did not complete")
        }
    }

    private fun Path.existsWithoutFollowingLinks(): Boolean =
        Files.exists(this, LinkOption.NOFOLLOW_LINKS)

    private companion object {
        const val PROFILE_DIR_NAME = "gecko_profile"
        const val RUNTIME_CONFIG_FILE_NAME = "gecko_runtime_config.yaml"
        const val MEDIA_MEMORY_CACHE_MAX_KIB = 16 * 1024
    }
}
