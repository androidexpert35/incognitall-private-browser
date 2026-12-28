package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import javax.inject.Inject

/**
 * Applies the active protection policy to the running browser engine.
 *
 * Every persisted privacy setting reaches the engine through the resolved
 * [com.tony.incognitall.domain.model.ProtectionPolicy], never directly: a setting the active
 * protection level locks must not be applied from its stored value, or a level change could be
 * silently overridden by a stale preference.
 *
 * Failures are non-fatal — callers should wrap this in [runCatching] so a storage error does not
 * prevent session startup.
 *
 * @property protectionPolicyTransition Serializes this with level changes, so neither can overwrite
 *           the other's engine settings.
 */
class ApplyPersistedEngineSettingsUseCase @Inject constructor(
    private val protectionPolicyTransition: ProtectionPolicyTransition,
) {
    /**
     * Re-reads the user-adjustable preferences, resolves them against the active level, and
     * applies the result to the browser engine.
     */
    suspend operator fun invoke() = protectionPolicyTransition.reapplyPersisted()
}
