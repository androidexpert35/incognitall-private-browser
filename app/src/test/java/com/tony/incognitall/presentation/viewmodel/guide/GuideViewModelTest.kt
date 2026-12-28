package com.tony.incognitall.presentation.viewmodel.guide

import com.google.common.truth.Truth.assertThat
import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.model.SessionTerminationReason
import com.tony.incognitall.domain.model.SessionWipeResult
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.domain.usecase.CompleteGuideUseCase
import com.tony.incognitall.domain.usecase.GetGuideStartUseCase
import com.tony.incognitall.domain.usecase.PreviewProtectionLevelsUseCase
import com.tony.incognitall.domain.usecase.RecordingPolicyEngine
import com.tony.incognitall.domain.usecase.SetBackgroundWipeDelayUseCase
import com.tony.incognitall.domain.usecase.SetProtectionLevelUseCase
import com.tony.incognitall.presentation.viewmodel.settings.FakeNavigationManager
import com.tony.incognitall.presentation.viewmodel.settings.FakeSettingsPreferencesRepository
import com.tony.incognitall.presentation.viewmodel.settings.FakeSettingsStringResolver
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.UUID

/** Verifies when the guide is due, what it suggests, and when its choices take effect. */
@OptIn(ExperimentalCoroutinesApi::class)
class GuideViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val preferences = FakeSettingsPreferencesRepository().apply { guideCompleted = false }
    private val coordinator = FakeGuideSessionCoordinator()
    private val navigation = FakeNavigationManager()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `given a new install when opened then hardened is suggested and nothing is applied`() = runTest(dispatcher) {
        val engine = RecordingPolicyEngine()
        val viewModel = createViewModel(engine)
        advanceUntilIdle()

        assertThat(viewModel.state.isFirstRun).isTrue()
        assertThat(viewModel.state.selectedLevel).isEqualTo(ProtectionLevel.HARDENED)
        assertThat(viewModel.state.selectedWipePolicy)
            .isEqualTo(BackgroundWipeDelay.ONE_MINUTE.policy)
        assertThat(engine.events).isEmpty()
    }

    @Test
    fun `given ultra already in use when first opened then it is not lowered`() = runTest(dispatcher) {
        preferences.storedLevel = ProtectionLevel.MAXIMUM
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertThat(viewModel.state.selectedLevel).isEqualTo(ProtectionLevel.MAXIMUM)
        viewModel.onEvent(GuideUiEvent.RecommendedRequested)
        assertThat(viewModel.state.selectedLevel).isEqualTo(ProtectionLevel.MAXIMUM)
    }

    @Test
    fun `given the guide was completed when opened again then it starts from the level in use`() = runTest(dispatcher) {
        preferences.guideCompleted = true
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertThat(viewModel.state.isFirstRun).isFalse()
        assertThat(viewModel.state.selectedLevel).isEqualTo(ProtectionLevel.PRIVATE)
    }

    @Test
    fun `given the recommended choices when confirmed then they are applied and the guide ends`() = runTest(dispatcher) {
        val policyProvider = FakeProtectionPolicyProvider(repository = preferences)
        val viewModel = createViewModel(policyProvider = policyProvider)
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.RecommendedRequested)
        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()

        assertThat(policyProvider.policy.value.level).isEqualTo(ProtectionLevel.HARDENED)
        assertThat(preferences.guideCompleted).isTrue()
        assertThat(viewModel.state.isFirstRun).isFalse()
        assertThat(navigation.backCount).isEqualTo(0)
    }

    @Test
    fun `given the session is still starting when confirmed then the choices wait for it`() = runTest(dispatcher) {
        coordinator.mutableState.value = SessionState.Starting(null)
        val engine = RecordingPolicyEngine()
        val viewModel = createViewModel(engine)
        runCurrent()

        viewModel.onEvent(GuideUiEvent.RecommendedRequested)
        viewModel.onEvent(GuideUiEvent.NextRequested)
        runCurrent()
        assertThat(engine.events).isEmpty()
        assertThat(viewModel.state.isApplying).isTrue()
        // The startup may need the user, for example without network, so the browser shows.
        assertThat(viewModel.state.coversBrowser).isFalse()
        assertThat(preferences.guideCompleted).isFalse()

        coordinator.mutableState.value = SessionState.Active(UUID.randomUUID())
        advanceUntilIdle()
        assertThat(engine.events).contains("applyProtectionPolicy:HARDENED")
        assertThat(preferences.guideCompleted).isTrue()
    }

    @Test
    fun `given the engine refuses when confirmed then the guide stays and says so`() = runTest(dispatcher) {
        val viewModel = createViewModel(RecordingPolicyEngine(failOnApply = true))
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.RecommendedRequested)
        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()

        assertThat(viewModel.state.coversBrowser).isTrue()
        assertThat(viewModel.state.isFirstRun).isTrue()
        assertThat(viewModel.state.isApplying).isFalse()
        assertThat(viewModel.state.failureMessage).isNotNull()
        assertThat(preferences.guideCompleted).isFalse()
    }

    @Test
    fun `given the engine refuses the level when the wipe was turned off then the wipe stays on`() = runTest(dispatcher) {
        val viewModel = createViewModel(RecordingPolicyEngine(failOnApply = true))
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.WipeDelaySelected(BackgroundWipeDelay.NEVER))
        viewModel.onEvent(GuideUiEvent.StepRequested(GuideStep.READY))
        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()

        assertThat(viewModel.state.failureMessage).isNotNull()
        assertThat(preferences.backgroundWipeDelay).isNull()
    }

    @Test
    fun `given a delay was chosen when another level is selected then its recommended delay returns`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.WipeDelaySelected(BackgroundWipeDelay.THIRTY_MINUTES))
        viewModel.onEvent(GuideUiEvent.LevelSelected(ProtectionLevel.HARDENED))
        assertThat(viewModel.state.selectedWipePolicy)
            .isEqualTo(BackgroundWipeDelay.THIRTY_MINUTES.policy)

        viewModel.onEvent(GuideUiEvent.LevelSelected(ProtectionLevel.PRIVATE))
        assertThat(viewModel.state.selectedWipePolicy)
            .isEqualTo(BackgroundWipeDelay.FIVE_MINUTES.policy)
    }

    @Test
    fun `given a new level and a delay when confirmed then both are applied`() = runTest(dispatcher) {
        val policyProvider = FakeProtectionPolicyProvider(repository = preferences)
        val viewModel = createViewModel(policyProvider = policyProvider)
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.WipeDelaySelected(BackgroundWipeDelay.THIRTY_MINUTES))
        viewModel.onEvent(GuideUiEvent.StepRequested(GuideStep.READY))
        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()

        assertThat(policyProvider.policy.value.level).isEqualTo(ProtectionLevel.HARDENED)
        assertThat(policyProvider.policy.value.backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.THIRTY_MINUTES.policy)
    }

    @Test
    fun `given a delay chosen in ultra when another level is selected then it is dropped`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.LevelSelected(ProtectionLevel.MAXIMUM))
        assertThat(viewModel.state.selectedWipePolicy).isEqualTo(BackgroundWipePolicy.Immediate)
        viewModel.onEvent(GuideUiEvent.WipeDelaySelected(BackgroundWipeDelay.NEVER))
        assertThat(viewModel.state.selectedWipePolicy).isEqualTo(BackgroundWipePolicy.Disabled)

        viewModel.onEvent(GuideUiEvent.LevelSelected(ProtectionLevel.HARDENED))
        assertThat(viewModel.state.selectedWipePolicy)
            .isEqualTo(BackgroundWipeDelay.ONE_MINUTE.policy)
    }

    @Test
    fun `given only the wipe changes in a later visit then the open session is kept`() = runTest(dispatcher) {
        preferences.guideCompleted = true
        val engine = RecordingPolicyEngine()
        val viewModel = createViewModel(engine)
        advanceUntilIdle()

        viewModel.onEvent(GuideUiEvent.WipeDelaySelected(BackgroundWipeDelay.NEVER))
        assertThat(viewModel.state.selectedWipePolicy).isEqualTo(BackgroundWipePolicy.Disabled)
        assertThat(viewModel.state.endsSession).isFalse()
        viewModel.onEvent(GuideUiEvent.StepRequested(GuideStep.READY))
        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()

        assertThat(preferences.backgroundWipeDelay).isEqualTo(BackgroundWipeDelay.NEVER)
        assertThat(engine.events).doesNotContain("clearBrowsingData")
        assertThat(engine.events).doesNotContain("reloadActiveSessions")
        // The screen leaves when it is in front: a command sent from here could expire before that.
        assertThat(viewModel.state.hasFinished).isTrue()
        assertThat(navigation.backCount).isEqualTo(0)

        // A second tap while the page is leaving must do nothing.
        val finished = viewModel.state
        viewModel.onEvent(GuideUiEvent.NextRequested)
        viewModel.onEvent(GuideUiEvent.BackRequested)
        advanceUntilIdle()
        assertThat(viewModel.state).isEqualTo(finished)
        assertThat(navigation.backCount).isEqualTo(0)
    }

    @Test
    fun `given a later visit fails when confirmed again then it ends only the second time`() = runTest(dispatcher) {
        preferences.guideCompleted = true
        val engine = RecordingPolicyEngine(failOnApply = true)
        val viewModel = createViewModel(engine)
        advanceUntilIdle()
        viewModel.onEvent(GuideUiEvent.LevelSelected(ProtectionLevel.MAXIMUM))
        viewModel.onEvent(GuideUiEvent.StepRequested(GuideStep.READY))
        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()
        assertThat(viewModel.state.hasFinished).isFalse()
        assertThat(viewModel.state.isApplying).isFalse()
        assertThat(viewModel.state.failureMessage).isNotNull()

        viewModel.onEvent(GuideUiEvent.NextRequested)
        advanceUntilIdle()
        assertThat(viewModel.state.hasFinished).isTrue()
    }

    @Test
    fun `given the first page when going back then only a later visit is left`() = runTest(dispatcher) {
        val firstRun = createViewModel()
        advanceUntilIdle()
        firstRun.onEvent(GuideUiEvent.BackRequested)
        assertThat(navigation.backCount).isEqualTo(0)

        preferences.guideCompleted = true
        val laterVisit = createViewModel()
        advanceUntilIdle()
        laterVisit.onEvent(GuideUiEvent.BackRequested)
        assertThat(navigation.backCount).isEqualTo(1)
    }

    private val GuideViewModel.state: GuideUiState
        get() = checkNotNull(uiState.value.data)

    private fun createViewModel(
        engine: RecordingPolicyEngine = RecordingPolicyEngine(),
        policyProvider: FakeProtectionPolicyProvider =
            FakeProtectionPolicyProvider(repository = preferences),
    ): GuideViewModel {
        val transition = ProtectionPolicyTransition(policyProvider, engine)
        return GuideViewModel(
            getGuideStartUseCase = GetGuideStartUseCase(preferences),
            previewProtectionLevelsUseCase = PreviewProtectionLevelsUseCase(policyProvider),
            protectionPolicyResolver = ProtectionPolicyResolver(),
            completeGuideUseCase = CompleteGuideUseCase(
                sessionCoordinator = coordinator,
                protectionPolicyProvider = policyProvider,
                setBackgroundWipeDelayUseCase =
                    SetBackgroundWipeDelayUseCase(preferences, transition),
                setProtectionLevelUseCase = SetProtectionLevelUseCase(policyProvider, transition),
                userPreferencesRepository = preferences,
            ),
            navigationManager = navigation,
            stringResolver = FakeSettingsStringResolver(),
        )
    }
}

private class FakeGuideSessionCoordinator : SessionCoordinator {
    val mutableState = MutableStateFlow<SessionState>(SessionState.Active(UUID.randomUUID()))

    override val state: StateFlow<SessionState> = mutableState
    override val previousSessionClosedCleanly: StateFlow<Boolean?> = MutableStateFlow(null)
    override val terminationRequests: SharedFlow<SessionTerminationReason> = MutableSharedFlow()
    override val scheduledWipeAtEpochMillis: StateFlow<Long?> = MutableStateFlow(null)
    override suspend fun prepareForStartup(): Resource<Unit> = Resource.Success(Unit)
    override suspend fun activate(): Resource<SessionState.Active> = Resource.Error()
    override fun onAppBackgrounded() = Unit
    override fun onAppForegrounded() = Unit
    override suspend fun secureExit(reason: SessionTerminationReason) = SessionWipeResult()
}
