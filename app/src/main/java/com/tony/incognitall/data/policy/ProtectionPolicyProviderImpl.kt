package com.tony.incognitall.data.policy

import com.tony.incognitall.domain.model.BackgroundWipeDelay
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-scoped [ProtectionPolicyProvider] backed by the persisted user preferences.
 *
 * The resolved policy is cached in a [MutableStateFlow] so it can be read synchronously from
 * non-suspending lifecycle callbacks. Before [hydrate] completes the flow holds the policy for
 * [ProtectionLevel.default] resolved against the strictest possible preference snapshot, so a
 * read that races startup can never report a weaker posture than the user actually selected.
 *
 * @property userPreferencesRepository Source of the persisted level and adjustable settings.
 * @property resolver Single place where level semantics are defined.
 */
@Singleton
class ProtectionPolicyProviderImpl @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val resolver: ProtectionPolicyResolver,
) : ProtectionPolicyProvider {

    private val hydrationMutex = Mutex()

    private val _policy = MutableStateFlow(
        resolver.resolve(ProtectionLevel.default, STRICTEST_PREFERENCES),
    )

    override val policy: StateFlow<ProtectionPolicy> = _policy.asStateFlow()

    override suspend fun hydrate() = hydrationMutex.withLock {
        _policy.value = readPolicy(userPreferencesRepository.getProtectionLevel())
    }

    override suspend fun previewPolicy(level: ProtectionLevel): ProtectionPolicy =
        hydrationMutex.withLock { readPolicy(level) }

    override suspend fun setLevel(accepted: ProtectionPolicy) = hydrationMutex.withLock {
        userPreferencesRepository.setProtectionLevel(accepted.level)
        _policy.value = accepted
    }

    override suspend fun previewUltraJavaScript(enabled: Boolean): ProtectionPolicy =
        hydrationMutex.withLock {
            val active = _policy.value
            if (active.isJavaScriptUserAdjustable) {
                readPolicy(active.level, ultraJavaScript = enabled)
            } else {
                active
            }
        }

    override suspend fun setUltraJavaScriptEnabled(
        enabled: Boolean,
        accepted: ProtectionPolicy,
    ) = hydrationMutex.withLock {
        userPreferencesRepository.setUltraJavaScriptEnabled(enabled)
        _policy.value = accepted
    }

    override suspend fun refreshPreferences() = hydrationMutex.withLock {
        _policy.value = readPolicy(_policy.value.level)
    }

    /**
     * @param ultraJavaScript Choice to resolve with, or `null` to use the stored one.
     */
    private suspend fun readPolicy(
        level: ProtectionLevel,
        ultraJavaScript: Boolean? = null,
    ): ProtectionPolicy {
        val preferences = runCatching {
            UserProtectionPreferences(
                adblockEnabled = userPreferencesRepository.isAdblockEnabled(),
                cookieBlockingMode = userPreferencesRepository.getCookieBlockingMode(),
                safeBrowsingEnabled = userPreferencesRepository.isSafeBrowsingEnabled(),
                ultraJavaScriptEnabled = userPreferencesRepository.isUltraJavaScriptEnabled(),
                backgroundWipeDelay = userPreferencesRepository.getBackgroundWipeDelay(level),
            )
        }.getOrDefault(STRICTEST_PREFERENCES)
        return resolver.resolve(
            level,
            if (ultraJavaScript == null) preferences
            else preferences.copy(ultraJavaScriptEnabled = ultraJavaScript),
        )
    }

    private companion object {
        /**
         * Fallback used before hydration and when a preference read fails. Every value is the
         * safest option, so a storage error degrades toward more protection, never less.
         */
        val STRICTEST_PREFERENCES = UserProtectionPreferences(
            adblockEnabled = true,
            cookieBlockingMode = CookieBlockingMode.STRICT,
            safeBrowsingEnabled = true,
            ultraJavaScriptEnabled = false,
            backgroundWipeDelay = BackgroundWipeDelay.shortest,
        )
    }
}
