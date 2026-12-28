package com.tony.incognitall.presentation.notification

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import org.junit.Test
import java.util.UUID

/** Verifies what the notification says in each state of the session. */
class SessionNoticeTest {

    private val sessionId = UUID.randomUUID()
    private val oneMinute = BackgroundWipePolicy.After(60_000L)

    @Test
    fun `given the app in front then the notice tells the chosen wipe`() {
        val notice = SessionNotice.from(SessionState.Active(sessionId), oneMinute, null)

        assertThat(notice).isEqualTo(SessionNotice.InUse(oneMinute))
    }

    @Test
    fun `given the app left with a timed wipe then the notice has its deadline`() {
        val notice = SessionNotice.from(SessionState.BackgroundLocked(sessionId, 0L), oneMinute, 60_000L)

        assertThat(notice).isEqualTo(SessionNotice.Left(oneMinute, 60_000L))
    }

    @Test
    fun `given the app left with the wipe turned off then the notice has no deadline`() {
        val notice = SessionNotice.from(
            SessionState.BackgroundLocked(sessionId, 0L),
            BackgroundWipePolicy.Disabled,
            null,
        )

        assertThat(notice).isEqualTo(SessionNotice.Left(BackgroundWipePolicy.Disabled, null))
    }

    @Test
    fun `given a wipe running then done then the notice says so and goes away`() {
        val wiping = SessionState.Wiping(sessionId, SessionTerminationReason.PANIC_CLOSE)
        val wiped = SessionState.Wiped(SessionWipeResult(emptySet()))

        assertThat(SessionNotice.from(wiping, oneMinute, null)).isEqualTo(SessionNotice.Wiping)
        assertThat(SessionNotice.from(wiped, oneMinute, null)).isNull()
    }
}
