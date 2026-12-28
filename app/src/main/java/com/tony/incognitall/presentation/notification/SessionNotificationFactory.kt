package com.tony.incognitall.presentation.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.presentation.ui.theme.Wipe
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Builds the notification that reminds the user of the active session.
 *
 * It never contains browsing data and is hidden on the lock screen.
 */
class SessionNotificationFactory @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    /** Creates the silent notification channel. Safe to call repeatedly. */
    fun createChannel() {
        val channel = NotificationChannelCompat
            .Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.session_notification_channel))
            .setDescription(context.getString(R.string.session_notification_channel_description))
            .setShowBadge(false)
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    /**
     * @param notice What to tell the user.
     * @return The notification for [notice]. Tapping it wipes the session, unless a wipe is running.
     */
    fun create(notice: SessionNotice): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_session_notification)
            .setColor(Wipe.toArgb())
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setLocalOnly(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
        when (notice) {
            is SessionNotice.InUse -> builder.setSessionText(
                title = R.string.session_notification_active_title,
                tap = R.string.session_notification_active_tap,
                wipePolicy = notice.wipePolicy,
            )
            is SessionNotice.Left -> {
                builder.setSessionText(
                    title = R.string.session_notification_left_title,
                    tap = R.string.session_notification_left_tap,
                    wipePolicy = notice.wipePolicy,
                )
                builder.addAction(
                    0,
                    context.getString(R.string.session_notification_return),
                    returnIntent(),
                )
                notice.wipeAtEpochMillis?.let { wipeAt ->
                    builder.setShowWhen(true)
                        .setWhen(wipeAt)
                        .setUsesChronometer(true)
                        .setChronometerCountDown(true)
                }
            }
            SessionNotice.Wiping -> builder.setContentTitle(
                context.getString(R.string.session_notification_wiping_title),
            )
        }
        return builder.build()
    }

    private fun NotificationCompat.Builder.setSessionText(
        title: Int,
        tap: Int,
        wipePolicy: BackgroundWipePolicy,
    ) {
        val tapText = context.getString(tap)
        setContentTitle(context.getString(title))
        setContentText(tapText)
        setStyle(
            NotificationCompat.BigTextStyle().bigText("$tapText\n${wipeText(wipePolicy)}"),
        )
        setContentIntent(wipeIntent())
    }

    private fun wipeText(wipePolicy: BackgroundWipePolicy): String = when (wipePolicy) {
        BackgroundWipePolicy.Immediate ->
            context.getString(R.string.session_notification_wipe_immediately)
        BackgroundWipePolicy.Disabled ->
            context.getString(R.string.session_notification_wipe_never)
        is BackgroundWipePolicy.After -> {
            val minutes = TimeUnit.MILLISECONDS.toMinutes(wipePolicy.timeoutMillis).toInt()
            context.resources.getQuantityString(
                R.plurals.session_notification_wipe_after_minutes,
                minutes,
                minutes,
            )
        }
    }

    private fun wipeIntent(): PendingIntent = PendingIntent.getService(
        context,
        0,
        SessionNotificationService.wipeIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Mirrors the intent of the launcher, so the open task comes back instead of a new one. */
    private fun returnIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val CHANNEL_ID = "active_session"
    }
}
