package com.tony.incognitall.domain.policy

import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.domain.resource.ResourceError
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.repository.BrowserEngine
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one safe path for moving the running engine from one [ProtectionPolicy] to another.
 *
 * ## Ordering
 * When the new policy **relaxes** any protection, browsing data collected under the stricter
 * posture is cleared *before* the weaker controls are applied, so nothing gathered under the
 * stronger posture survives into the weaker one. When it only **tightens** protections, data is
 * cleared *after* the new controls are in force.
 *
 * The choice is persisted only once the engine has accepted the new configuration. Open pages are
 * reloaded last, because Gecko setting changes do not affect already-rendered documents and a
 * page must never be reloaded under a policy that is then rolled back.
 *
 * ## Concurrency
 * Process-scoped, so that every policy change made during a session is serialized: two
 * interleaved changes could otherwise publish a policy that the engine is not enforcing. For the
 * same reason a requested change runs to its end when the requesting screen is closed. Only
 * session startup applies the policy directly, before the user can change anything.
 *
 * @property protectionPolicyProvider Resolves and stores the active protection policy.
 * @property browserEngine Runtime the resolved policy is applied to.
 */
@Singleton
class ProtectionPolicyTransition @Inject constructor(
    private val protectionPolicyProvider: ProtectionPolicyProvider,
    private val browserEngine: BrowserEngine,
) {
    private val mutex = Mutex()

    /**
     * Moves the engine to the policy [resolveTarget] returns, then stores the choice.
     *
     * If the target equals the active policy the engine, the browsing data, and the open pages
     * are left alone and only [persist] runs.
     *
     * @param resolveTarget Resolves the wanted policy without persisting or publishing it.
     * @param persist Stores the choice and publishes the policy the engine accepted, which it
     *        receives. It must not resolve the policy again: a preference changed in the
     *        meantime would be published without being enforced.
     * @return [Resource.Success] once the engine enforces the target and the choice is stored,
     *         [Resource.Error] wrapping a [ResourceError.ServiceError] otherwise. On failure the
     *         previous policy is re-applied.
     */
    suspend fun moveTo(
        resolveTarget: suspend () -> ProtectionPolicy,
        persist: suspend (accepted: ProtectionPolicy) -> Unit,
    ): Resource<Unit> = serialized {
        val previous = protectionPolicyProvider.policy.value
        runCatching {
            val target = resolveTarget()
            val isEngineChange = target != previous
            if (isEngineChange) {
                val isRelaxing = previous.isRelaxedBy(target)
                if (isRelaxing) browserEngine.clearBrowsingData()
                browserEngine.applyProtectionPolicy(target)
                if (!isRelaxing) browserEngine.clearBrowsingData()
            }
            persist(target)
            isEngineChange
        }.fold(
            onSuccess = { isEngineChange ->
                if (isEngineChange) browserEngine.reloadActiveSessions()
                Resource.Success(Unit)
            },
            onFailure = {
                // Restore the posture the user actually had; the stored choice never moved.
                runCatching { browserEngine.applyProtectionPolicy(previous) }
                Resource.Error(
                    ResourceError.ServiceError(
                        message = "Protection policy could not be applied",
                        errorCode = "PROTECTION_POLICY_APPLY_FAILED",
                    )
                )
            },
        )
    }

    /**
     * Re-reads the user-adjustable preferences and applies the result to the engine, without
     * clearing data or reloading pages.
     */
    suspend fun reapplyPersisted() = serialized {
        protectionPolicyProvider.refreshPreferences()
        browserEngine.applyProtectionPolicy(protectionPolicyProvider.policy.value)
    }

    /**
     * Stores a preference the engine does not use and publishes the policy that follows from it.
     *
     * @param level Level the preference was chosen for.
     * @param store Stores the preference.
     * @throws IllegalStateException if another level is in use by now; nothing is stored then.
     */
    suspend fun storeForLevel(level: ProtectionLevel, store: suspend () -> Unit) = serialized {
        check(protectionPolicyProvider.policy.value.level == level) { "The level has changed" }
        store()
        protectionPolicyProvider.refreshPreferences()
    }

    /** Runs [block] when its turn comes, even if the caller is cancelled meanwhile. */
    private suspend fun <T> serialized(block: suspend () -> T): T =
        withContext(NonCancellable) { mutex.withLock { block() } }
}
