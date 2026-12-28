package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Verifies that the Ultra JavaScript switch follows the same safe path as a level change, and
 * that the two cannot leave the published policy and the engine disagreeing.
 */
class SetUltraJavaScriptEnabledUseCaseTest {

    @Test
    fun `given ultra when javascript is turned off then it is enforced before data is cleared`() = runTest {
        val engine = RecordingPolicyEngine()
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.MAXIMUM)

        val result = useCase(provider, engine)(false)

        assertThat(result).isInstanceOf(Resource.Success::class.java)
        assertThat(engine.events).containsExactly(
            "applyProtectionPolicy:MAXIMUM",
            "clearBrowsingData",
            "reloadActiveSessions",
        ).inOrder()
        assertThat(engine.lastPolicy?.javaScriptEnabled).isFalse()
        assertThat(provider.policy.value).isEqualTo(engine.lastPolicy)
    }

    @Test
    fun `given ultra without javascript when it is allowed then data is cleared first`() = runTest {
        val engine = RecordingPolicyEngine()
        val provider = ultraWithoutJavaScript()

        useCase(provider, engine)(true)

        assertThat(engine.events).containsExactly(
            "clearBrowsingData",
            "applyProtectionPolicy:MAXIMUM",
            "reloadActiveSessions",
        ).inOrder()
        assertThat(provider.policy.value.javaScriptEnabled).isTrue()
    }

    @Test
    fun `given another level when the choice changes then it is stored without touching the engine`() = runTest {
        for (level in listOf(ProtectionLevel.PRIVATE, ProtectionLevel.HARDENED)) {
            val engine = RecordingPolicyEngine()
            val provider = FakeProtectionPolicyProvider(initialLevel = level)

            useCase(provider, engine)(false)

            assertThat(engine.events).isEmpty()
            assertThat(provider.policy.value.javaScriptEnabled).isTrue()
            assertThat(provider.previewPolicy(ProtectionLevel.MAXIMUM).javaScriptEnabled).isFalse()
        }
    }

    @Test
    fun `given the engine rejects the change then the previous choice stays active`() = runTest {
        val engine = RecordingPolicyEngine(failOnApply = true)
        val provider = ultraWithoutJavaScript()

        val result = useCase(provider, engine)(true)

        assertThat(result).isInstanceOf(Resource.Error::class.java)
        assertThat(provider.policy.value.javaScriptEnabled).isFalse()
        assertThat(engine.restoredPolicies.map { it.javaScriptEnabled }).containsExactly(false)
        assertThat(engine.events).doesNotContain("reloadActiveSessions")
    }

    @Test
    fun `given the choice cannot be stored then the engine is restored and pages are not reloaded`() = runTest {
        val engine = RecordingPolicyEngine()
        val provider = ultraWithoutJavaScript()
        val previous = provider.policy.value

        val result = ProtectionPolicyTransition(provider, engine).moveTo(
            resolveTarget = { provider.previewUltraJavaScript(true) },
            persist = { error("storage is full") },
        )

        assertThat(result).isInstanceOf(Resource.Error::class.java)
        assertThat(engine.lastPolicy).isEqualTo(previous)
        assertThat(provider.policy.value).isEqualTo(previous)
        assertThat(engine.events).doesNotContain("reloadActiveSessions")
    }

    @Test
    fun `given a queued change when its caller is cancelled then it still reaches the engine`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val engine = RecordingPolicyEngine(onApply = { gate.await() })
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.PRIVATE)
        val transition = ProtectionPolicyTransition(provider, engine)

        launch { SetProtectionLevelUseCase(provider, transition)(ProtectionLevel.HARDENED) }
        runCurrent()
        val queued = launch { ApplyPersistedEngineSettingsUseCase(transition)() }
        runCurrent()
        provider.preferences = provider.preferences.copy(safeBrowsingEnabled = false)
        queued.cancel()
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertThat(engine.lastPolicy?.safeBrowsingEnabled).isFalse()
        assertThat(provider.policy.value).isEqualTo(engine.lastPolicy)
    }

    @Test
    fun `given a running level change when the choice changes then the engine and policy still agree`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val engine = RecordingPolicyEngine(onApply = { gate.await() })
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.PRIVATE)
        val transition = ProtectionPolicyTransition(provider, engine)

        launch { SetProtectionLevelUseCase(provider, transition)(ProtectionLevel.MAXIMUM) }
        runCurrent()
        launch { SetUltraJavaScriptEnabledUseCase(provider, transition)(false) }
        launch { ApplyPersistedEngineSettingsUseCase(transition)() }
        runCurrent()
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertThat(engine.lastPolicy?.level).isEqualTo(ProtectionLevel.MAXIMUM)
        assertThat(engine.lastPolicy?.javaScriptEnabled).isFalse()
        assertThat(provider.policy.value).isEqualTo(engine.lastPolicy)
    }

    @Test
    fun `given a started change when its caller is cancelled then it still completes`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val engine = RecordingPolicyEngine(onApply = { gate.await() })
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.MAXIMUM)

        val job = launch { useCase(provider, engine)(false) }
        runCurrent()
        job.cancel()
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertThat(engine.lastPolicy?.javaScriptEnabled).isFalse()
        assertThat(provider.policy.value).isEqualTo(engine.lastPolicy)
        assertThat(engine.events).contains("reloadActiveSessions")
    }

    private fun useCase(provider: FakeProtectionPolicyProvider, engine: RecordingPolicyEngine) =
        SetUltraJavaScriptEnabledUseCase(provider, ProtectionPolicyTransition(provider, engine))

    private suspend fun ultraWithoutJavaScript() =
        FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.MAXIMUM)
            .apply { setUltraJavaScriptEnabled(false, previewUltraJavaScript(false)) }
}
