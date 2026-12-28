package com.tony.incognitall.data.browser

import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Base64
import android.view.Surface
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import com.tony.incognitall.data.blocklist.AdblockEngine
import com.tony.incognitall.data.blocklist.ExtensionRulesHolder
import com.tony.incognitall.di.GeckoModule
import com.tony.incognitall.domain.model.BrowserTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.mozilla.geckoview.GeckoDisplay
import org.mozilla.geckoview.GeckoRuntime
import javax.inject.Provider

/**
 * The production engine and tab manager on a real Gecko runtime, without a screen.
 *
 * A process can create only one runtime, so the tests of one process share this instance. Run
 * tests with [onEngine]. Its pages are `data:` documents, so no network is needed.
 */
internal object EngineHarness {
    private const val TIMEOUT_MILLIS = 20_000L
    private const val WIDTH_PX = 1080
    private const val HEIGHT_PX = 1920
    private const val POLL_MILLIS = 25L

    val runtime: GeckoRuntime by lazy {
        val context = ApplicationProvider.getApplicationContext<Context>()
        GeckoRuntime.create(context, GeckoModule.buildRuntimeSettings(GeckoProfileWiper(context)))
    }
    private val runtimeProvider = Provider { runtime }

    /** Lists put here reach the extension. */
    val rulesHolder = ExtensionRulesHolder()

    val tabManager by lazy { TabManagerImpl(runtimeProvider) }

    /** Every page state the engine reported, oldest first. */
    val reported = mutableListOf<BrowserTab>()

    val adblockEngine = AdblockEngine()

    lateinit var cookieConsent: CookieConsentController
        private set

    val engine: GeckoViewBrowserEngine by lazy {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val consent = CookieConsentController(
            context = context,
            geckoRuntimeProvider = runtimeProvider,
            extensionRulesHolder = rulesHolder,
            dataStore = PreferenceDataStoreFactory.create(
                produceFile = {
                    context.noBackupFilesDir.resolve("datastore/engine_harness.preferences_pb")
                },
            ),
            ioDispatcher = Dispatchers.IO,
        )
        cookieConsent = consent
        GeckoViewBrowserEngine(
            geckoRuntimeProvider = runtimeProvider,
            adblockEngine = adblockEngine,
            cookieConsentController = consent,
            redirectBlocker = RedirectBlocker(context, adblockEngine, consent),
            tabManager = tabManager,
            geckoPreferenceWriter = GeckoPreferenceWriter(),
            promptQueue = BrowserPromptQueue(),
        ).also { engine ->
            // The ViewModel mirrors the active page into the tab list; so does this.
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                engine.pageState.collect { state ->
                    reported += state
                    tabManager.updateTab(state)
                }
            }
            showActiveSession()
            engine.setHostVisible(true)
            engine.initialize()
        }
    }

    /**
     * Gecko lays out, searches and measures a page only while it is drawn somewhere. Each turn gets
     * its own surface: with a shared one, tabs that change within milliseconds draw on it together
     * and Gecko crashes.
     */
    private fun showActiveSession() {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            tabManager.activeGeckoSession.collectLatest { session ->
                if (session == null) return@collectLatest
                val texture = SurfaceTexture(0).apply { setDefaultBufferSize(WIDTH_PX, HEIGHT_PX) }
                val surface = Surface(texture)
                val display = session.acquireDisplay()
                try {
                    display.surfaceChanged(
                        GeckoDisplay.SurfaceInfo.Builder(surface).size(WIDTH_PX, HEIGHT_PX).build(),
                    )
                    awaitCancellation()
                } finally {
                    display.surfaceDestroyed()
                    session.releaseDisplay(display)
                    surface.release()
                    texture.release()
                }
            }
        }
    }

    /** The visible tab as the tab list holds it. */
    val activeTab: BrowserTab get() = checkNotNull(tabManager.activeTab)

    /** Runs [block] on the main thread, starting from one blank tab. */
    fun onEngine(block: suspend CoroutineScope.() -> Unit) = runBlocking {
        withContext(Dispatchers.Main) {
            withTimeout(2 * TIMEOUT_MILLIS) {
                reset()
                block()
            }
        }
    }

    private suspend fun reset() {
        engine
        tabManager.closeAllTabs()
        waitUntil("one blank tab") { tabManager.getState().value.tabCount == 1 }
        settle()
        reported.clear()
    }

    /** Loads [url] in the visible tab and waits until it is there. */
    suspend fun load(url: String) {
        engine.navigate(url)
        waitUntil("page loaded") { activeTab.url == url && !activeTab.isLoading }
        settle()
    }

    /** Gives Gecko the time to deliver messages that a test expects not to come. */
    suspend fun settle() = delay(700)

    suspend fun waitUntil(what: String, condition: () -> Boolean) {
        var waited = 0L
        while (!condition() && waited < TIMEOUT_MILLIS) {
            delay(POLL_MILLIS)
            waited += POLL_MILLIS
        }
        assertWithMessage("$what; visible tab: ${tabManager.activeTab}")
            .that(condition()).isTrue()
    }

    /** A page with [body], and with a title only when [title] is given. */
    fun page(title: String?, body: String = "<p>text</p>"): String {
        val head = title?.let { "<title>$it</title>" }.orEmpty()
        val html = "<!doctype html><html><head><meta name=viewport content='width=device-width'>" +
            "$head</head><body>$body</body></html>"
        return "data:text/html;base64," + Base64.encodeToString(html.toByteArray(), Base64.NO_WRAP)
    }
}
