package com.tony.incognitall.presentation.viewmodel.settings

import androidx.lifecycle.viewModelScope
import com.tony.coreui.data.strings.StringResolver
import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.coreui.presentation.viewmodel.BaseViewModel
import androidx.annotation.StringRes
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipeDelay
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.BlocklistFailureReason
import com.tony.incognitall.domain.model.BlocklistUpdateResult
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.SearchEngine
import com.tony.incognitall.domain.repository.BlocklistRepository
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.usecase.ApplyPersistedEngineSettingsUseCase
import com.tony.incognitall.domain.usecase.GetAdblockEnabledUseCase
import com.tony.incognitall.domain.usecase.GetCookieBlockingModeUseCase
import com.tony.incognitall.domain.usecase.GetSafeBrowsingEnabledUseCase
import com.tony.incognitall.domain.usecase.GetSearchEngineUseCase
import com.tony.incognitall.domain.usecase.ObserveProtectionPolicyUseCase
import com.tony.incognitall.domain.usecase.ObserveTextSizeUseCase
import com.tony.incognitall.domain.usecase.PreviewProtectionLevelsUseCase
import com.tony.incognitall.domain.usecase.SaveSearchEngineUseCase
import com.tony.incognitall.domain.usecase.SetAdblockEnabledUseCase
import com.tony.incognitall.domain.usecase.SetCookieBlockingModeUseCase
import com.tony.incognitall.domain.usecase.SetProtectionLevelUseCase
import com.tony.incognitall.domain.usecase.SetSafeBrowsingEnabledUseCase
import com.tony.incognitall.domain.usecase.SetTextSizeUseCase
import com.tony.incognitall.domain.usecase.SetBackgroundWipeDelayUseCase
import com.tony.incognitall.domain.usecase.SetUltraJavaScriptEnabledUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Orchestrates settings state, persistence, and feedback for the settings pages.
 *
 * @property getSearchEngineUseCase Reads the user's currently persisted engine choice.
 * @property saveSearchEngineUseCase Persists a newly selected engine to DataStore.
 * @property blocklistRepository Source of truth for blocklist metadata and update operations.
 * @property browserEngine Applies updated privacy settings to the running browser session.
 * @property getAdblockEnabledUseCase Reads the persisted adblock-enabled flag.
 * @property setAdblockEnabledUseCase Persists the adblock-enabled flag.
 * @property getCookieBlockingModeUseCase Reads the persisted cookie-blocking mode.
 * @property setCookieBlockingModeUseCase Persists the cookie-blocking mode.
 * @property getSafeBrowsingEnabledUseCase Reads the persisted Safe Browsing flag.
 * @property setSafeBrowsingEnabledUseCase Persists the Safe Browsing flag.
 * @property observeProtectionPolicyUseCase Live policy used to render locked controls and the
 *           active level.
 * @property setProtectionLevelUseCase Applies and persists a protection-level change.
 * @property applyPersistedEngineSettingsUseCase Re-resolves the policy after a user-adjustable
 *           setting changes and pushes it to the engine.
 * @property previewProtectionLevelsUseCase Describes each level before it is applied.
 * @property setBackgroundWipeDelayUseCase Stores and applies the wipe after leaving the app.
 * @property setUltraJavaScriptEnabledUseCase Stores, and in Ultra applies, the JavaScript choice.
 * @property observeTextSizeUseCase Live size of page text.
 * @property setTextSizeUseCase Applies and persists the size of page text.
 * @property stringResolver Resolves localized result and error copy.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val getSearchEngineUseCase: GetSearchEngineUseCase,
    private val saveSearchEngineUseCase: SaveSearchEngineUseCase,
    private val blocklistRepository: BlocklistRepository,
    private val browserEngine: BrowserEngine,
    private val getAdblockEnabledUseCase: GetAdblockEnabledUseCase,
    private val setAdblockEnabledUseCase: SetAdblockEnabledUseCase,
    private val getCookieBlockingModeUseCase: GetCookieBlockingModeUseCase,
    private val setCookieBlockingModeUseCase: SetCookieBlockingModeUseCase,
    private val getSafeBrowsingEnabledUseCase: GetSafeBrowsingEnabledUseCase,
    private val setSafeBrowsingEnabledUseCase: SetSafeBrowsingEnabledUseCase,
    private val observeProtectionPolicyUseCase: ObserveProtectionPolicyUseCase,
    private val setProtectionLevelUseCase: SetProtectionLevelUseCase,
    private val applyPersistedEngineSettingsUseCase: ApplyPersistedEngineSettingsUseCase,
    private val previewProtectionLevelsUseCase: PreviewProtectionLevelsUseCase,
    private val setBackgroundWipeDelayUseCase: SetBackgroundWipeDelayUseCase,
    private val setUltraJavaScriptEnabledUseCase: SetUltraJavaScriptEnabledUseCase,
    private val observeTextSizeUseCase: ObserveTextSizeUseCase,
    private val setTextSizeUseCase: SetTextSizeUseCase,
    navigationManager: NavigationManager,
    private val stringResolver: StringResolver,
) : BaseViewModel<SettingsUiState, SettingsUiEvent, SettingsEffect>(
    navigationManager = navigationManager,
    stringResolver = stringResolver,
) {

    /**
     * Flat [SettingsUiState] flow derived from the base [uiState], exposing `data` directly
     * so the nav graph can collect a non-nullable model without unwrapping [com.tony.coreui.presentation.state.UIState].
     */
    val settingsState: StateFlow<SettingsUiState> = uiState
        .map { it.data ?: SettingsUiState() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    init {
        setIdleState(SettingsUiState())
        observeBlocklistMeta()
        observeProtectionPolicy()
        observeTextSize()
        onEvent(SettingsUiEvent.Initialize)
    }

    override fun handleEvent(event: SettingsUiEvent) = when (event) {
        SettingsUiEvent.Initialize -> loadSettings()
        SettingsUiEvent.NavigateBack -> navigateUp()
        is SettingsUiEvent.PageRequested -> navigateToRoute(event.page.route.createRoute())
        is SettingsUiEvent.TextSizeSelected -> selectTextSize(event.percent)
        SettingsUiEvent.JavaScriptToggled -> requestJavaScriptChange()
        SettingsUiEvent.JavaScriptChangeConfirmed -> confirmJavaScriptChange()
        SettingsUiEvent.JavaScriptChangeDismissed -> dismissJavaScriptChange()
        SettingsUiEvent.UpdateListsRequested -> updateLists()
        SettingsUiEvent.FailureShown ->
            updateUiData(currentModel().copy(failureMessage = null))
        SettingsUiEvent.ListsStatusDismissed ->
            updateUiData(currentModel().copy(listsStatus = null))
        SettingsUiEvent.AdblockToggled -> toggleAdblock()
        SettingsUiEvent.SafeBrowsingToggled -> toggleSafeBrowsing()
        is SettingsUiEvent.BackgroundWipeDelaySelected -> selectBackgroundWipeDelay(event.delay)
        SettingsUiEvent.ProtectionLevelChangeConfirmed -> applyPreviewedProtectionLevel()
        SettingsUiEvent.ProtectionLevelChangeDismissed -> dismissProtectionLevelPreview()
        is SettingsUiEvent.ProtectionLevelSelected -> previewProtectionLevel(event.level)
        is SettingsUiEvent.SearchEngineSelected -> selectSearchEngine(event.engine)
        is SettingsUiEvent.CookieBlockingModeSelected -> selectCookieBlockingMode(event.mode)
    }

    /**
     * Loads the persisted settings snapshot into UI state.
     */
    private fun loadSettings() {
        loadSearchEngine()
        loadPrivacyPrefs()
    }

    /**
     * Optimistically updates the UI, then persists [engine] to DataStore.
     *
     * @param engine The engine the user chose.
     */
    private fun selectSearchEngine(engine: SearchEngine) {
        updateUiData(currentModel().copy(selectedSearchEngine = engine))
        saveSetting { saveSearchEngineUseCase(engine) }
    }

    /**
     * Applies [percent] to page text; the screen follows the stored value.
     *
     * @param percent The size the user chose.
     */
    private fun selectTextSize(percent: Int) {
        saveSetting { setTextSizeUseCase(percent) }
    }

    /**
     * Downloads all blocklists, reloads the runtime rule set, and says how it went.
     */
    private fun updateLists() {
        if (currentModel().isUpdatingLists) return

        updateUiData(currentModel().copy(isUpdatingLists = true, listsStatus = null))
        executeAsync {
            var message: String? = null
            try {
                val result = blocklistRepository.downloadAndSave()
                if (result is BlocklistUpdateResult.Updated) {
                    browserEngine.setAdblockEnabled(currentModel().isAdblockEnabled)
                }
                message = when (result) {
                    is BlocklistUpdateResult.Updated ->
                        stringResolver.get(R.string.settings_blocklist_updated)
                    BlocklistUpdateResult.AlreadyUpToDate ->
                        stringResolver.get(R.string.settings_blocklist_already_up_to_date)
                    is BlocklistUpdateResult.Failed -> failedUpdateMessage(result.reason)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // Storing the lists can fail after the download, for example on a full disk.
                message = failedUpdateMessage(BlocklistFailureReason.DOWNLOAD_FAILED)
            } finally {
                updateUiData(currentModel().copy(isUpdatingLists = false, listsStatus = message))
            }
        }
    }

    private fun failedUpdateMessage(reason: BlocklistFailureReason): String = stringResolver.get(
        R.string.settings_blocklist_update_failed,
        reason.toDisplayMessage(),
    )

    /**
     * Stores and applies a setting whose new value is already on screen. If that fails, the
     * screen goes back to what is stored and says so.
     *
     * @param change Stores the value and applies it.
     */
    private fun saveSetting(change: suspend () -> Unit) = executeAsync {
        try {
            change()
            refreshLevelPreviews()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            loadSettings()
            updateUiData(
                currentModel()
                    .withPolicy(observeProtectionPolicyUseCase().value)
                    .copy(failureMessage = stringResolver.get(R.string.settings_save_failed)),
            )
        }
    }

    /**
     * Toggles the adblock-enabled state, persists it, and applies it to the live engine.
     */
    private fun toggleAdblock() {
        val current = currentModel()
        if (current.isAdblockLocked) return
        val newValue = !current.isAdblockEnabled
        updateUiData(current.copy(isAdblockEnabled = newValue))
        saveSetting {
            setAdblockEnabledUseCase(newValue)
            applyPersistedEngineSettingsUseCase()
        }
    }

    /**
     * Persists [mode] as the active cookie-blocking policy and applies it to the runtime.
     *
     * @param mode The policy chosen by the user.
     */
    private fun selectCookieBlockingMode(mode: CookieBlockingMode) {
        if (currentModel().isCookieBlockingLocked) return
        updateUiData(currentModel().copy(cookieBlockingMode = mode))
        saveSetting {
            setCookieBlockingModeUseCase(mode)
            applyPersistedEngineSettingsUseCase()
        }
    }

    /**
     * Toggles Gecko Safe Browsing, persists it, and applies it to the live runtime.
     */
    private fun toggleSafeBrowsing() {
        val current = currentModel()
        val newValue = !current.isSafeBrowsingEnabled
        updateUiData(current.copy(isSafeBrowsingEnabled = newValue))
        saveSetting {
            setSafeBrowsingEnabledUseCase(newValue)
            applyPersistedEngineSettingsUseCase()
        }
    }

    /**
     * Changes when the session is wiped after leaving the app. The screen follows the published policy,
     * which is what the session coordinator obeys.
     */
    private fun selectBackgroundWipeDelay(delay: BackgroundWipeDelay) {
        val current = currentModel()
        // During a level change it could end up on the level that is leaving.
        if (current.isApplyingProtectionLevel) return
        saveSetting { setBackgroundWipeDelayUseCase(current.protectionLevel, delay) }
    }

    /**
     * Shows what [level] would enforce. Nothing is applied: switching level clears browsing data
     * and reloads every open page, so it needs the button on the same page.
     *
     * @param level The level the user tapped.
     */
    private fun previewProtectionLevel(level: ProtectionLevel) {
        val current = currentModel()
        if (current.isApplyingProtectionLevel) return
        updateUiData(
            current.copy(previewedProtectionLevel = level.takeIf { it != current.protectionLevel })
        )
    }

    /** Forgets the previewed level. A change already being applied is left to finish. */
    private fun dismissProtectionLevelPreview() {
        if (currentModel().isApplyingProtectionLevel) return
        updateUiData(currentModel().copy(previewedProtectionLevel = null))
    }

    /**
     * Applies the previewed level. The UI level field is not updated here: it follows the policy
     * flow, so the screen can only show a level the engine has actually accepted.
     */
    private fun applyPreviewedProtectionLevel() {
        val current = currentModel()
        val previewed = current.previewedProtectionLevel ?: return
        if (current.isApplyingProtectionLevel) return
        applyProtection(
            failureMessage = R.string.settings_protection_level_change_failed,
            keepsPreview = false,
        ) {
            setProtectionLevelUseCase(previewed)
        }
    }

    /**
     * Changes the JavaScript choice of Ultra. While Ultra is in use the change clears data and
     * reloads pages, so it is confirmed first; otherwise it is only stored.
     */
    private fun requestJavaScriptChange() {
        val current = currentModel()
        val enabled = current.isUltraJavaScriptEnabled ?: return
        if (current.isApplyingProtectionLevel) return
        if (current.protectionLevel == ProtectionLevel.MAXIMUM) {
            updateUiData(current.copy(pendingJavaScriptEnabled = !enabled))
        } else {
            applyJavaScript(!enabled)
        }
    }

    private fun confirmJavaScriptChange() {
        val pending = currentModel().pendingJavaScriptEnabled ?: return
        updateUiData(currentModel().copy(pendingJavaScriptEnabled = null))
        applyJavaScript(pending)
    }

    private fun dismissJavaScriptChange() {
        updateUiData(currentModel().copy(pendingJavaScriptEnabled = null))
    }

    private fun applyJavaScript(enabled: Boolean) {
        // The switch can be set while Ultra is only previewed, so the preview stays.
        applyProtection(
            failureMessage = R.string.settings_javascript_change_failed,
            keepsPreview = true,
        ) {
            setUltraJavaScriptEnabledUseCase(enabled)
        }
    }

    /**
     * Runs a change of protection while showing progress. A previewed level is dropped when its
     * change ends, so after a failure the level still in use is the selected one again.
     *
     * @param failureMessage Said when the change is refused.
     * @param keepsPreview `true` for a change that is not the previewed level itself.
     * @param change The change to run.
     */
    private fun applyProtection(
        @StringRes failureMessage: Int,
        keepsPreview: Boolean,
        change: suspend () -> Resource<Unit>,
    ) {
        updateUiData(
            currentModel().copy(isApplyingProtectionLevel = true, failureMessage = null),
        )
        executeAsync {
            var failed = true
            try {
                failed = change() is Resource.Error
                refreshLevelPreviews()
            } finally {
                val current = currentModel()
                updateUiData(
                    current.copy(
                        isApplyingProtectionLevel = false,
                        previewedProtectionLevel =
                            current.previewedProtectionLevel.takeIf { keepsPreview },
                        // Kept until a settings page has shown it, even if this one was left.
                        failureMessage =
                            if (failed) stringResolver.get(failureMessage) else null,
                    ),
                )
            }
        }
    }

    /**
     * Keeps the screen in sync with the enforced policy, including values a locked level
     * overrides, so the UI can never advertise a protection the engine is not applying.
     */
    private fun observeProtectionPolicy() {
        observeProtectionPolicyUseCase()
            .onEach { policy ->
                updateUiData(currentModel().withPolicy(policy))
                refreshLevelPreviews()
            }
            .launchIn(viewModelScope)
    }

    private fun refreshLevelPreviews() = executeAsync {
        val previews = previewProtectionLevelsUseCase().toPersistentMap()
        updateUiData(currentModel().copy(levelPreviews = previews))
    }

    private fun observeTextSize() {
        observeTextSizeUseCase()
            .onEach { percent -> updateUiData(currentModel().copy(textSizePercent = percent)) }
            .launchIn(viewModelScope)
    }

    private fun loadSearchEngine() = executeAsync {
        val engine = getSearchEngineUseCase()
        updateUiData(currentModel().copy(selectedSearchEngine = engine))
    }

    /**
     * Subscribes to the repository's metadata flow for the lifetime of this ViewModel so that
     * [SettingsUiState.blocklistMeta] always reflects the true loaded state — even when the
     * engine finishes loading after Settings is opened.
     */
    private fun observeBlocklistMeta() {
        blocklistRepository.observeMetadata()
            .onEach { meta ->
                updateUiData(currentModel().copy(blocklistMeta = meta.toPersistentList()))
            }
            .launchIn(viewModelScope)
    }

    /**
     * Hydrates the settings the active level leaves adjustable.
     *
     * Level-owned values are intentionally not read from storage here: they are published by
     * [observeProtectionPolicy] from the enforced policy, so a stale stored value cannot
     * contradict the level on screen.
     */
    private fun loadPrivacyPrefs() = executeAsync {
        val adblockEnabled = getAdblockEnabledUseCase()
        val cookieMode = getCookieBlockingModeUseCase()
        val safeBrowsingEnabled = getSafeBrowsingEnabledUseCase()
        val current = currentModel()
        updateUiData(
            current.copy(
                isAdblockEnabled = if (current.isAdblockLocked) current.isAdblockEnabled else adblockEnabled,
                cookieBlockingMode = if (current.isCookieBlockingLocked) current.cookieBlockingMode else cookieMode,
                isSafeBrowsingEnabled = safeBrowsingEnabled,
            )
        )
    }

    private fun currentModel(): SettingsUiState = uiState.value.data ?: SettingsUiState()

    private fun BlocklistFailureReason.toDisplayMessage(): String = when (this) {
        BlocklistFailureReason.DOWNLOAD_FAILED ->
            stringResolver.get(R.string.blocklist_failure_download_failed)
        BlocklistFailureReason.UPDATE_CHECK_FAILED ->
            stringResolver.get(R.string.blocklist_failure_update_check_failed)
    }
}
