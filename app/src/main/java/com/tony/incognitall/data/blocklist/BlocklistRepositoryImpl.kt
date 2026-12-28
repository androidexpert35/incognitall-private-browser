package com.tony.incognitall.data.blocklist

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import com.tony.incognitall.di.qualifier.BlocklistHttpClient
import com.tony.incognitall.di.qualifier.BlocklistPreferences
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.model.BlocklistFailureReason
import com.tony.incognitall.domain.model.BlocklistKey
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.model.BlocklistUpdateResult
import com.tony.incognitall.domain.repository.BlocklistRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Manages download, encrypted storage, and runtime loading of the browser's ABP-format
 * filter lists, including the cookie-banner sources used by the dedicated consent layer.
 *
 * ## Storage layout
 * - List files: `filesDir/blocklists/{key}.enc` (EncryptedFile, AES-256-GCM-HKDF-4KB)
 * - Metadata: DataStore `noBackupFilesDir/datastore/blocklist_prefs.preferences_pb`
 * - Sync cadence marker: DataStore key tracking the last successful remote sync cycle
 *
 * ## Thread model
 * All network and disk operations run on [ioDispatcher]. The engines are updated atomically
 * under their own internal locks; callers need not worry about synchronisation.
 *
 * @property context Application context for file paths and MasterKey creation.
 * @property dataStore Qualified DataStore for blocklist metadata and the init flag.
 * @property httpClient Qualified OkHttpClient with extended read timeout for large list files.
 * @property adblockEngine Judges redirects and popups by the ad and tracker lists.
 * @property extensionRulesHolder Passes all lists on to the built-in extension.
 * @property ioDispatcher Background dispatcher for all I/O.
 */
@Singleton
class BlocklistRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:BlocklistPreferences private val dataStore: DataStore<Preferences>,
    @param:BlocklistHttpClient private val httpClient: OkHttpClient,
    private val adblockEngine: AdblockEngine,
    private val extensionRulesHolder: ExtensionRulesHolder,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : BlocklistRepository {

    /** Scoped coroutines for fire-and-forget operations (reloadRuntime). */
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    /** True once loadFromDisk() or downloadAndSave() has populated the engines. */
    @Volatile private var isLoaded: Boolean = false

    /** Backing flow for metadata — emits whenever loadEnginesFromDisk() or downloadAndSave() completes. */
    private val _metadataFlow = MutableStateFlow(
        LISTS.map { spec ->
            BlocklistMeta(
                key = spec.key,
                lastUpdated = 0L,
                version = "",
                ruleCount = 0,
                isLoaded = false,
            )
        }
    )

    override suspend fun getStartupRefreshRequirement(): BlocklistStartupRequirement = withContext(ioDispatcher) {
        val prefs = dataStore.data.first()
        val hasPersistedLists = hasAllPersistedLists()

        when {
            !hasPersistedLists -> BlocklistStartupRequirement.RefreshRequired
            hasOutdatedFormat(prefs) || BlocklistSyncPolicy.shouldSync(
                lastSuccessfulSyncAt = prefs[LAST_SUCCESSFUL_SYNC_AT_KEY] ?: 0L,
                hasPersistedLists = true,
                nowMillis = System.currentTimeMillis(),
            ) -> BlocklistStartupRequirement.RefreshRecommended
            else -> BlocklistStartupRequirement.UpToDate
        }
    }

    override suspend fun downloadAndSave(): BlocklistUpdateResult = withContext(ioDispatcher) {
        downloadAndSaveInternal(onProgress = {})
    }

    override suspend fun loadFromDisk(): List<String> = withContext(ioDispatcher) {
        loadEnginesFromDisk()
    }

    override suspend fun checkForUpdates(): BlocklistUpdateResult = withContext(ioDispatcher) {
        val prefs = dataStore.data.first()
        if (hasOutdatedFormat(prefs)) return@withContext downloadAndSaveInternal(onProgress = {})
        val now = System.currentTimeMillis()
        if (!BlocklistSyncPolicy.shouldSync(
                lastSuccessfulSyncAt = prefs[LAST_SUCCESSFUL_SYNC_AT_KEY] ?: 0L,
                hasPersistedLists = hasAllPersistedLists(),
                nowMillis = now,
            )
        ) {
            return@withContext BlocklistUpdateResult.AlreadyUpToDate
        }

        var anyNewer = false
        var allVersionChecksSucceeded = true

        for (spec in LISTS) {
            val stored = storedVersion(prefs, spec.key)
            val remote = runCatching { fetchVersionOnly(spec) }.getOrElse {
                allVersionChecksSucceeded = false
                return@getOrElse null
            } ?: continue
            if (remote != stored) {
                anyNewer = true
                break
            }
        }

        if (!allVersionChecksSucceeded) {
            return@withContext BlocklistUpdateResult.Failed(BlocklistFailureReason.UPDATE_CHECK_FAILED)
        }
        if (!anyNewer) {
            dataStore.edit { preferences ->
                preferences[LAST_SUCCESSFUL_SYNC_AT_KEY] = now
            }
            return@withContext BlocklistUpdateResult.AlreadyUpToDate
        }
        downloadAndSaveInternal(onProgress = {})
    }

    override fun refreshForStartup() = channelFlow {
        send(BlocklistRefreshState.Checking)
        val result = withContext(ioDispatcher) {
            downloadAndSaveInternal { state -> send(state) }
        }
        when (result) {
            is BlocklistUpdateResult.Failed -> send(BlocklistRefreshState.Failed(result.reason))
            else -> send(BlocklistRefreshState.Completed(result))
        }
    }

    override fun reloadRuntime() {
        scope.launch { loadFromDisk() }
    }

    override fun isReady(): Boolean = isLoaded

    override fun getMetadata(): List<BlocklistMeta> = _metadataFlow.value

    override fun observeMetadata(): Flow<List<BlocklistMeta>> = _metadataFlow.asStateFlow()

    /**
     * Downloads every configured list, persists the new encrypted payloads, and reloads the
     * in-memory engines if the refresh completes successfully.
     */
    private suspend fun downloadAndSaveInternal(
        onProgress: suspend (BlocklistRefreshState) -> Unit,
    ): BlocklistUpdateResult {
        val prefs = dataStore.data.first()
        var anyUpdated = false
        val syncCompletedAt = System.currentTimeMillis()
        val totalLists = LISTS.size

        for ((index, spec) in LISTS.withIndex()) {
            currentCoroutineContext().ensureActive()
            onProgress(
                BlocklistRefreshState.Downloading(
                    listKey = spec.key,
                    currentListIndex = index + 1,
                    totalLists = totalLists,
                    progressPercent = (index * 100) / totalLists,
                )
            )

            val stored = storedVersion(prefs, spec.key)
            val result = runCatching { downloadList(spec) }
            if (result.isFailure) {
                return BlocklistUpdateResult.Failed(BlocklistFailureReason.DOWNLOAD_FAILED)
            }
            val (content, remoteVersion) = result.getOrThrow()

            if (
                hasOutdatedFormat(prefs) || shouldPersistDownloadedList(
                    storedVersion = stored,
                    remoteVersion = remoteVersion,
                    hasPersistedFile = encryptedFile(spec.key).exists(),
                )
            ) {
                writeEncrypted(spec.key, content)
                val count = countRules(content)
                val now = System.currentTimeMillis()
                dataStore.edit { preferences ->
                    preferences[versionKey(spec.key)] = remoteVersion
                    preferences[updatedKey(spec.key)] = now
                    preferences[ruleCountKey(spec.key)] = count
                }
                anyUpdated = true
            }
        }

        onProgress(BlocklistRefreshState.Applying(progressPercent = 100))

        dataStore.edit { preferences ->
            preferences[INIT_FLAG_KEY] = true
            preferences[STORED_FORMAT_KEY] = STORED_FORMAT
            preferences[LAST_SUCCESSFUL_SYNC_AT_KEY] = syncCompletedAt
        }

        loadEnginesFromDisk()

        // loadEnginesFromDisk already set _metadataFlow.value with accurate per-key isLoaded
        // state derived from actual file reads. Use that as the source of truth rather than
        // overwriting it with the flat global isLoaded flag, which would mark all lists as
        // not-loaded if even one failed to read.
        return if (anyUpdated) {
            BlocklistUpdateResult.Updated(_metadataFlow.value)
        } else {
            BlocklistUpdateResult.AlreadyUpToDate
        }
    }

    /** Downloads the full content of [spec]'s URL, returns `(content, parsedVersion)`. */
    private suspend fun downloadList(spec: ListSpec): Pair<String, String> {
        val request = Request.Builder().url(spec.url).build()
        val rawContent = executeStringRequest(request).use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} for ${spec.url}" }
            response.body.string()
        }
        return rawContent to BlocklistContentParser.deriveVersion(rawContent)
    }

    /**
     * Fetches only the first 500 bytes of [url] via an HTTP Range request to read the
     * version header without downloading the entire list file.
     */
    private suspend fun fetchVersionOnly(spec: ListSpec): String {
        val request = Request.Builder()
            .url(spec.url)
            .header("Range", "bytes=0-500")
            .build()
        val snippet = executeStringRequest(request).use { response ->
            response.body.string()
        }
        return BlocklistContentParser.findDeclaredVersion(snippet)
            ?: downloadList(spec).second
    }

    /** Reads and decrypts all list files, loads engines, returns merged rule lines. */
    private suspend fun loadEnginesFromDisk(): List<String> {
        val adNetworkRules = mutableListOf<String>()
        val cookieNetworkRules = mutableListOf<String>()
        val adCosmeticRules = mutableListOf<String>()
        val cookieCosmeticRules = mutableListOf<String>()
        val loadedKeys = mutableSetOf<String>()

        val prefs = runCatching { dataStore.data.first() }.getOrNull()
        val hasOutdatedFormat = prefs != null && hasOutdatedFormat(prefs)

        for (spec in LISTS) {
            // Stored by an older version with its rules split on spaces. The pieces, such as `p`,
            // would match every address.
            if (hasOutdatedFormat && spec.key == BlocklistKey.ISTILLDONTCARE_COOKIE) continue
            val file = encryptedFile(spec.key)
            if (!file.exists()) continue
            val lines = runCatching { readEncrypted(spec.key) }.getOrNull()
            if (lines == null) {
                // File exists but can't be decrypted. Delete it so the next startup
                // detects it as missing and triggers a re-download via RefreshRequired.
                file.delete()
                continue
            }
            loadedKeys += spec.key
            val isCookieList = spec.category == ListCategory.COOKIE
            val networkRules = if (isCookieList) cookieNetworkRules else adNetworkRules
            val cosmeticRules = if (isCookieList) cookieCosmeticRules else adCosmeticRules
            for (line in lines) {
                val trimmedLine = line.trim()
                when {
                    trimmedLine.isEmpty() || trimmedLine.startsWith('!') || trimmedLine.startsWith('[') -> continue
                    isCosmeticRule(trimmedLine) -> cosmeticRules.add(trimmedLine)
                    else -> networkRules.add(trimmedLine)
                }
            }
        }

        adNetworkRules += loadBundledRules(CUSTOM_NETWORK_RULES_ASSET_PATH)

        // Without the rules for cookie notices: a site may lead through its consent page, and a
        // refused redirect would leave the user in front of nothing.
        adblockEngine.loadRules(adNetworkRules)
        extensionRulesHolder.update(
            ExtensionRules(
                adNetwork = adNetworkRules.joinToString("\n"),
                cookieNetwork = cookieNetworkRules.joinToString("\n"),
                adCosmetic = adCosmeticRules.joinToString("\n"),
                cookieCosmetic = cookieCosmeticRules.joinToString("\n"),
            )
        )
        val allRules = adNetworkRules + cookieNetworkRules + adCosmeticRules + cookieCosmeticRules
        isLoaded = loadedKeys.size == LISTS.size && allRules.isNotEmpty()

        val meta = LISTS.map { spec ->
            if (prefs != null) {
                buildMeta(prefs, spec, isLoaded = true)
            } else {
                BlocklistMeta(
                    key = spec.key,
                    lastUpdated = 0L,
                    version = "",
                    ruleCount = allRules.size,
                    isLoaded = loadedKeys.contains(spec.key),
                )
            }
        }.map { metaItem ->
            metaItem.copy(isLoaded = loadedKeys.contains(metaItem.key))
        }
        _metadataFlow.value = meta

        return allRules
    }

    private fun encryptedFile(key: String): File =
        File(context.filesDir, "blocklists/$key.enc")

    private fun masterKey(): MasterKey =
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

    private fun buildEncryptedFile(file: File): EncryptedFile {
        file.parentFile?.mkdirs()
        return EncryptedFile.Builder(
            context,
            file,
            masterKey(),
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB,
        ).build()
    }

    /**
     * Encrypts [content] and writes it to the destination file for [key].
     *
     * [EncryptedFile] uses the file's absolute path as authenticated associated data (AAD), so
     * writing to a temp file and moving it would cause decryption to fail on the renamed path.
     * Writing directly to the destination ensures encryption and decryption always agree on AAD.
     * If the write fails mid-stream the file is left corrupt; the next startup detects this via a
     * failed read in [loadEnginesFromDisk] and a subsequent refresh re-downloads the list.
     */
    private fun writeEncrypted(key: String, content: String) {
        val destinationFile = encryptedFile(key)
        destinationFile.parentFile?.mkdirs()
        // EncryptedFile.openFileOutput() throws if the file already exists.
        if (destinationFile.exists()) destinationFile.delete()
        buildEncryptedFile(destinationFile).openFileOutput().use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    private fun readEncrypted(key: String): List<String> =
        buildEncryptedFile(encryptedFile(key)).openFileInput().use { input ->
            input.readBytes().toString(Charsets.UTF_8).lines()
        }

    private suspend fun executeStringRequest(request: Request): Response =
        suspendCancellableCoroutine { continuation ->
            val call = httpClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isCancelled) return
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    continuation.resume(response)
                }
            })
        }

    private fun storedVersion(prefs: Preferences, key: String): String =
        prefs[versionKey(key)] ?: ""

    private fun hasOutdatedFormat(prefs: Preferences): Boolean =
        prefs[STORED_FORMAT_KEY] != STORED_FORMAT

    private fun hasAllPersistedLists(): Boolean =
        LISTS.all { spec -> encryptedFile(spec.key).exists() }

    private fun buildMeta(
        prefs: Preferences,
        spec: ListSpec,
        isLoaded: Boolean,
    ): BlocklistMeta = BlocklistMeta(
        key = spec.key,
        lastUpdated = prefs[updatedKey(spec.key)] ?: 0L,
        version = prefs[versionKey(spec.key)] ?: "",
        ruleCount = prefs[ruleCountKey(spec.key)] ?: 0,
        isLoaded = isLoaded,
    )

    private fun countRules(content: String): Int =
        content.lineSequence().count { line ->
            val trimmedLine = line.trim()
            trimmedLine.isNotEmpty() && !trimmedLine.startsWith('!') && !trimmedLine.startsWith('[')
        }

    private fun loadBundledRules(assetPath: String): List<String> =
        runCatching {
            context.assets.open(assetPath).bufferedReader().use { reader ->
                reader.readLines()
            }
        }.getOrDefault(emptyList())

    private fun isCosmeticRule(rule: String): Boolean =
        COSMETIC_SEPARATORS.any(rule::contains)

    private fun versionKey(key: String) = stringPreferencesKey("blocklist_${key}_version")
    private fun updatedKey(key: String) = longPreferencesKey("blocklist_${key}_updated")
    private fun ruleCountKey(key: String) = intPreferencesKey("blocklist_${key}_rulecount")

    private data class ListSpec(
        val key: String,
        val url: String,
        val category: ListCategory,
    )

    private enum class ListCategory {
        ADBLOCK,
        COOKIE,
    }

    companion object {
        private const val CUSTOM_NETWORK_RULES_ASSET_PATH = "blocklists/custom-network-rules.txt"
        private val COSMETIC_SEPARATORS = listOf("##", "#@#", "#?#", "#@?#", "#$#", "#@$#")

        private val LISTS = listOf(
            ListSpec(
                key = BlocklistKey.EASYLIST,
                url = "https://easylist.to/easylist/easylist.txt",
                category = ListCategory.ADBLOCK,
            ),
            ListSpec(
                key = BlocklistKey.EASYPRIVACY,
                url = "https://easylist.to/easylist/easyprivacy.txt",
                category = ListCategory.ADBLOCK,
            ),
            ListSpec(
                key = BlocklistKey.ISTILLDONTCARE_COOKIE,
                url = "https://www.i-dont-care-about-cookies.eu/abp/",
                category = ListCategory.COOKIE,
            ),
            ListSpec(
                key = BlocklistKey.EASYLIST_COOKIE,
                url = "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt",
                category = ListCategory.COOKIE,
            ),
        )

        /** Raised when lists stored by older versions can no longer be used as they are. */
        private const val STORED_FORMAT = 2
        private val STORED_FORMAT_KEY = intPreferencesKey("blocklist_stored_format")

        val INIT_FLAG_KEY = booleanPreferencesKey("blocklist_initialized")
        val LAST_SUCCESSFUL_SYNC_AT_KEY = longPreferencesKey("blocklist_last_successful_sync_at")
    }
}
