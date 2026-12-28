package com.tony.incognitall.domain.usecase

import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import com.tony.incognitall.domain.session.SessionCoordinator
import javax.inject.Inject

/**
 * Requests the single session coordinator to perform an emergency terminal wipe.
 *
 * @property sessionCoordinator Process-scoped owner of the reliable session state machine.
 */
class PanicCloseUseCase @Inject constructor(
    private val sessionCoordinator: SessionCoordinator,
) {

    /**
     * @return Non-sensitive summary after every mandatory cleanup operation has settled.
     */
    suspend operator fun invoke(): SessionWipeResult =
        sessionCoordinator.secureExit(SessionTerminationReason.PANIC_CLOSE)
}
