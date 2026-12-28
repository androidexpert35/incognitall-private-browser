package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Exposes the active protection policy to the presentation layer.
 *
 * @property protectionPolicyProvider Holder of the resolved policy for the active level.
 */
class ObserveProtectionPolicyUseCase @Inject constructor(
    private val protectionPolicyProvider: ProtectionPolicyProvider,
) {
    /** @return Hot stream of the resolved policy, starting with the current value. */
    operator fun invoke(): StateFlow<ProtectionPolicy> = protectionPolicyProvider.policy
}
