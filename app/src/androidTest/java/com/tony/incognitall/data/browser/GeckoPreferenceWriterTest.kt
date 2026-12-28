package com.tony.incognitall.data.browser

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.di.GeckoModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoRuntime

/**
 * Exercises [GeckoPreferenceWriter] against a live Gecko runtime.
 *
 * The protection levels above `Private` depend entirely on this path to disable WebGL, WebRTC,
 * and Web Audio. A unit test cannot cover it because the writer talks to the running engine, so
 * this is the only place the mechanism is actually proven to work.
 */
@RunWith(AndroidJUnit4::class)
class GeckoPreferenceWriterTest {

    @Test
    fun writerAppliesRestrictionPreferencesToALiveRuntime() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val accepted = withContext(Dispatchers.Main) {
            // GeckoRuntime.create must run on the main thread and only one may exist per process.
            val runtime: GeckoRuntime = GeckoRuntime.create(
                context,
                GeckoModule.buildRuntimeSettings(GeckoProfileWiper(context)),
            )
            checkNotNull(runtime)

            withTimeout(TIMEOUT_MILLIS) {
                GeckoPreferenceWriter().applyBooleanPreferences(
                    mapOf(
                        "webgl.disabled" to true,
                        "media.peerconnection.enabled" to false,
                        "media.navigator.enabled" to false,
                        "dom.webaudio.enabled" to false,
                    )
                )
            }
        }

        assertThat(accepted).isTrue()
    }

    @Test
    fun writerReportsSuccessWhenPreferencesAreSetBackToTheirDefaults() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val accepted = withContext(Dispatchers.Main) {
            GeckoRuntime.create(
                context,
                GeckoModule.buildRuntimeSettings(GeckoProfileWiper(context)),
            )

            withTimeout(TIMEOUT_MILLIS) {
                val writer = GeckoPreferenceWriter()
                // First tighten, then relax: the relaxing batch writes values that equal Gecko's
                // defaults, which is exactly what the HARDENED and PRIVATE levels produce.
                writer.applyBooleanPreferences(
                    mapOf(
                        "webgl.disabled" to true,
                        "media.peerconnection.enabled" to false,
                        "media.navigator.enabled" to false,
                        "dom.webaudio.enabled" to false,
                    )
                )
                writer.applyBooleanPreferences(
                    mapOf(
                        "webgl.disabled" to false,
                        "media.peerconnection.enabled" to false,
                        "media.navigator.enabled" to false,
                        "dom.webaudio.enabled" to true,
                    )
                )
            }
        }

        assertThat(accepted).isTrue()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000L
    }
}
