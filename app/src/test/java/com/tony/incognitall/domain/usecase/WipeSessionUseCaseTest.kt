package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import com.tony.incognitall.domain.session.SessionCoordinator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Verifies orderly secure-exit delegation to the single session coordinator. */
class WipeSessionUseCaseTest {

    @Test
    fun `given orderly wipe when invoked then coordinator receives secure exit reason`() = runTest {
        val coordinator = RecordingOrderlySessionCoordinator()

        val result = WipeSessionUseCase(coordinator).invoke()

        assertThat(result.completedCleanly).isTrue()
        assertThat(coordinator.reasons).containsExactly(SessionTerminationReason.SECURE_EXIT)
    }
}

private class RecordingOrderlySessionCoordinator : SessionCoordinator {
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Idle)
    private val mutableMarker = MutableStateFlow<Boolean?>(null)
    private val mutableRequests = MutableSharedFlow<SessionTerminationReason>()
    val reasons = mutableListOf<SessionTerminationReason>()

    override val state: StateFlow<SessionState> = mutableState
    override val previousSessionClosedCleanly: StateFlow<Boolean?> = mutableMarker
    override val terminationRequests: SharedFlow<SessionTerminationReason> = mutableRequests
    override val scheduledWipeAtEpochMillis: StateFlow<Long?> = MutableStateFlow(null)
    override suspend fun prepareForStartup(): Resource<Unit> = Resource.Success(Unit)
    override suspend fun activate(): Resource<SessionState.Active> = Resource.Error()
    override fun onAppBackgrounded() = Unit
    override fun onAppForegrounded() = Unit

    override suspend fun secureExit(reason: SessionTerminationReason): SessionWipeResult {
        reasons += reason
        return SessionWipeResult()
    }
}
