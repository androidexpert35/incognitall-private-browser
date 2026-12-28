package com.tony.incognitall.data.browser

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.tony.incognitall.BuildConfig
import com.tony.incognitall.data.blocklist.ExtensionRules
import com.tony.incognitall.data.blocklist.ExtensionRulesHolder
import com.tony.incognitall.di.qualifier.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Coordinates cookie-consent suppression inside the built-in GeckoView WebExtension.
 *
 * The controller owns the shared extension transport for cookie-consent messages, keeps
 * the shipped and user-configured allowlists in sync, and exposes a per-site toggle so
 * browser chrome can disable suppression on sensitive domains without restarting the
 * current Gecko runtime.
 *
 * @property context Application context used to load shipped JSON assets.
 * @property geckoRuntimeProvider Lazy runtime access used only after startup cleanup.
 * @property extensionRulesHolder The filter lists the extension applies.
 * @property dataStore Shared user-preferences store containing the suppression toggle and allowlist.
 * @property ioDispatcher Dispatcher used for DataStore and asset I/O.
 */
@Singleton
class CookieConsentController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val geckoRuntimeProvider: Provider<GeckoRuntime>,
    private val extensionRulesHolder: ExtensionRulesHolder,
    private val dataStore: DataStore<Preferences>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val messageListeners = CopyOnWriteArrayList<(JSONObject) -> Unit>()

    @Volatile
    private var extension: WebExtension? = null

    @Volatile
    private var nativePort: WebExtension.Port? = null

    @Volatile
    private var suppressionEnabled: Boolean = true

    @Volatile
    private var isAdBlockingOn: Boolean = true

    @Volatile
    private var userAllowlist: Set<String> = emptySet()

    @Volatile
    private var initialized: Boolean = false

    private val defaultAllowlist by lazy { loadDefaultAllowlist() }
    private val rulesMutex = Mutex()

    /** The lists last sent and to which connection. Guarded by [rulesMutex]. */
    private var sentRules: Pair<WebExtension.Port, ExtensionRules>? = null
    private val pendingNativeMessages = mutableListOf<JSONObject>()

    init {
        scope.launch {
            loadPersistedState()
            pushCookieConsentState()
        }
        scope.launch {
            extensionRulesHolder.rules.filterNotNull().collect { pushLatestRules() }
        }
    }

    /** Installs the built-in extension after the session coordinator completes startup cleanup. */
    fun initialize() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            installBuiltInExtension()
            initialized = true
        }
    }

    /**
     * Registers a listener for non-cookie messages emitted by the shared extension port.
     *
     * Callers use this to keep existing adblock message handling intact while
     * the controller filters and responds to the cookie-consent namespace itself.
     */
    fun addMessageListener(listener: (JSONObject) -> Unit) {
        messageListeners += listener
    }

    /**
     * Switches the ad and tracker lists on or off in the extension, for the pages loaded next.
     *
     * @param isOn `true` to block ads and trackers.
     */
    fun setAdBlockingOn(isOn: Boolean) {
        isAdBlockingOn = isOn
        pushAdBlockingState()
    }

    private fun pushAdBlockingState() = sendIfConnected(
        JSONObject().apply {
            put("type", "content-blocker/state")
            put("isAdBlockingOn", isAdBlockingOn)
        },
    )

    /** One at a time, so that an older list never arrives after a newer one. */
    private suspend fun pushLatestRules() = rulesMutex.withLock {
        val port = nativePort ?: return@withLock
        val rules = extensionRulesHolder.rules.value ?: return@withLock
        if (sentRules == port to rules) return@withLock
        pushRules(rules)
        sentRules = port to rules
    }

    private fun pushRules(rules: ExtensionRules) {
        // One text for each kind: a list of single rules takes far longer to hand over.
        val textsByKind = listOf(
            "adNetwork" to rules.adNetwork,
            "cookieNetwork" to rules.cookieNetwork,
            "adCosmetic" to rules.adCosmetic,
            "cookieCosmetic" to rules.cookieCosmetic,
        )
        for ((kind, text) in textsByKind) {
            sendIfConnected(
                JSONObject().apply {
                    put("type", "content-blocker/rules")
                    put("kind", kind)
                    put("text", text)
                },
            )
        }
    }

    /** Sends [message], or drops it when the extension will receive the same on connecting. */
    private fun sendIfConnected(message: JSONObject) {
        runCatching { nativePort?.postMessage(message) }
    }

    /**
     * Sends an arbitrary JSON message to the built-in WebExtension.
     *
     * This keeps the existing cookie-consent controller as the single owner of the native
     * messaging port while allowing adjacent privacy features to reuse the same transport.
     *
     * @param message JSON payload understood by the extension background page.
     */
    fun pushExtensionMessage(message: JSONObject) {
        queueNativeMessage(message)
    }

    /**
     * Returns whether cookie-consent suppression should remain active for [url].
     */
    fun isSuppressionEnabledForUrl(url: String): Boolean =
        suppressionEnabled && !CookieConsentDomainMatcher.isAllowlisted(
            urlOrHost = url,
            exactRegistrableDomains = mergedExactAllowlist(),
            prefixPatterns = defaultAllowlist.prefixPatterns,
            suffixPatterns = defaultAllowlist.suffixPatterns,
        )

    /**
     * Enables or disables cookie-consent suppression globally.
     *
     * The new state is persisted immediately and replayed to the extension transport so
     * future navigations observe the updated policy without restarting Gecko.
     *
     * @param enabled `true` to keep suppression active, `false` to disable all layers.
     */
    suspend fun setSuppressionEnabled(enabled: Boolean) = withContext(ioDispatcher) {
        suppressionEnabled = enabled
        dataStore.edit { prefs -> prefs[COOKIE_CONSENT_ENABLED_KEY] = enabled }
        pushCookieConsentState()
    }

    /**
     * Disables or re-enables suppression for [url]'s registrable domain.
     *
     * @param url Page URL whose site policy should change.
     * @param enabled `true` to keep suppression active on the site, `false` to allowlist it.
     * @return The normalized registrable domain that was updated, or an empty string when
     *         [url] could not be mapped to a registrable domain.
     */
    suspend fun setSiteSuppressionEnabled(url: String, enabled: Boolean): String =
        withContext(ioDispatcher) {
            val registrableDomain = CookieConsentDomainMatcher.extractRegistrableDomain(url)
            if (registrableDomain.isBlank()) return@withContext ""

            val updatedAllowlist = userAllowlist.toMutableSet().apply {
                if (enabled) {
                    remove(registrableDomain)
                } else {
                    add(registrableDomain)
                }
            }.toSet()

            userAllowlist = updatedAllowlist
            dataStore.edit { prefs -> prefs[COOKIE_CONSENT_ALLOWLIST_KEY] = updatedAllowlist }
            pushCookieConsentState()
            registrableDomain
        }

    private suspend fun loadPersistedState() = withContext(ioDispatcher) {
        val prefs = dataStore.data.first()
        suppressionEnabled = prefs[COOKIE_CONSENT_ENABLED_KEY] ?: true
        userAllowlist = prefs[COOKIE_CONSENT_ALLOWLIST_KEY].orEmpty()
            .map(CookieConsentDomainMatcher::extractRegistrableDomain)
            .filter(String::isNotBlank)
            .toSet()
    }

    private fun installBuiltInExtension() {
        geckoRuntimeProvider.get().webExtensionController
            .installBuiltIn(EXTENSION_URI)
            .accept(
                { installedExtension ->
                    if (installedExtension != null) {
                        attachExtension(installedExtension)
                    }
                },
                { _ ->
                    geckoRuntimeProvider.get().webExtensionController.list().accept { extensions ->
                        extensions
                            ?.find { it.id == EXTENSION_ID }
                            ?.let(::attachExtension)
                    }
                },
            )
    }

    private fun attachExtension(installedExtension: WebExtension) {
        extension = installedExtension
        installedExtension.setMessageDelegate(
            object : WebExtension.MessageDelegate {
                override fun onConnect(port: WebExtension.Port) {
                    nativePort = port
                    port.setDelegate(
                        object : WebExtension.PortDelegate {
                            override fun onPortMessage(message: Any, port: WebExtension.Port) {
                                val payload = message as? JSONObject ?: return
                                if (payload.optString("type") !in CONNECTED_MESSAGES) return
                                if (!handleCookieConsentMessage(payload)) {
                                    messageListeners.forEach { it(payload) }
                                }
                            }

                            override fun onDisconnect(port: WebExtension.Port) {
                                if (nativePort === port) {
                                    nativePort = null
                                }
                            }
                        },
                    )
                    flushPendingMessages(port)
                    pushCookieConsentState()
                    pushAdBlockingState()
                    scope.launch { pushLatestRules() }
                }
            },
            NATIVE_APP_NAME,
        )
    }

    private fun handleCookieConsentMessage(payload: JSONObject): Boolean {
        return when (payload.optString("type")) {
            "cookie-consent/request-state" -> {
                pushCookieConsentState()
                true
            }

            else -> false
        }
    }

    private fun pushCookieConsentState() {
        pushExtensionMessage(
            JSONObject().apply {
                put("type", "cookie-consent/update-state")
                put("enabled", suppressionEnabled)
                put("exactAllowlist", JSONArray(mergedExactAllowlist().sorted()))
                put("prefixAllowlist", JSONArray(defaultAllowlist.prefixPatterns.sorted()))
                put("suffixAllowlist", JSONArray(defaultAllowlist.suffixPatterns.sorted()))
            },
        )
    }

    private fun mergedExactAllowlist(): Set<String> =
        defaultAllowlist.exactRegistrableDomains + userAllowlist

    private fun queueNativeMessage(message: JSONObject) {
        if (message.optString("type") !in CONNECTED_MESSAGES) return
        val port = nativePort
        if (port != null) {
            runCatching { port.postMessage(message) }
                .onFailure { throwable ->
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "Deferring native message: ${throwable.message}")
                    }
                    synchronized(pendingNativeMessages) {
                        pendingNativeMessages += message
                    }
                }
        } else {
            synchronized(pendingNativeMessages) {
                pendingNativeMessages += message
            }
        }
    }

    private fun flushPendingMessages(port: WebExtension.Port) {
        val pendingMessages = synchronized(pendingNativeMessages) {
            pendingNativeMessages.toList().also { pendingNativeMessages.clear() }
        }
        pendingMessages.forEach { message ->
            runCatching { port.postMessage(message) }
        }
    }

    private fun loadDefaultAllowlist(): DefaultAllowlist {
        val rawJson = context.assets.open(ALLOWLIST_ASSET_PATH).bufferedReader().use { it.readText() }
        val json = JSONObject(rawJson)

        return DefaultAllowlist(
            exactRegistrableDomains = json.optJSONArray("exactRegistrableDomains").toStringSet(),
            prefixPatterns = json.optJSONArray("prefixPatterns").toStringSet(),
            suffixPatterns = json.optJSONArray("suffixPatterns").toStringSet(),
        )
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()

        val values = linkedSetOf<String>()
        for (index in 0 until length()) {
            val value = optString(index)
            if (value.isNotBlank()) {
                values += value
            }
        }
        return values
    }

    private data class DefaultAllowlist(
        val exactRegistrableDomains: Set<String>,
        val prefixPatterns: Set<String>,
        val suffixPatterns: Set<String>,
    )

    private companion object {
        /**
         * The only messages exchanged through the queue and the listeners. Left out are
         * `viewport-inset`, which nothing uses, and `redirect-blocker/chain-detected`, which stops
         * every redirect of a site for a minute and so could break signing in with another site.
         */
        val CONNECTED_MESSAGES = setOf(
            "content-blocker/blocked",
            "cookie-consent/request-state",
            "cookie-consent/update-state",
            "redirect-blocker/config",
            "redirect-blocker/gesture",
        )

        const val EXTENSION_ID = "farbling@incognitall"
        const val EXTENSION_URI = "resource://android/assets/farbling_extension/"
        const val NATIVE_APP_NAME = "farbling"
        const val ALLOWLIST_ASSET_PATH = "farbling_extension/cookie-allowlist.json"
        const val LOG_TAG = "CookieConsent"

        val COOKIE_CONSENT_ENABLED_KEY = booleanPreferencesKey("cookie_consent_enabled")
        val COOKIE_CONSENT_ALLOWLIST_KEY =
            stringSetPreferencesKey("cookie_consent_allowlist")
    }
}
