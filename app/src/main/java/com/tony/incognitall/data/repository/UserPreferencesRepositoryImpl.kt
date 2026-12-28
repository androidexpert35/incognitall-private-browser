package com.tony.incognitall.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tony.incognitall.di.qualifier.IoDispatcher
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Persists user preferences in a Preferences DataStore stored under [noBackupFilesDir].
 *
 * The DataStore file is excluded from Android Auto-Backup because it is created via
 * [PreferenceDataStoreFactory] with a path inside [Context.noBackupFilesDir] — see
 * [com.tony.incognitall.di.PreferencesModule] for the factory setup.
 *
 * @property dataStore Singleton DataStore instance provided by [com.tony.incognitall.di.PreferencesModule].
 * @property ioDispatcher Dispatcher used to offload DataStore I/O off the main thread.
 */
class UserPreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : UserPreferencesRepository {

    /**
     * @return The persisted [SearchEngine], or [SearchEngine.default] if none has been saved yet
     *         or if the stored key cannot be resolved (e.g. after a data migration).
     */
    override suspend fun getSearchEngine(): SearchEngine = withContext(ioDispatcher) {
        runCatching {
            val prefs = dataStore.data.first()
            val key = prefs[SEARCH_ENGINE_KEY] ?: return@runCatching SearchEngine.default
            SearchEngine.fromKey(key)
        }.getOrElse { SearchEngine.default }
    }

    override suspend fun saveSearchEngine(engine: SearchEngine): Unit = withContext(ioDispatcher) {
        dataStore.edit { prefs ->
            prefs[SEARCH_ENGINE_KEY] = engine.key
        }
    }

    override suspend fun isAdblockEnabled(): Boolean = withContext(ioDispatcher) {
        runCatching { dataStore.data.first()[ADBLOCK_ENABLED_KEY] }.getOrNull() ?: true
    }

    override suspend fun setAdblockEnabled(enabled: Boolean): Unit = withContext(ioDispatcher) {
        dataStore.edit { prefs -> prefs[ADBLOCK_ENABLED_KEY] = enabled }
    }

    override fun observeAdblockEnabled(): Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[ADBLOCK_ENABLED_KEY] ?: true }

    override suspend fun getCookieBlockingMode(): CookieBlockingMode = withContext(ioDispatcher) {
        runCatching {
            val key = dataStore.data.first()[COOKIE_BLOCKING_MODE_KEY]
                ?: return@runCatching CookieBlockingMode.default
            CookieBlockingMode.fromKey(key)
        }.getOrElse { CookieBlockingMode.default }
    }

    override suspend fun setCookieBlockingMode(mode: CookieBlockingMode): Unit =
        withContext(ioDispatcher) {
            dataStore.edit { prefs -> prefs[COOKIE_BLOCKING_MODE_KEY] = mode.name }
        }

    override fun observeCookieBlockingMode(): Flow<CookieBlockingMode> =
        dataStore.data.map { prefs ->
            val key = prefs[COOKIE_BLOCKING_MODE_KEY] ?: return@map CookieBlockingMode.default
            CookieBlockingMode.fromKey(key)
        }

    override suspend fun isSafeBrowsingEnabled(): Boolean = withContext(ioDispatcher) {
        runCatching { dataStore.data.first()[SAFE_BROWSING_ENABLED_KEY] }.getOrNull() ?: true
    }

    override suspend fun setSafeBrowsingEnabled(enabled: Boolean): Unit = withContext(ioDispatcher) {
        dataStore.edit { prefs -> prefs[SAFE_BROWSING_ENABLED_KEY] = enabled }
    }

    override fun observeSafeBrowsingEnabled(): Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[SAFE_BROWSING_ENABLED_KEY] ?: true }

    override suspend fun isUltraJavaScriptEnabled(): Boolean = withContext(ioDispatcher) {
        runCatching { dataStore.data.first()[ULTRA_JAVASCRIPT_ENABLED_KEY] ?: true }
            .getOrDefault(false)
    }

    override suspend fun setUltraJavaScriptEnabled(enabled: Boolean): Unit =
        withContext(ioDispatcher) {
            dataStore.edit { prefs -> prefs[ULTRA_JAVASCRIPT_ENABLED_KEY] = enabled }
        }

    override suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay? =
        withContext(ioDispatcher) {
            runCatching {
                // Level and delay come from one snapshot, and the raw name is compared: an unknown
                // one falls back to the strictest level, which must not take this delay.
                val prefs = dataStore.data.first()
                val storedLevel = prefs[PROTECTION_LEVEL_KEY] ?: ProtectionLevel.default.name
                if (storedLevel != level.name) return@runCatching null
                val stored = prefs[BACKGROUND_WIPE_DELAY_KEY] ?: return@runCatching null
                BackgroundWipeDelay.valueOf(stored)
            }.getOrDefault(BackgroundWipeDelay.shortest)
        }

    override suspend fun setBackgroundWipeDelay(
        level: ProtectionLevel,
        delay: BackgroundWipeDelay?,
    ): Unit =
        withContext(ioDispatcher) {
            dataStore.edit { prefs ->
                prefs[PROTECTION_LEVEL_KEY] = level.name
                if (delay == null) {
                    prefs.remove(BACKGROUND_WIPE_DELAY_KEY)
                } else {
                    prefs[BACKGROUND_WIPE_DELAY_KEY] = delay.name
                }
            }
        }

    override suspend fun isGuideCompleted(): Boolean = withContext(ioDispatcher) {
        runCatching { dataStore.data.first()[GUIDE_COMPLETED_KEY] ?: false }.getOrDefault(true)
    }

    override suspend fun markGuideCompleted(): Unit = withContext(ioDispatcher) {
        dataStore.edit { prefs -> prefs[GUIDE_COMPLETED_KEY] = true }
    }

    override suspend fun getProtectionLevel(): ProtectionLevel = withContext(ioDispatcher) {
        runCatching {
            val key = dataStore.data.first()[PROTECTION_LEVEL_KEY]
                ?: return@runCatching ProtectionLevel.default
            ProtectionLevel.fromKey(key)
        }.getOrElse { ProtectionLevel.strictest }
    }

    override suspend fun setProtectionLevel(level: ProtectionLevel): Unit =
        withContext(ioDispatcher) {
            dataStore.edit { prefs ->
                // In one write, so that a long delay can never reach a level it was not chosen for.
                if (prefs[PROTECTION_LEVEL_KEY] != level.name) prefs.remove(BACKGROUND_WIPE_DELAY_KEY)
                prefs[PROTECTION_LEVEL_KEY] = level.name
            }
        }

    override fun observeProtectionLevel(): Flow<ProtectionLevel> =
        dataStore.data.map { prefs ->
            val key = prefs[PROTECTION_LEVEL_KEY] ?: return@map ProtectionLevel.default
            ProtectionLevel.fromKey(key)
        }

    internal companion object {
        /**
         * Replaces a damaged file, which can no longer be read or written. What the user had
         * chosen is lost, so every value starts from the most protective one.
         */
        fun afterCorruption(): Preferences = preferencesOf(
            PROTECTION_LEVEL_KEY to ProtectionLevel.strictest.name,
            COOKIE_BLOCKING_MODE_KEY to CookieBlockingMode.STRICT.name,
            ADBLOCK_ENABLED_KEY to true,
            SAFE_BROWSING_ENABLED_KEY to true,
            ULTRA_JAVASCRIPT_ENABLED_KEY to false,
        )

        private val SEARCH_ENGINE_KEY      = stringPreferencesKey("search_engine")
        private val ADBLOCK_ENABLED_KEY    = booleanPreferencesKey("adblock_enabled")
        private val COOKIE_BLOCKING_MODE_KEY = stringPreferencesKey("cookie_blocking_mode")
        private val SAFE_BROWSING_ENABLED_KEY = booleanPreferencesKey("safe_browsing_enabled")
        private val ULTRA_JAVASCRIPT_ENABLED_KEY = booleanPreferencesKey("ultra_javascript_enabled")
        private val BACKGROUND_WIPE_DELAY_KEY = stringPreferencesKey("background_wipe_delay")
        private val GUIDE_COMPLETED_KEY = booleanPreferencesKey("guide_completed")

        /** Holds the enum name, not the displayed one: PRIVATE is "Daily", MAXIMUM is "Ultra". */
        private val PROTECTION_LEVEL_KEY = stringPreferencesKey("protection_level")
    }
}
