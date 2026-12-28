package com.tony.incognitall.domain.model

/**
 * Snapshot of the persisted, user-owned protection settings.
 *
 * Only the slots a [ProtectionLevel] leaves adjustable reach the resolved [ProtectionPolicy];
 * the rest are overridden by the level. Keeping them in one value type means a new preference
 * cannot be silently forgotten by a level that should have locked it.
 *
 * @property adblockEnabled Persisted in-app blocking-engine flag.
 * @property cookieBlockingMode Persisted third-party cookie policy.
 * @property safeBrowsingEnabled Persisted Gecko Safe Browsing flag.
 * @property ultraJavaScriptEnabled Persisted choice to let pages run JavaScript in Ultra
 *           ([ProtectionLevel.MAXIMUM]). The other levels ignore it.
 * @property backgroundWipeDelay Persisted choice for the wipe after leaving the app, or `null` to
 *           use the delay recommended for the level.
 */
data class UserProtectionPreferences(
    val adblockEnabled: Boolean,
    val cookieBlockingMode: CookieBlockingMode,
    val safeBrowsingEnabled: Boolean,
    val ultraJavaScriptEnabled: Boolean,
    val backgroundWipeDelay: BackgroundWipeDelay?,
)
