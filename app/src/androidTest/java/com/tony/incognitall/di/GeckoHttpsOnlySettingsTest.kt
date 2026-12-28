package com.tony.incognitall.di

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.data.browser.GeckoProfileWiper
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoRuntimeSettings

/** Verifies that the settings handed to Gecko enforce transport and logging invariants. */
@RunWith(AndroidJUnit4::class)
class GeckoHttpsOnlySettingsTest {

    /** Confirms HTTP is rejected by Gecko itself and browser console output stays out of Logcat. */
    @Test
    fun productionRuntimeSettingsEnforceStrictHttpsOnlyInsideGecko() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settings = GeckoModule.buildRuntimeSettings(GeckoProfileWiper(context))

        assertThat(settings.allowInsecureConnections).isEqualTo(GeckoRuntimeSettings.HTTPS_ONLY)
        assertThat(settings.consoleOutputEnabled).isFalse()
    }
}
