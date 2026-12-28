package com.tony.incognitall.domain.policy

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.FingerprintingProtectionMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.TabManagerState
import com.tony.incognitall.domain.model.UserProtectionPreferences
import org.junit.Test

/**
 * Locks down the protection-level matrix.
 *
 * These assertions are the executable form of the protection-level table. A level's
 * behaviour cannot drift without a deliberate change here.
 */
class ProtectionPolicyResolverTest {

    private val resolver = ProtectionPolicyResolver()

    private val permissivePreferences = UserProtectionPreferences(
        adblockEnabled = false,
        cookieBlockingMode = CookieBlockingMode.DISABLED,
        safeBrowsingEnabled = false,
        ultraJavaScriptEnabled = true,
        backgroundWipeDelay = null,
    )

    @Test
    fun `given private level when resolved then user preferences are honoured verbatim`() {
        val policy = resolver.resolve(ProtectionLevel.PRIVATE, permissivePreferences)

        assertThat(policy.adblockEnabled).isFalse()
        assertThat(policy.cookieBlockingMode).isEqualTo(CookieBlockingMode.DISABLED)
        assertThat(policy.isAdblockUserAdjustable).isTrue()
        assertThat(policy.isCookieBlockingUserAdjustable).isTrue()
    }

    @Test
    fun `given private level when resolved then pre-phase-3 browsing capabilities are unchanged`() {
        val policy = resolver.resolve(ProtectionLevel.PRIVATE, permissivePreferences)

        assertThat(policy.javaScriptEnabled).isTrue()
        assertThat(policy.webGlEnabled).isTrue()
        assertThat(policy.webRtcEnabled).isTrue()
        assertThat(policy.webAudioEnabled).isTrue()
        assertThat(policy.closedTabMemoryEnabled).isTrue()
        assertThat(policy.thumbnailsEnabled).isTrue()
        assertThat(policy.clipboardActionsEnabled).isTrue()
        assertThat(policy.devicePermissionsAllowed).isTrue()
        assertThat(policy.maxTabs).isEqualTo(TabManagerState.MAX_TABS)
        assertThat(policy.fingerprintingProtectionMode)
            .isEqualTo(FingerprintingProtectionMode.BASELINE)
        assertThat(policy.backgroundWipePolicy)
            .isEqualTo(BackgroundWipePolicy.After(5 * 60 * 1_000L))
    }

    @Test
    fun `given hardened level when resolved then permissive user preferences are overridden`() {
        val policy = resolver.resolve(ProtectionLevel.HARDENED, permissivePreferences)

        assertThat(policy.adblockEnabled).isTrue()
        assertThat(policy.cookieBlockingMode).isEqualTo(CookieBlockingMode.STRICT)
        assertThat(policy.isAdblockUserAdjustable).isFalse()
        assertThat(policy.isCookieBlockingUserAdjustable).isFalse()
    }

    @Test
    fun `given hardened level when resolved then tracking surfaces are reduced but pages still run`() {
        val policy = resolver.resolve(ProtectionLevel.HARDENED, permissivePreferences)

        assertThat(policy.javaScriptEnabled).isTrue()
        assertThat(policy.webGlEnabled).isTrue()
        assertThat(policy.webRtcEnabled).isFalse()
        assertThat(policy.webAudioEnabled).isTrue()
        assertThat(policy.maxTabs).isEqualTo(TabManagerState.MAX_TABS)
        assertThat(policy.closedTabMemoryEnabled).isTrue()
        assertThat(policy.thumbnailsEnabled).isFalse()
        assertThat(policy.devicePermissionsAllowed).isFalse()
        assertThat(policy.fingerprintingProtectionMode)
            .isEqualTo(FingerprintingProtectionMode.FULL)
        assertThat(policy.backgroundWipePolicy).isEqualTo(BackgroundWipePolicy.After(60 * 1_000L))
    }

    @Test
    fun `given maximum level when resolved then graphics media and clipboard are disabled but scripts run`() {
        val policy = resolver.resolve(ProtectionLevel.MAXIMUM, permissivePreferences)

        assertThat(policy.javaScriptEnabled).isTrue()
        assertThat(policy.fingerprintingProtectionMode)
            .isEqualTo(FingerprintingProtectionMode.FULL)
        assertThat(policy.webGlEnabled).isFalse()
        assertThat(policy.webRtcEnabled).isFalse()
        assertThat(policy.webAudioEnabled).isFalse()
        assertThat(policy.clipboardActionsEnabled).isFalse()
        assertThat(policy.closedTabMemoryEnabled).isFalse()
        assertThat(policy.thumbnailsEnabled).isFalse()
        assertThat(policy.devicePermissionsAllowed).isFalse()
        assertThat(policy.maxTabs).isEqualTo(1)
        assertThat(policy.backgroundWipePolicy).isEqualTo(BackgroundWipePolicy.Immediate)
    }

    @Test
    fun `given javascript turned off for ultra when resolved then only the maximum level follows it`() {
        val scriptsOff = permissivePreferences.copy(ultraJavaScriptEnabled = false)

        ProtectionLevel.entries.forEach { level ->
            val on = resolver.resolve(level, permissivePreferences)
            val off = resolver.resolve(level, scriptsOff)
            val isUltra = level == ProtectionLevel.MAXIMUM

            assertThat(on.isJavaScriptUserAdjustable).isEqualTo(isUltra)
            assertThat(off).isEqualTo(if (isUltra) on.copy(javaScriptEnabled = false) else on)
        }
    }

    @Test
    fun `given javascript turned off for ultra when it is allowed again then that counts as relaxing`() {
        val on = resolver.resolve(ProtectionLevel.MAXIMUM, permissivePreferences)
        val off = on.copy(javaScriptEnabled = false)

        assertThat(off.isRelaxedBy(on)).isTrue()
        assertThat(on.isRelaxedBy(off)).isFalse()
    }

    @Test
    fun `given any level when resolved then no level is ever weaker than the level below it`() {
        val levels = ProtectionLevel.entries.map { resolver.resolve(it, permissivePreferences) }

        levels.zipWithNext { weaker, stronger ->
            assertThat(weaker.isRelaxedBy(stronger)).isFalse()
            assertThat(stronger.isRelaxedBy(weaker)).isTrue()
        }
    }

    @Test
    fun `given any level when resolved then safe browsing follows the user preference`() {
        // Regression guard: routing settings through the policy silently dropped Safe Browsing
        // once already. Every level must carry the user's choice rather than ignore it.
        ProtectionLevel.entries.forEach { level ->
            assertThat(resolver.resolve(level, permissivePreferences).safeBrowsingEnabled).isFalse()
            assertThat(
                resolver.resolve(
                    level,
                    permissivePreferences.copy(safeBrowsingEnabled = true),
                ).safeBrowsingEnabled
            ).isTrue()
        }
    }

    @Test
    fun `given the background wipe turned off when resolved then every level obeys`() {
        val preferences = permissivePreferences.copy(backgroundWipeDelay = BackgroundWipeDelay.NEVER)

        for (level in ProtectionLevel.entries) {
            assertThat(resolver.resolve(level, preferences).backgroundWipePolicy)
                .isEqualTo(BackgroundWipePolicy.Disabled)
        }
    }

    @Test
    fun `given each delay when chosen in ultra then it is used`() {
        for (delay in BackgroundWipeDelay.entries) {
            assertThat(resolver.backgroundWipePolicy(ProtectionLevel.MAXIMUM, delay))
                .isEqualTo(delay.policy)
        }
    }

    @Test
    fun `given no choice when resolved then ultra wipes at once`() {
        assertThat(resolver.backgroundWipePolicy(ProtectionLevel.MAXIMUM, null))
            .isEqualTo(BackgroundWipePolicy.Immediate)
    }

    @Test
    fun `given the immediate wipe when the level does not offer it then its shortest delay is used`() {
        for (level in listOf(ProtectionLevel.PRIVATE, ProtectionLevel.HARDENED)) {
            assertThat(BackgroundWipeDelay.optionsFor(level))
                .doesNotContain(BackgroundWipeDelay.IMMEDIATE)
            assertThat(resolver.backgroundWipePolicy(level, BackgroundWipeDelay.IMMEDIATE))
                .isEqualTo(BackgroundWipeDelay.ONE_MINUTE.policy)
        }
    }

    @Test
    fun `given locked level when user preferences change then the resolved policy does not move`() {
        val strict = resolver.resolve(ProtectionLevel.MAXIMUM, permissivePreferences)
        val relaxedAttempt = resolver.resolve(
            ProtectionLevel.MAXIMUM,
            permissivePreferences.copy(
                adblockEnabled = true,
                cookieBlockingMode = CookieBlockingMode.STANDARD,
            ),
        )

        assertThat(relaxedAttempt).isEqualTo(strict)
    }
}
