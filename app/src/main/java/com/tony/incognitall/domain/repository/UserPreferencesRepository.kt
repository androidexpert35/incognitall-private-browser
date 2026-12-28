package com.tony.incognitall.domain.repository

import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SearchEngine
import kotlinx.coroutines.flow.Flow

/**
 * Persists user-configurable application preferences across sessions.
 *
 * Implementations must store data in the app's private storage and must never
 * include this data in Android Auto-Backup or cloud sync mechanisms.
 */
interface UserPreferencesRepository {

    /**
     * Returns the user's currently selected search engine.
     *
     * Implementations must return [SearchEngine.default] when no preference has been saved.
     */
    suspend fun getSearchEngine(): SearchEngine

    /**
     * Persists [engine] as the user's preferred search engine.
     *
     * @param engine The engine to persist.
     */
    suspend fun saveSearchEngine(engine: SearchEngine)

    /**
     * Returns whether the in-app ad-blocking engine is currently enabled.
     *
     * Defaults to `true` when no preference has been saved.
     */
    suspend fun isAdblockEnabled(): Boolean

    /**
     * Persists whether the ad-blocking engine should be active.
     *
     * @param enabled `true` to enable blocking; `false` to disable it.
     */
    suspend fun setAdblockEnabled(enabled: Boolean)

    /**
     * Hot stream of the current ad-block enabled state.
     *
     * Emits the stored value immediately upon collection and then on every change.
     * Suitable for [com.tony.incognitall.presentation.viewmodel.browser.BrowserViewModel]
     * to update the shield icon without polling.
     */
    fun observeAdblockEnabled(): Flow<Boolean>

    /**
     * Returns the active cookie-blocking policy.
     *
     * Defaults to [CookieBlockingMode.default] when no preference has been saved.
     */
    suspend fun getCookieBlockingMode(): CookieBlockingMode

    /**
     * Persists the cookie-blocking policy.
     *
     * @param mode The policy to apply to the current GeckoView runtime.
     */
    suspend fun setCookieBlockingMode(mode: CookieBlockingMode)

    /**
     * Hot stream of the current cookie-blocking policy.
     *
     * Emits the stored value immediately upon collection and then on every change.
     * Suitable for browser chrome that needs to reflect reduced protection states live.
     */
    fun observeCookieBlockingMode(): Flow<CookieBlockingMode>

    /**
     * Returns whether GeckoView Safe Browsing protection is currently enabled.
     *
     * Defaults to `true` when no preference has been saved.
     */
    suspend fun isSafeBrowsingEnabled(): Boolean

    /**
     * Persists whether GeckoView Safe Browsing protection should be active.
     *
     * @param enabled `true` to enable Safe Browsing; `false` to disable it.
     */
    suspend fun setSafeBrowsingEnabled(enabled: Boolean)

    /**
     * Hot stream of the current Safe Browsing enabled state.
     *
     * Emits the stored value immediately upon collection and then on every change.
     * Suitable for runtime configuration that must react without polling.
     */
    fun observeSafeBrowsingEnabled(): Flow<Boolean>

    /**
     * Returns whether pages may run JavaScript in Ultra ([ProtectionLevel.MAXIMUM]).
     *
     * Defaults to `true` when no preference has been saved, but must return `false` when the
     * preference cannot be read: the user may have turned JavaScript off.
     */
    suspend fun isUltraJavaScriptEnabled(): Boolean

    /**
     * Persists whether pages may run JavaScript in Ultra. The other levels ignore it.
     *
     * @param enabled `true` to allow JavaScript in Ultra; `false` to disable it.
     */
    suspend fun setUltraJavaScriptEnabled(enabled: Boolean)

    /**
     * Returns the delay the user chose for the wipe after leaving the app, at [level].
     *
     * Must return `null`, which means the recommended delay, when nothing is stored or the stored
     * level is not [level], and [BackgroundWipeDelay.shortest] when the choice cannot be read. So
     * the level used when the stored one is unreadable never takes a delay chosen for another.
     *
     * @param level Level the delay is for.
     */
    suspend fun getBackgroundWipeDelay(level: ProtectionLevel): BackgroundWipeDelay?

    /**
     * Persists when the session is wiped after the user leaves the app. The choice lasts until
     * the level changes: [setProtectionLevel] forgets it. [level] is stored with it, in one write.
     *
     * @param level Level the delay was chosen for.
     * @param delay The chosen delay, or `null` for the one recommended for the level.
     */
    suspend fun setBackgroundWipeDelay(level: ProtectionLevel, delay: BackgroundWipeDelay?)

    /**
     * Returns whether the introductory guide was completed once.
     *
     * Must return `true` when the preference cannot be read, so that a storage error does not put
     * the guide in front of the browser at every start.
     */
    suspend fun isGuideCompleted(): Boolean

    /** Remembers that the introductory guide was completed. A session wipe does not forget it. */
    suspend fun markGuideCompleted()

    /**
     * Returns the user's selected protection level.
     *
     * Implementations must return [ProtectionLevel.default] when no preference has been saved,
     * and [ProtectionLevel.strictest] when the saved one cannot be read.
     */
    suspend fun getProtectionLevel(): ProtectionLevel

    /**
     * Persists [level] as the active protection level.
     *
     * @param level The level to persist.
     */
    suspend fun setProtectionLevel(level: ProtectionLevel)

    /**
     * Hot stream of the current protection level.
     *
     * Emits the stored value immediately upon collection and then on every change.
     */
    fun observeProtectionLevel(): Flow<ProtectionLevel>
}
