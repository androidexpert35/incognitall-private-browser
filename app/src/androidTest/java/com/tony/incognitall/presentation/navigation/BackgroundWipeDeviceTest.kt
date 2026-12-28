package com.tony.incognitall.presentation.navigation

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.coreui.data.navigation.NavigationManagerImpl
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.repository.ProcessController
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.presentation.notification.SessionNotificationService
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks that a wipe leaves no navigation behind. CoreUI keeps the commands that wait for the
 * activity in memory only, so they are gone if the process ends while the user is still away.
 */
@RunWith(AndroidJUnit4::class)
class BackgroundWipeDeviceTest {

    @Test
    fun aWipeWhileAwayEndsTheProcessWithoutWaitingForTheReturn() {
        val terminations = MutableSharedFlow<SessionTerminationReason>(replay = 1)
        val navigationManager = NavigationManagerImpl()
        val processEnded = CountDownLatch(1)
        val launched = AtomicReference<Activity>()
        val application = ApplicationProvider.getApplicationContext<Application>()
        val replaceDependencies = object : ActivityCallbacks() {
            // Called after the injection and before the content is set.
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity !is MainActivity) return
                launched.set(activity)
                activity.sessionCoordinator =
                    DetachedCoordinator(activity.sessionCoordinator, terminations)
                activity.navigationManager = navigationManager
                activity.processController = object : ProcessController {
                    override fun killCurrentProcess() = processEnded.countDown()
                }
            }
        }
        // Left by an earlier test, the service would answer the removed task with a real wipe.
        application.stopService(Intent(application, SessionNotificationService::class.java))
        application.registerActivityLifecycleCallbacks(replaceDependencies)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.moveToState(Lifecycle.State.CREATED)
                navigationManager.navigate(AppRoutes.settings.createRoute())
                assertThat(processEnded.count).isEqualTo(1)

                terminations.tryEmit(SessionTerminationReason.BACKGROUND_TIMEOUT)

                assertThat(processEnded.await(10, TimeUnit.SECONDS)).isTrue()
                assertThat(launched.get().isFinishing).isTrue()
            }
        } finally {
            application.unregisterActivityLifecycleCallbacks(replaceDependencies)
        }
    }

    /**
     * Keeps this test from causing a real wipe, which would end the test run: it schedules none, and
     * shows no active session, so that the activity does not start the service.
     */
    private class DetachedCoordinator(
        real: SessionCoordinator,
        override val terminationRequests: MutableSharedFlow<SessionTerminationReason>,
    ) : SessionCoordinator by real {
        override val state: StateFlow<SessionState> = MutableStateFlow(SessionState.Idle)
        override fun onAppBackgrounded() = Unit
        override fun onAppForegrounded() = Unit
    }

    private abstract class ActivityCallbacks : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
