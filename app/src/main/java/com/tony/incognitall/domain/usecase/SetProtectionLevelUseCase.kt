package com.tony.incognitall.domain.usecase

import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import javax.inject.Inject

/**
 * Switches the browser to [ProtectionLevel] and reconfigures the running engine to match.
 *
 * Browsing data is cleared and every open page is reloaded; [ProtectionPolicyTransition] owns the
 * order of these steps. The level is persisted only once the engine has accepted it.
 *
 * @property protectionPolicyProvider Resolves and stores the active protection policy.
 * @property protectionPolicyTransition Safe path that reconfigures the engine.
 */
class SetProtectionLevelUseCase @Inject constructor(
    private val protectionPolicyProvider: ProtectionPolicyProvider,
    private val protectionPolicyTransition: ProtectionPolicyTransition,
) {
    /**
     * @param level The newly selected protection level.
     * @return [Resource.Success] once the engine enforces [level] and it has been persisted,
     *         [Resource.Error] when the engine rejected the transition. On failure the previous
     *         policy is re-applied and the persisted level is left unchanged.
     */
    suspend operator fun invoke(level: ProtectionLevel): Resource<Unit> =
        protectionPolicyTransition.moveTo(
            resolveTarget = { protectionPolicyProvider.previewPolicy(level) },
            persist = protectionPolicyProvider::setLevel,
        )
}
