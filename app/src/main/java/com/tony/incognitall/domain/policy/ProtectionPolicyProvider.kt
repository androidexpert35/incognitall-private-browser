package com.tony.incognitall.domain.policy

import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import kotlinx.coroutines.flow.StateFlow

/**
 * Process-scoped holder of the resolved [ProtectionPolicy].
 *
 * Implementations must expose a **synchronously readable** current value: the session
 * coordinator reads the background-wipe policy from the non-suspending
 * [com.tony.incognitall.domain.session.SessionCoordinator.onAppBackgrounded] callback and cannot
 * await a DataStore read there.
 */
interface ProtectionPolicyProvider {

    /**
     * Live policy snapshot. Emits the hydrated value immediately on collection and again after
     * every level change or user-preference change the active level leaves adjustable.
     */
    val policy: StateFlow<ProtectionPolicy>

    /**
     * Loads the persisted level and preferences into [policy].
     *
     * Must run during startup cleanup, before the Gecko runtime is created, so the very first
     * page load already reflects the selected level. Safe to call repeatedly.
     */
    suspend fun hydrate()

    /**
     * Resolves the policy [level] would produce, without persisting or publishing anything.
     *
     * Used by the level-change transition so the engine can be reconfigured *before* the new
     * level is stored: persisting first would let a failed transition leave the UI advertising
     * a protection the engine is not enforcing.
     *
     * @param level The level to preview.
     * @return The policy to hand to [setLevel] once the engine enforces it.
     */
    suspend fun previewPolicy(level: ProtectionLevel): ProtectionPolicy

    /**
     * Persists the level of [accepted] and publishes [accepted] as [policy].
     *
     * The value is stored only after the caller-side transition succeeds, so a failed transition
     * cannot leave the UI advertising a level the engine is not enforcing.
     *
     * @param accepted The previewed policy that the engine now enforces.
     */
    suspend fun setLevel(accepted: ProtectionPolicy)

    /**
     * Resolves the policy the active level would have with [enabled] as the stored Ultra
     * JavaScript choice, without persisting or publishing anything.
     *
     * At a level that does not offer the choice, the result is the active policy.
     *
     * @param enabled The Ultra JavaScript choice to preview.
     * @return The policy to hand to [setUltraJavaScriptEnabled] once the engine enforces it.
     */
    suspend fun previewUltraJavaScript(enabled: Boolean): ProtectionPolicy

    /**
     * Persists whether pages may run JavaScript in Ultra and publishes [accepted] as [policy].
     *
     * Like [setLevel], call this only after the engine has accepted the previewed policy.
     *
     * @param enabled The newly selected Ultra JavaScript choice.
     * @param accepted The previewed policy that the engine now enforces.
     */
    suspend fun setUltraJavaScriptEnabled(enabled: Boolean, accepted: ProtectionPolicy)

    /**
     * Re-reads the user-owned preferences and republishes [policy] without changing the level.
     *
     * Called after the user toggles a setting the active level leaves adjustable.
     */
    suspend fun refreshPreferences()
}
