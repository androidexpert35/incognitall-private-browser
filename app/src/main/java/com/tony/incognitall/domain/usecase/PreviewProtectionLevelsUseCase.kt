package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import javax.inject.Inject

/**
 * Describes what every protection level would enforce with the user's current settings, so a
 * level can be looked at before it is applied. Nothing is changed.
 *
 * @property protectionPolicyProvider Resolves the policy of a level without applying it.
 */
class PreviewProtectionLevelsUseCase @Inject constructor(
    private val protectionPolicyProvider: ProtectionPolicyProvider,
) {
    /** @return The policy of each level. */
    suspend operator fun invoke(): Map<ProtectionLevel, ProtectionPolicy> =
        ProtectionLevel.entries.associateWith { protectionPolicyProvider.previewPolicy(it) }
}
