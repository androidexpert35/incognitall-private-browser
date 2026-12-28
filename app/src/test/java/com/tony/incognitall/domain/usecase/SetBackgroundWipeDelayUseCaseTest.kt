package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.presentation.viewmodel.settings.FakeSettingsPreferencesRepository
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SetBackgroundWipeDelayUseCaseTest {

    private val preferences = FakeSettingsPreferencesRepository()
    private val provider = FakeProtectionPolicyProvider(repository = preferences)

    @Test
    fun `given an engine that refuses everything when a delay is chosen then it still applies`() = runTest {
        val engine = RecordingPolicyEngine(failOnApply = true)

        useCase(engine)(ProtectionLevel.PRIVATE, BackgroundWipeDelay.THIRTY_MINUTES)

        assertThat(provider.policy.value.backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.THIRTY_MINUTES.policy)
        assertThat(engine.events).isEmpty()
    }

    @Test
    fun `given the level changed meanwhile when a delay is stored then it is refused`() = runTest {
        val useCase = useCase(RecordingPolicyEngine())
        provider.setLevel(provider.previewPolicy(ProtectionLevel.HARDENED))

        val result = runCatching { useCase(ProtectionLevel.PRIVATE, BackgroundWipeDelay.NEVER) }

        assertThat(result.isFailure).isTrue()
        assertThat(preferences.backgroundWipeDelay).isNull()
        assertThat(provider.policy.value.backgroundWipePolicy)
            .isEqualTo(BackgroundWipeDelay.ONE_MINUTE.policy)
    }

    private fun useCase(engine: RecordingPolicyEngine) = SetBackgroundWipeDelayUseCase(
        userPreferencesRepository = preferences,
        protectionPolicyTransition = ProtectionPolicyTransition(provider, engine),
    )
}
