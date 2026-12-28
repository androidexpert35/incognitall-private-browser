package com.tony.incognitall.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.tony.coreui.domain.resource.Resource
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.policy.ProtectionPolicyProvider
import com.tony.incognitall.domain.policy.ProtectionPolicyTransition
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.testing.FakeProtectionPolicyProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Verifies the ordering guarantees of a protection-level transition.
 *
 * The order is a security property, not an implementation detail: relaxing a control before
 * clearing the data collected under the stricter level would carry that data into the weaker
 * posture.
 */
class SetProtectionLevelUseCaseTest {

    @Test
    fun `given upgrade when level changes then policy is applied before data is cleared`() = runTest {
        val engine = RecordingPolicyEngine()
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.PRIVATE)

        val result = useCase(provider, engine)(ProtectionLevel.MAXIMUM)

        assertThat(result).isInstanceOf(Resource.Success::class.java)
        assertThat(engine.events).containsExactly(
            "applyProtectionPolicy:MAXIMUM",
            "clearBrowsingData",
            "reloadActiveSessions",
        ).inOrder()
        assertThat(provider.policy.value.level).isEqualTo(ProtectionLevel.MAXIMUM)
    }

    @Test
    fun `given downgrade when level changes then data is cleared before controls are relaxed`() = runTest {
        val engine = RecordingPolicyEngine()
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.MAXIMUM)

        val result = useCase(provider, engine)(ProtectionLevel.PRIVATE)

        assertThat(result).isInstanceOf(Resource.Success::class.java)
        assertThat(engine.events).containsExactly(
            "clearBrowsingData",
            "applyProtectionPolicy:PRIVATE",
            "reloadActiveSessions",
        ).inOrder()
    }

    @Test
    fun `given engine failure when level changes then previous policy is restored and level is unchanged`() = runTest {
        val engine = RecordingPolicyEngine(failOnApply = true)
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.PRIVATE)

        val result = useCase(provider, engine)(ProtectionLevel.HARDENED)

        assertThat(result).isInstanceOf(Resource.Error::class.java)
        // The persisted level must never advertise a posture the engine refused to enter.
        assertThat(provider.policy.value.level).isEqualTo(ProtectionLevel.PRIVATE)
        assertThat(engine.restoredPolicies.map { it.level }).containsExactly(ProtectionLevel.PRIVATE)
    }

    @Test
    fun `given the active level when reselected then the transition is skipped entirely`() = runTest {
        val engine = RecordingPolicyEngine()
        val provider = FakeProtectionPolicyProvider(initialLevel = ProtectionLevel.HARDENED)

        val result = useCase(provider, engine)(ProtectionLevel.HARDENED)

        assertThat(result).isInstanceOf(Resource.Success::class.java)
        assertThat(engine.events).isEmpty()
    }

    private fun useCase(provider: ProtectionPolicyProvider, engine: BrowserEngine) =
        SetProtectionLevelUseCase(provider, ProtectionPolicyTransition(provider, engine))
}

/**
 * Records the engine steps of a policy change in order.
 *
 * @property failOnApply Rejects the first policy.
 * @property onApply Runs inside every accepted policy change, to suspend or interleave it.
 */
internal class RecordingPolicyEngine(
    private val failOnApply: Boolean = false,
    private val onApply: suspend (ProtectionPolicy) -> Unit = {},
) : BrowserEngine {
    override val canGoBack: Boolean = false
    override val pageState: Flow<BrowserTab> = emptyFlow()
    override val contextMenuTarget: StateFlow<ContextMenuTarget?> = MutableStateFlow(null)
    override val isFullScreen: StateFlow<Boolean> = MutableStateFlow(false)
    override val isDynamicToolbarVisible: StateFlow<Boolean> = MutableStateFlow(true)

    val events = mutableListOf<String>()

    /** Policies applied through the failure-recovery path rather than the normal transition. */
    val restoredPolicies = mutableListOf<ProtectionPolicy>()

    /** Last accepted policy, which is the one a real engine would be enforcing. */
    var lastPolicy: ProtectionPolicy? = null
        private set

    private var hasFailed = false

    override fun initialize() = Unit
    override fun navigate(url: String) = Unit
    override fun goBack() = Unit
    override fun goForward() = Unit
    override fun reload() = Unit
    override fun stopLoading() = Unit
    override suspend fun closeSessions() = Unit
    override suspend fun shutdown() = Unit
    override fun exitFullScreen() = Unit
    override fun clearContextMenuTarget() = Unit
    override fun applyCookieBlocking(mode: CookieBlockingMode) = Unit
    override fun setAdblockEnabled(enabled: Boolean) = Unit
    override fun setSafeBrowsingEnabled(enabled: Boolean) = Unit
    override fun setTopContentInset(devicePx: Int) = Unit

    override suspend fun clearBrowsingData() {
        events += "clearBrowsingData"
    }

    override suspend fun applyProtectionPolicy(policy: ProtectionPolicy) {
        if (failOnApply && !hasFailed) {
            hasFailed = true
            error("engine rejected the policy")
        }
        if (hasFailed) {
            restoredPolicies += policy
            return
        }
        events += "applyProtectionPolicy:${policy.level.name}"
        lastPolicy = policy
        onApply(policy)
    }

    override fun reloadActiveSessions() {
        events += "reloadActiveSessions"
    }
}
