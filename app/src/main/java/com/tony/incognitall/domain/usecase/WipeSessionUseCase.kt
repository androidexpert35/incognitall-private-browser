package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import com.tony.incognitall.domain.session.SessionCoordinator
import javax.inject.Inject

/**
 * Requests an orderly secure exit through the process-scoped session coordinator.
 *
 * @property sessionCoordinator Owner of the idempotent terminal wipe sequence.
 */
class WipeSessionUseCase @Inject constructor(
    private val sessionCoordinator: SessionCoordinator,
) {

    /**
     * @return Non-sensitive summary after every mandatory cleanup operation has settled.
     */
    suspend operator fun invoke(): SessionWipeResult =
        sessionCoordinator.secureExit(SessionTerminationReason.SECURE_EXIT)
}
