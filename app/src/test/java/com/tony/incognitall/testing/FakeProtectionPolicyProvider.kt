package com.tony.incognitall.testing

import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory [ProtectionPolicyProvider] backed by the real [ProtectionPolicyResolver].
 *
 * Using the production resolver rather than a hand-written policy keeps every test honest: a
 * level's semantics can only change in one place, and tests cannot accidentally assert against
 * a posture the application would never produce.
 *
 * When [repository] is supplied, user-adjustable settings are re-read from it on every
 * hydrate/refresh, exactly as the production implementation does. Tests that toggle a setting
 * and expect it to reach the engine must use that form; otherwise [preferences] is a fixed
 * snapshot.
 *
 * @property preferences Fallback settings used when no [repository] is supplied.
 * @property repository Optional real preference source for round-trip behaviour.
 */
class FakeProtectionPolicyProvider(
    initialLevel: ProtectionLevel = ProtectionLevel.default,
    var preferences: UserProtectionPreferences = UserProtectionPreferences(
        adblockEnabled = true,
        cookieBlockingMode = CookieBlockingMode.default,
        safeBrowsingEnabled = true,
        ultraJavaScriptEnabled = true,
        backgroundWipeDelay = null,
    ),
    private val repository: UserPreferencesRepository? = null,
) : ProtectionPolicyProvider {

    private val resolver = ProtectionPolicyResolver()

    private val _policy = MutableStateFlow(resolver.resolve(initialLevel, preferences))

    override val policy: StateFlow<ProtectionPolicy> = _policy.asStateFlow()

    /** Number of times [hydrate] has been invoked, for startup-ordering assertions. */
    var hydrateCount: Int = 0
        private set

    override suspend fun hydrate() {
        hydrateCount++
        _policy.value = resolver.resolve(_policy.value.level, readPreferences())
    }

    override suspend fun previewPolicy(level: ProtectionLevel): ProtectionPolicy =
        resolver.resolve(level, readPreferences())

    override suspend fun setLevel(accepted: ProtectionPolicy) {
        _policy.value = accepted
    }

    override suspend fun previewUltraJavaScript(enabled: Boolean): ProtectionPolicy =
        if (_policy.value.isJavaScriptUserAdjustable) {
            resolver.resolve(
                _policy.value.level,
                readPreferences().copy(ultraJavaScriptEnabled = enabled),
            )
        } else {
            _policy.value
        }

    override suspend fun setUltraJavaScriptEnabled(
        enabled: Boolean,
        accepted: ProtectionPolicy,
    ) {
        repository?.setUltraJavaScriptEnabled(enabled)
        preferences = preferences.copy(ultraJavaScriptEnabled = enabled)
        _policy.value = accepted
    }

    override suspend fun refreshPreferences() {
        _policy.value = resolver.resolve(_policy.value.level, readPreferences())
    }

    private suspend fun readPreferences(): UserProtectionPreferences {
        val source = repository ?: return preferences
        return UserProtectionPreferences(
            adblockEnabled = source.isAdblockEnabled(),
            cookieBlockingMode = source.getCookieBlockingMode(),
            safeBrowsingEnabled = source.isSafeBrowsingEnabled(),
            ultraJavaScriptEnabled = source.isUltraJavaScriptEnabled(),
            backgroundWipeDelay = source.getBackgroundWipeDelay(_policy.value.level),
        )
    }
}
