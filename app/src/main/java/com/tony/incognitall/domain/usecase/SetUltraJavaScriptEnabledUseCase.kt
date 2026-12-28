package com.tony.incognitall.domain.usecase

import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import javax.inject.Inject

/**
 * Stores whether pages may run JavaScript in Ultra, the only level that offers the choice.
 *
 * While Ultra is active this changes the engine, so it follows the same path as a level change:
 * browsing data is cleared and every open page is reloaded. At any other level the choice is only
 * stored, for the next time Ultra is selected.
 *
 * @property protectionPolicyProvider Resolves and stores the active protection policy.
 * @property protectionPolicyTransition Safe path that reconfigures the engine.
 */
class SetUltraJavaScriptEnabledUseCase @Inject constructor(
    private val protectionPolicyProvider: ProtectionPolicyProvider,
    private val protectionPolicyTransition: ProtectionPolicyTransition,
) {
    /**
     * @param enabled `true` to let pages run JavaScript in Ultra.
     * @return [Resource.Success] once the choice is stored and, in Ultra, enforced;
     *         [Resource.Error] when it could not be. On failure the previous choice stays active.
     */
    suspend operator fun invoke(enabled: Boolean): Resource<Unit> =
        protectionPolicyTransition.moveTo(
            resolveTarget = { protectionPolicyProvider.previewUltraJavaScript(enabled) },
            persist = { accepted ->
                protectionPolicyProvider.setUltraJavaScriptEnabled(enabled, accepted)
            },
        )
}
