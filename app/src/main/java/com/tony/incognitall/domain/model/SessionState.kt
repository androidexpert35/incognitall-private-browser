package com.tony.incognitall.domain.model

import java.util.UUID

/**
 * Describes the complete process-scoped private browsing session lifecycle.
 *
 * Transitions are coordinated by
 * [com.tony.incognitall.domain.session.SessionCoordinator] and are terminal after [Wiped].
 */
sealed interface SessionState {

    /** No startup cleanup or browser runtime creation has begun in this process. */
    data object Idle : SessionState

    /**
     * Startup residue cleanup is running and Gecko has not been created yet.
     *
     * @property previousSessionClosedCleanly Marker read before this session was marked open,
     *           or `null` on the first launch or when the marker could not be read.
     */
    data class Starting(
        val previousSessionClosedCleanly: Boolean?,
    ) : SessionState

    /**
     * A session key and at least one private Gecko session are active.
     *
     * @property sessionId Opaque in-memory identifier that is never persisted.
     */
    data class Active(
        val sessionId: UUID,
    ) : SessionState

    /**
     * The app is backgrounded while a bounded secure-wipe timer is active.
     *
     * @property sessionId Opaque identifier of the suspended active session.
     * @property lockedAtEpochMillis Wall-clock time at which the app entered the background.
     */
    data class BackgroundLocked(
        val sessionId: UUID,
        val lockedAtEpochMillis: Long,
    ) : SessionState

    /**
     * Terminal cleanup is attempting every mandatory wipe step.
     *
     * @property sessionId Opaque identifier of the session being destroyed, if one existed.
     * @property reason Trigger that requested terminal cleanup.
     */
    data class Wiping(
        val sessionId: UUID?,
        val reason: SessionTerminationReason,
    ) : SessionState

    /**
     * Every mandatory wipe step has either completed or reported a failure.
     *
     * @property result Non-sensitive summary of failed cleanup steps.
     */
    data class Wiped(
        val result: SessionWipeResult,
    ) : SessionState
}
