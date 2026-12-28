package com.tony.incognitall.di

import android.content.Context
import com.tony.incognitall.data.browser.GeckoProfileWiper
import com.tony.incognitall.domain.model.CookieBlockingMode
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoRuntimeSettings.TRR_MODE_ONLY
import javax.inject.Singleton

/**
 * Hilt module that constructs and exposes the process-scoped [GeckoRuntime].
 *
 * [GeckoRuntime] is intentionally a singleton: Mozilla's documentation explicitly
 * states that only one runtime may exist per process. Re-using it across tab sessions
 * is the expected pattern.
 *
 * **Thread requirement:** [GeckoRuntime.create] must be called on the main thread.
 * Because Hilt first resolves this singleton when an `@AndroidEntryPoint` component
 * (Activity, Fragment) is injected — always on the main thread — this constraint is
 * satisfied in normal usage. Do not inject [GeckoRuntime] from a background thread.
 *
 * **Privacy configuration applied:**
 * - Remote debugging disabled — prevents DevTools from attaching to the process.
 * - Web Manifest disabled — avoids leaking manifest-fetch requests.
 * - Login auto-fill disabled — no credentials are ever offered or stored.
 * - Gecko is forced to read its startup config from `cacheDir/gecko_runtime_config.yaml`,
 *   which injects `--profile <cacheDir/gecko_profile>` plus privacy prefs before startup.
 * - Crash reporting is disabled and no crash-handler service is registered.
 * - Content blocking: STRICT anti-tracking + the app's default cookie policy.
 *
 * **Network integration note:**
 * GeckoView routes all browser traffic through Mozilla's Necko library, which is
 * part of the Gecko engine and cannot be replaced with OkHttp. The [GeckoRuntime]
 * configuration above applies Gecko-side privacy rules (tracker blocking + the
 * app's default cookie behavior).
 * The OkHttp client from [NetworkModule] handles non-Gecko requests (DoH resolution,
 * any app-level HTTP calls); the two stacks are independent. If cross-stack request
 * interception is required in the future, the only supported path is Gecko's
 * `GeckoWebExecutor` API — not OkHttp delegation.
 */
@Module
@InstallIn(SingletonComponent::class)
object GeckoModule {

    /**
     * Provides the process-scoped [GeckoRuntime] with all privacy settings locked.
     *
     * @param context Application context — required by GeckoView to initialise its
     *                JNI layer and internal content process.
     * @return A fully configured, ready-to-use [GeckoRuntime] instance.
     */
    @Provides
    @Singleton
    fun provideGeckoRuntime(
        @ApplicationContext context: Context,
        geckoProfileWiper: GeckoProfileWiper,
    ): GeckoRuntime = GeckoRuntime.create(
        context,
        buildRuntimeSettings(geckoProfileWiper),
    )

    /** Builds the exact production Gecko settings so instrumentation can verify invariants. */
    internal fun buildRuntimeSettings(
        geckoProfileWiper: GeckoProfileWiper,
    ): GeckoRuntimeSettings {
        val contentBlockingSettings = ContentBlocking.Settings.Builder()
            .antiTracking(ContentBlocking.AntiTracking.STRICT)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .cookieBehavior(CookieBlockingMode.default.geckoCookieBehavior)
            .cookiePurging(true)
            .build()

        return GeckoRuntimeSettings.Builder()
            .remoteDebuggingEnabled(false)
            .debugLogging(false)
            .consoleOutput(false)
            .webManifest(false)
            .loginAutofillEnabled(false)
            .crashHandler(null)
            .configFilePath(geckoProfileWiper.prepareFreshConfig())
            .aboutConfigEnabled(false)
            .allowInsecureConnections(GeckoRuntimeSettings.HTTPS_ONLY)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .trustedRecursiveResolverMode(TRR_MODE_ONLY)
            .defaultRecursiveResolverUri("https://cloudflare-dns.com/dns-query")
            .trustedRecursiveResolverUri("https://cloudflare-dns.com/dns-query")
            .contentBlocking(contentBlockingSettings)
            .build()
    }
}
