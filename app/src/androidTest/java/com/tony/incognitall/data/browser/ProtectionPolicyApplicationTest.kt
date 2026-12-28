package com.tony.incognitall.data.browser

import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.data.blocklist.AdblockEngine
import com.tony.incognitall.data.blocklist.ExtensionRulesHolder
import com.tony.incognitall.di.GeckoModule
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.ExperimentalGeckoViewApi
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoRuntime
import javax.inject.Provider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Applies every protection level to a real [GeckoViewBrowserEngine] backed by a live Gecko
 * runtime, in the same order the production flow uses.
 *
 * This is the on-device counterpart of `ProtectionPolicyResolverTest`: the resolver test proves
 * the policy values are right, this proves the engine actually accepts them. Switching levels is
 * the operation users hit first, so it must be exercised against the real runtime rather than a
 * fake engine.
 *
 * Accepting is not the same as enforcing, so after every transition the settings and prefs are
 * read back from Gecko and compared with the resolved policy (Phase 4 acceptance criterion 8,
 * which closes Phase 3 acceptance criterion 1). The read-back goes through
 * `GeckoPreferenceController.getGeckoPrefs`, not through the writer, so a writer that reported
 * success without effect would fail here.
 */
@RunWith(AndroidJUnit4::class)
class ProtectionPolicyApplicationTest {

    private val resolver = ProtectionPolicyResolver()

    private val preferences = UserProtectionPreferences(
        adblockEnabled = true,
        cookieBlockingMode = CookieBlockingMode.STANDARD,
        safeBrowsingEnabled = true,
        ultraJavaScriptEnabled = true,
        backgroundWipeDelay = null,
    )

    @Test
    fun everyLevelCanBeAppliedAndSwitchedBetweenOnALiveRuntime() = runBlocking {
        withContext(Dispatchers.Main) {
            val (engine, runtime) = buildEngine()

            withTimeout(TIMEOUT_MILLIS) {
                // Startup order: the policy reaches the runtime before any session exists.
                val startup = resolver.resolve(ProtectionLevel.PRIVATE, preferences)
                engine.applyProtectionPolicy(startup)
                engine.initialize()
                assertEnforced(runtime, startup)

                // Upgrade, then downgrade — the relaxing direction is the one that writes
                // preferences back to their Gecko defaults.
                for (level in listOf(
                    ProtectionLevel.HARDENED,
                    ProtectionLevel.MAXIMUM,
                    ProtectionLevel.HARDENED,
                    ProtectionLevel.PRIVATE,
                )) {
                    val policy = resolver.resolve(level, preferences)
                    engine.applyProtectionPolicy(policy)
                    engine.clearBrowsingData()
                    engine.reloadActiveSessions()
                    assertEnforced(runtime, policy)
                }

                for (allowed in listOf(false, true)) {
                    val policy = resolver.resolve(
                        ProtectionLevel.MAXIMUM,
                        preferences.copy(ultraJavaScriptEnabled = allowed),
                    )
                    engine.applyProtectionPolicy(policy)
                    assertEnforced(runtime, policy)
                }
            }
        }
    }

    /**
     * Reads the level-controlled settings back from [runtime] and compares them with [policy].
     *
     * @param runtime Live runtime the engine configured.
     * @param policy Policy the engine was just asked to enforce.
     */
    private suspend fun assertEnforced(runtime: GeckoRuntime, policy: ProtectionPolicy) {
        val level = policy.level.name
        assertWithMessage("$level: javascript.enabled")
            .that(runtime.settings.javaScriptEnabled).isEqualTo(policy.javaScriptEnabled)
        assertWithMessage("$level: cookie behaviour")
            .that(runtime.settings.contentBlocking.cookieBehavior)
            .isEqualTo(policy.cookieBlockingMode.geckoCookieBehavior)

        // Gecko pref names, duplicated on purpose: the engine keeps its constants private, and a
        // test that imported them would agree with a typo instead of catching it.
        val expected = mapOf(
            "webgl.disabled" to !policy.webGlEnabled,
            "media.peerconnection.enabled" to policy.webRtcEnabled,
            "media.navigator.enabled" to policy.webRtcEnabled,
            "dom.webaudio.enabled" to policy.webAudioEnabled,
        )
        assertWithMessage("$level: Gecko prefs read back")
            .that(readBooleanPrefs(expected.keys.toList()))
            .containsAtLeastEntriesIn(expected)
    }

    @OptIn(markerClass = [ExperimentalGeckoViewApi::class])
    private suspend fun readBooleanPrefs(names: List<String>): Map<String, Any?> =
        suspendCancellableCoroutine { continuation ->
            val result = GeckoPreferenceController.getGeckoPrefs(names)
            result.accept(
                { preferences ->
                    if (continuation.isActive) {
                        continuation.resume(preferences.orEmpty().associate { it.pref to it.value })
                    }
                },
                { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            error ?: IllegalStateException("Gecko pref read-back was rejected"),
                        )
                    }
                },
            )
            continuation.invokeOnCancellation { result.cancel() }
        }

    private fun buildEngine(): Pair<GeckoViewBrowserEngine, GeckoRuntime> {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val runtime: GeckoRuntime = GeckoRuntime.create(
            context,
            GeckoModule.buildRuntimeSettings(GeckoProfileWiper(context)),
        )
        val runtimeProvider = Provider { runtime }
        val adblockEngine = AdblockEngine()
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = {
                context.noBackupFilesDir.resolve("datastore/policy_instrumentation.preferences_pb")
            },
        )
        val cookieConsentController = CookieConsentController(
            context = context,
            geckoRuntimeProvider = runtimeProvider,
            extensionRulesHolder = ExtensionRulesHolder(),
            dataStore = dataStore,
            ioDispatcher = Dispatchers.IO,
        )
        val engine = GeckoViewBrowserEngine(
            geckoRuntimeProvider = runtimeProvider,
            adblockEngine = adblockEngine,
            cookieConsentController = cookieConsentController,
            redirectBlocker = RedirectBlocker(context, adblockEngine, cookieConsentController),
            tabManager = TabManagerImpl(runtimeProvider),
            geckoPreferenceWriter = GeckoPreferenceWriter(),
            promptQueue = BrowserPromptQueue(),
        )
        return engine to runtime
    }

    private companion object {
        const val TIMEOUT_MILLIS = 60_000L
    }
}
