package com.tony.incognitall.presentation.viewmodel.settings

import androidx.compose.runtime.Immutable
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.model.TextSize
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Immutable render state for the settings screen.
 *
 * @property selectedSearchEngine The engine currently active as the user's preference.
 * @property blocklistMeta Metadata snapshot for each managed blocklist (version, rule count,
 *           last-updated timestamp). Kept in sync reactively via [SettingsViewModel]'s
 *           metadata flow observer.
 * @property isUpdatingLists `true` while a manual "Update lists" refresh is in progress.
 * @property isAdblockEnabled Whether the in-app ad-blocking engine is currently active.
 * @property cookieBlockingMode The currently selected cookie-blocking policy.
 * @property isSafeBrowsingEnabled Whether GeckoView Safe Browsing is currently active.
 * @property protectionLevel The active user-selected protection level.
 * @property previewedProtectionLevel Level looked at but not applied, or `null` while the level
 *           in use is shown.
 * @property isApplyingProtectionLevel `true` while a level or JavaScript change is reconfiguring
 *           the engine.
 * @property levelPreviews What each level would enforce with the current settings; empty until
 *           read.
 * @property pendingJavaScriptEnabled JavaScript choice awaiting confirmation, or `null`.
 * @property textSizePercent Size of page text.
 * @property listsStatus Result of the last manual update of the lists, or `null`.
 * @property failureMessage A change that failed and has not been shown yet, or `null`.
 * @property backgroundWipePolicy When the session is wiped after leaving the app, or `null` until
 *           read.
 * @property isAdblockLocked `true` when the active level owns the adblock setting.
 * @property isCookieBlockingLocked `true` when the active level owns the cookie policy.
 */
@Immutable
data class SettingsUiState(
    val selectedSearchEngine: SearchEngine = SearchEngine.default,
    val blocklistMeta: ImmutableList<BlocklistMeta> = persistentListOf(),
    val isUpdatingLists: Boolean = false,
    val isAdblockEnabled: Boolean = true,
    val cookieBlockingMode: CookieBlockingMode = CookieBlockingMode.default,
    val isSafeBrowsingEnabled: Boolean = true,
    val protectionLevel: ProtectionLevel = ProtectionLevel.default,
    val previewedProtectionLevel: ProtectionLevel? = null,
    val levelPreviews: ImmutableMap<ProtectionLevel, ProtectionPolicy> = persistentMapOf(),
    val pendingJavaScriptEnabled: Boolean? = null,
    val textSizePercent: Int = TextSize.DEFAULT,
    val listsStatus: String? = null,
    val failureMessage: String? = null,
    val isApplyingProtectionLevel: Boolean = false,
    val backgroundWipePolicy: BackgroundWipePolicy? = null,
    val isAdblockLocked: Boolean = false,
    val isCookieBlockingLocked: Boolean = false,
) {
    /** The level the protection page shows: the previewed one, else the one in use. */
    val shownProtectionLevel: ProtectionLevel
        get() = previewedProtectionLevel ?: protectionLevel

    /** The stored JavaScript choice of Ultra, or `null` until read. */
    val isUltraJavaScriptEnabled: Boolean?
        get() = levelPreviews[ProtectionLevel.MAXIMUM]?.javaScriptEnabled

    /**
     * Copies the level-derived fields out of [policy] so the screen shows exactly what the
     * engine enforces, including the values a locked level overrides.
     *
     * @param policy The resolved policy for the active level.
     */
    fun withPolicy(policy: ProtectionPolicy): SettingsUiState = copy(
        protectionLevel = policy.level,
        isAdblockEnabled = policy.adblockEnabled,
        isSafeBrowsingEnabled = policy.safeBrowsingEnabled,
        cookieBlockingMode = policy.cookieBlockingMode,
        backgroundWipePolicy = policy.backgroundWipePolicy,
        isAdblockLocked = !policy.isAdblockUserAdjustable,
        isCookieBlockingLocked = !policy.isCookieBlockingUserAdjustable,
    )
}
