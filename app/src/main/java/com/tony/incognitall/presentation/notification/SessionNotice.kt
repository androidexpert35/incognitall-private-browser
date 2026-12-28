package com.tony.incognitall.presentation.notification

import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.SessionState

/** What the notification of the active session tells the user. */
sealed interface SessionNotice {

    /**
     * The app is in front.
     *
     * @property wipePolicy What happens to the session once the user leaves.
     */
    data class InUse(val wipePolicy: BackgroundWipePolicy) : SessionNotice

    /**
     * The user left the app and the session is still there.
     *
     * @property wipePolicy The choice that decides when the session is wiped.
     * @property wipeAtEpochMillis When the wipe is due, or `null` when none is timed.
     */
    data class Left(
        val wipePolicy: BackgroundWipePolicy,
        val wipeAtEpochMillis: Long?,
    ) : SessionNotice

    /** The session is being wiped, so there is nothing left to tap. */
    data object Wiping : SessionNotice

    companion object {
        /**
         * @param state Current state of the session.
         * @param wipePolicy Current choice for the wipe after leaving.
         * @param wipeAtEpochMillis When the wipe is due, or `null` when none is timed.
         * @return The notice to show, or `null` once no session is left.
         */
        fun from(
            state: SessionState,
            wipePolicy: BackgroundWipePolicy,
            wipeAtEpochMillis: Long?,
        ): SessionNotice? = when (state) {
            SessionState.Idle,
            is SessionState.Starting,
            is SessionState.Active -> InUse(wipePolicy)
            is SessionState.BackgroundLocked -> Left(wipePolicy, wipeAtEpochMillis)
            is SessionState.Wiping -> Wiping
            is SessionState.Wiped -> null
        }
    }
}
