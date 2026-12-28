package com.tony.incognitall.presentation.notification

import android.app.Notification
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the notification Android receives for each notice. */
@RunWith(AndroidJUnit4::class)
class SessionNotificationFactoryTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val factory = SessionNotificationFactory(context)
    private val fiveMinutes = BackgroundWipePolicy.After(5 * 60_000L)

    @Test
    fun everyNoticeStaysOffTheLockScreen() {
        listOf(
            SessionNotice.InUse(fiveMinutes),
            SessionNotice.Left(fiveMinutes, 1L),
            SessionNotice.Wiping,
        ).forEach { notice ->
            assertThat(factory.create(notice).visibility).isEqualTo(Notification.VISIBILITY_SECRET)
        }
    }

    @Test
    fun appInFrontTellsTheChosenDelayWithoutCountdown() {
        val notification = factory.create(SessionNotice.InUse(fiveMinutes))

        assertThat(notification.bigText()).contains(
            context.resources.getQuantityString(
                R.plurals.session_notification_wipe_after_minutes, 5, 5,
            ),
        )
        assertThat(notification.countsDown()).isFalse()
        assertThat(notification.contentIntent).isNotNull()
        assertThat(notification.actions).isNull()
    }

    @Test
    fun appLeftCountsDownToTheWipeAndOffersTheWayBack() {
        val notification = factory.create(SessionNotice.Left(fiveMinutes, WIPE_AT))

        assertThat(notification.countsDown()).isTrue()
        assertThat(notification.`when`).isEqualTo(WIPE_AT)
        assertThat(notification.actions).hasLength(1)
    }

    @Test
    fun wipeTurnedOffSaysSoWithoutCountdown() {
        val notification =
            factory.create(SessionNotice.Left(BackgroundWipePolicy.Disabled, null))

        assertThat(notification.bigText())
            .contains(context.getString(R.string.session_notification_wipe_never))
        assertThat(notification.countsDown()).isFalse()
    }

    @Test
    fun runningWipeCannotBeTapped() {
        assertThat(factory.create(SessionNotice.Wiping).contentIntent).isNull()
    }

    private fun Notification.bigText(): String =
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()

    private fun Notification.countsDown(): Boolean =
        extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) &&
            extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)

    private companion object {
        const val WIPE_AT = 1_900_000_000_000L
    }
}
