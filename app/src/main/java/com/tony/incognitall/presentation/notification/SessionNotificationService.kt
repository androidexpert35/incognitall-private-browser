package com.tony.incognitall.presentation.notification

import android.app.ActivityManager
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tony.incognitall.di.qualifier.MainDispatcher
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.repository.ProcessController
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.domain.usecase.PanicCloseUseCase
import com.tony.incognitall.domain.usecase.WipeSessionUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Shows the notification of the active session for as long as the session exists.
 *
 * As a foreground service it also keeps Android from freezing the app in the background, which
 * would stop the timer that wipes the session.
 */
@AndroidEntryPoint
class SessionNotificationService : Service() {

    @Inject
    internal lateinit var sessionCoordinator: SessionCoordinator

    @Inject
    internal lateinit var protectionPolicyProvider: ProtectionPolicyProvider

    @Inject
    internal lateinit var panicCloseUseCase: PanicCloseUseCase

    @Inject
    internal lateinit var wipeSessionUseCase: WipeSessionUseCase

    @Inject
    internal lateinit var processController: ProcessController

    @Inject
    internal lateinit var notificationFactory: SessionNotificationFactory

    @Inject
    @MainDispatcher
    internal lateinit var mainDispatcher: CoroutineDispatcher

    private val scope: CoroutineScope by lazy(LazyThreadSafetyMode.NONE) {
        CoroutineScope(SupervisorJob() + mainDispatcher)
    }

    private val wipeWakeLock: PowerManager.WakeLock? by lazy(LazyThreadSafetyMode.NONE) {
        getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            ?.apply { setReferenceCounted(false) }
    }

    override fun onCreate() {
        super.onCreate()
        notificationFactory.createChannel()
        scope.launch { notices().collect(::showNotice) }
        scope.launch {
            combine(
                sessionCoordinator.state,
                sessionCoordinator.scheduledWipeAtEpochMillis,
                ::Pair,
            ).collect { (state, wipeAt) -> updateWakeLock(state, wipeAt) }
        }
        scope.launch {
            sessionCoordinator.terminationRequests.collect { closeApp() }
        }
    }

    /** Shows the notification, or wipes the session when the user tapped it. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_WIPE) {
            scope.launch { panicCloseUseCase() }
        } else {
            // Android requires a notification for every start, also when the session is just gone.
            val notice = currentNotice()
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notificationFactory.create(notice ?: SessionNotice.Wiping),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                },
            )
            if (notice == null) hideNotice()
        }
        // A new process has no session to show.
        return START_NOT_STICKY
    }

    /**
     * Wipes the session when the user swipes the app away. Without this service Android would end
     * the process; with it, the session would survive with no window.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        scope.launch { wipeSessionUseCase() }
    }

    override fun onDestroy() {
        scope.cancel()
        wipeWakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notices(): Flow<SessionNotice?> = combine(
        sessionCoordinator.state,
        protectionPolicyProvider.policy,
        sessionCoordinator.scheduledWipeAtEpochMillis,
    ) { state, policy, wipeAt ->
        SessionNotice.from(state, policy.backgroundWipePolicy, wipeAt)
    }.distinctUntilChanged()

    private fun currentNotice(): SessionNotice? = SessionNotice.from(
        state = sessionCoordinator.state.value,
        wipePolicy = protectionPolicyProvider.policy.value.backgroundWipePolicy,
        wipeAtEpochMillis = sessionCoordinator.scheduledWipeAtEpochMillis.value,
    )

    private fun showNotice(notice: SessionNotice?) {
        if (notice == null) {
            hideNotice()
            return
        }
        getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, notificationFactory.create(notice))
    }

    /**
     * Leaves the service alive: after a wipe it still has to close the app, and after a failed
     * startup Android stops it on its own.
     */
    private fun hideNotice() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    /**
     * Keeps the processor awake while a wipe is due or running: the timer stands still while the
     * phone sleeps, and the session would outlive the time shown.
     */
    private fun updateWakeLock(state: SessionState, wipeAtEpochMillis: Long?) {
        val wakeLock = wipeWakeLock ?: return
        when {
            wipeAtEpochMillis != null -> {
                val remaining = (wipeAtEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                wakeLock.acquire(remaining + WIPE_MARGIN_MILLIS)
            }
            // Also reached with no timer before it, when the wipe is immediate.
            state is SessionState.Wiping -> wakeLock.acquire(WIPE_MARGIN_MILLIS)
            state is SessionState.Wiped -> Unit
            wakeLock.isHeld -> wakeLock.release()
        }
    }

    /** Ends the app after a wipe also when its activity no longer exists. */
    private fun closeApp() {
        getSystemService(ActivityManager::class.java)?.appTasks
            ?.forEach { task -> runCatching { task.finishAndRemoveTask() } }
        hideNotice()
        stopSelf()
        processController.killCurrentProcess()
    }

    companion object {
        private const val ACTION_WIPE = "com.tony.incognitall.action.WIPE_SESSION"
        private const val NOTIFICATION_ID = 1
        private const val WAKE_LOCK_TAG = "IncognitAll:SessionWipe"

        /** Time for the wipe itself to finish once its timer has elapsed. */
        private const val WIPE_MARGIN_MILLIS = 60_000L

        /**
         * Shows the notification of the active session. Call it while the app is in front:
         * Android refuses to start the service from the background.
         *
         * @param context Any context of the app.
         */
        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SessionNotificationService::class.java),
            )
        }

        /**
         * @param context Any context of the app.
         * @return The explicit intent that wipes the session and closes the app.
         */
        internal fun wipeIntent(context: Context): Intent =
            Intent(context, SessionNotificationService::class.java).setAction(ACTION_WIPE)
    }
}
