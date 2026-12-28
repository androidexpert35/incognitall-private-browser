package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.security.SessionKeyManager
import java.util.UUID
import javax.inject.Inject

/**
 * Starts a fresh private browsing session using Gecko's internally consistent native identity.
 *
 * The active protection level is hydrated and applied to the runtime **before** the Gecko
 * session is opened, so the very first page load already runs under the selected level rather
 * than under a default posture that is corrected a moment later.
 *
 * @property sessionKeyManager Source of the ephemeral AES-256 session encryption key.
 * @property browserEngine Browser runtime that creates a native private Gecko session.
 * @property protectionPolicyProvider Resolves the policy for the persisted protection level.
 */
class StartSessionUseCase @Inject constructor(
    private val sessionKeyManager: SessionKeyManager,
    private val browserEngine: BrowserEngine,
    private val protectionPolicyProvider: ProtectionPolicyProvider,
) {

    /**
     * Executes the session-start sequence:
     *
     * 1. Generate a fresh ephemeral session key.
     * 2. Hydrate the persisted protection level and its user-adjustable settings.
     * 3. Apply the resolved policy to the Gecko runtime.
     * 4. Open the private session, then re-apply the policy so the newly created session
     *    inherits the level's per-session settings.
     *
     * @return [SessionState.Active] for the newly started incognito session.
     */
    suspend operator fun invoke(): SessionState.Active {
        sessionKeyManager.generateKey().close()

        protectionPolicyProvider.hydrate()
        val policy = protectionPolicyProvider.policy.value

        browserEngine.applyProtectionPolicy(policy)
        browserEngine.initialize()
        browserEngine.applyProtectionPolicy(policy)

        return SessionState.Active(sessionId = UUID.randomUUID())
    }
}
