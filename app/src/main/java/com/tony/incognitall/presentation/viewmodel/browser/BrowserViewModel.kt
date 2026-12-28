package com.tony.incognitall.presentation.viewmodel.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.tony.coreui.data.strings.StringResolver
import com.tony.coreui.domain.resource.Resource
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.coreui.presentation.viewmodel.BaseViewModel
import com.tony.incognitall.R
import com.tony.incognitall.data.blocklist.AdblockEngine
import com.tony.incognitall.domain.model.BlocklistFailureReason
import com.tony.incognitall.domain.model.BlocklistKey
import com.tony.incognitall.domain.model.BlocklistRefreshState
import com.tony.incognitall.domain.model.BlocklistStartupRequirement
import com.tony.incognitall.domain.model.BrowserTab
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.domain.repository.BrowserEngine
import com.tony.incognitall.domain.repository.BrowserPromptRepository
import com.tony.incognitall.domain.repository.FavouritesRepository
import com.tony.incognitall.domain.repository.PageTools
import com.tony.incognitall.domain.repository.TabRepository
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.domain.usecase.ApplyPersistedEngineSettingsUseCase
import com.tony.incognitall.domain.usecase.GetBlocklistStartupRequirementUseCase
import com.tony.incognitall.domain.usecase.LoadBlocklistsFromDiskUseCase
import com.tony.incognitall.domain.usecase.NavigateUseCase
import com.tony.incognitall.domain.usecase.ObserveProtectionPolicyUseCase
import com.tony.incognitall.domain.usecase.ObserveTextSizeUseCase
import com.tony.incognitall.domain.usecase.PanicCloseUseCase
import com.tony.incognitall.domain.usecase.RefreshBlocklistsForStartupUseCase
import com.tony.incognitall.domain.usecase.RestoreTextSizeUseCase
import com.tony.incognitall.domain.usecase.SetTextSizeUseCase
import com.tony.incognitall.presentation.navigation.AppRoutes
import com.tony.incognitall.presentation.navigation.PRIVACY_POLICY_URL
import com.tony.incognitall.presentation.navigation.SettingsPage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Orchestrates the main browser screen by bridging browser-engine updates into UDF state.
 *
 * @property sessionCoordinator Owns startup cleanup and private-session activation.
 * @property observeProtectionPolicyUseCase Live protection policy used to gate level-restricted
 *           actions, to fill the protection summary and to set the shield state.
 * @property applyPersistedEngineSettingsUseCase Applies all persisted privacy settings to the
 *           engine immediately after session start so the runtime reflects user preferences.
 * @property getBlocklistStartupRequirementUseCase Determines whether startup can reuse cached
 *           lists immediately or must refresh them first.
 * @property loadBlocklistsFromDiskUseCase Loads the persisted blocklists into memory without
 *           triggering a network refresh.
 * @property refreshBlocklistsForStartupUseCase Performs a cancellable startup refresh sequence
 *           with progress updates for the full-screen overlay.
 * @property navigateUseCase Resolves address-bar input into a concrete navigation target.
 * @property panicCloseUseCase Performs the emergency privacy teardown sequence.
 * @property observeTextSizeUseCase Follows the text size of pages.
 * @property restoreTextSizeUseCase Applies the stored text size when the session starts.
 * @property setTextSizeUseCase Changes and stores the text size.
 * @property browserEngine Domain-facing browser runtime that exposes live page state.
 * @property browserPromptRepository Source of the page's pending prompts and sink for answers.
 * @property pageTools Tools for the visible page, such as the search in it.
 * @property tabRepository In-memory tab registry; all mutations are main-thread-safe.
 * @property adblockEngine Direct reference needed to subscribe to the blocked-URL stream so
 *           the per-page counter in the shield tooltip stays current.
 * @property stringResolver Source of localised messages for one-shot UI events.
 * @property appContext Application context used for privacy-cleared clipboard actions.
 */
@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val sessionCoordinator: SessionCoordinator,
    private val applyPersistedEngineSettingsUseCase: ApplyPersistedEngineSettingsUseCase,
    private val observeProtectionPolicyUseCase: ObserveProtectionPolicyUseCase,
    private val getBlocklistStartupRequirementUseCase: GetBlocklistStartupRequirementUseCase,
    private val loadBlocklistsFromDiskUseCase: LoadBlocklistsFromDiskUseCase,
    private val refreshBlocklistsForStartupUseCase: RefreshBlocklistsForStartupUseCase,
    private val navigateUseCase: NavigateUseCase,
    private val panicCloseUseCase: PanicCloseUseCase,
    private val observeTextSizeUseCase: ObserveTextSizeUseCase,
    private val restoreTextSizeUseCase: RestoreTextSizeUseCase,
    private val setTextSizeUseCase: SetTextSizeUseCase,
    private val browserEngine: BrowserEngine,
    private val browserPromptRepository: BrowserPromptRepository,
    private val pageTools: PageTools,
    private val tabRepository: TabRepository,
    private val favouritesRepository: FavouritesRepository,
    private val adblockEngine: AdblockEngine,
    navigationManager: NavigationManager,
    private val stringResolver: StringResolver,
    @ApplicationContext private val appContext: Context,
) : BaseViewModel<BrowserUiState, BrowserIntent, BrowserEvent>(
    navigationManager = navigationManager,
    stringResolver = stringResolver,
) {
    private companion object {
        const val PlaceholderUrl = "about:blank"

        /** Schemes a link may have to open from its menu. */
        val WebSchemes = listOf("https://", "http://")

        /** Pauses between automatic startup attempts; the last one repeats. */
        val StartupRetryDelays = listOf(5.seconds, 10.seconds, 20.seconds, 30.seconds)
    }

    private val findInPage = FindInPageController(
        scope = viewModelScope,
        pageTools = pageTools,
        state = { currentModel().findInPage },
        onStateChanged = { updateUiData(currentModel().copy(findInPage = it)) },
    )

    /** The tabs outlive the screen, so what the search left on the page must not stay there. */
    override fun onCleared() {
        findInPage.close()
        super.onCleared()
    }

    private var startupRefreshJob: Job? = null
    private var hasStartedSession: Boolean = false

    /** Declared before `init`, which starts the first read. */
    private var areFavouritesLoaded = false

    init {
        setIdleState(BrowserUiState())
        observeTabState()
        observeContextMenuTarget()
        observePagePrompts()
        observeProtectionPolicy()
        observeFullScreen()
        observeTextSize()
        observeFavourites()
        observeDynamicToolbarVisibility()
        beginStartup()
    }

    /**
     * Handles all browser-screen user intents through the single UDF entry point.
     *
     * @param event User action emitted by the UI.
     */
    override fun handleEvent(event: BrowserIntent) = when (event) {
        is BrowserIntent.AddressBarFocusChanged -> updateAddressBarFocus(event.focused)
        is BrowserIntent.AddressBarTextChanged  -> updateAddressBarText(event.text)
        BrowserIntent.CloseProtectionPanel      -> setProtectionPanelVisibility(false)
        BrowserIntent.SkipBlocklistRefresh      -> skipStartupBlocklistRefresh()
        BrowserIntent.RetryBlocklistRefresh     -> retryStartupBlocklistRefresh()
        is BrowserIntent.NavigationRequested    -> navigate(event.input)
        BrowserIntent.AppBackgrounded           -> pauseNonEssentialOperations()
        BrowserIntent.ExitFullScreen            -> runBrowserCommand(browserEngine::exitFullScreen)
        BrowserIntent.GoHome                    -> goHome()
        BrowserIntent.FavouritesOpened          -> loadFavourites()
        BrowserIntent.ToggleFavourite           -> toggleFavourite()
        is BrowserIntent.RemoveFavourite        -> useFavourites { remove(event.url) }
        // Not as typed text: an unusual address would become a search and reach the search engine.
        is BrowserIntent.OpenFavourite          ->
            leaveAddressBarAndRun { browserEngine.navigate(event.url) }
        BrowserIntent.GoBack                    -> leaveAddressBarAndRun(browserEngine::goBack)
        BrowserIntent.GoForward                 -> leaveAddressBarAndRun(browserEngine::goForward)
        BrowserIntent.OpenProtectionPanel       -> {
            endAddressEditing()
            setProtectionPanelVisibility(true)
        }
        BrowserIntent.Reload                    -> leaveAddressBarAndRun(browserEngine::reload)
        BrowserIntent.StopLoading               -> runBrowserCommand(browserEngine::stopLoading)
        BrowserIntent.PanicClose                -> panicClose()
        BrowserIntent.OpenFindInPage            -> openFindInPage()
        BrowserIntent.CloseFindInPage           -> findInPage.close()
        is BrowserIntent.FindInPageQueryChanged -> findInPage.changeQuery(event.query)
        is BrowserIntent.FindInPageMoved        -> findInPage.move(event.backwards)
        is BrowserIntent.DesktopSiteChanged     ->
            runBrowserCommand { pageTools.setDesktopSite(event.enabled) }
        is BrowserIntent.TextSizeStepped        -> stepTextSize(event.larger)
        BrowserIntent.ReopenClosedTab           -> reopenClosedTab()
        is BrowserIntent.PromptAnswered ->
            browserPromptRepository.respond(event.promptId, event.response)
    }

    // ── Settings ──────────────────────────────────────────────────────────────

    /**
     * Navigates to a page of the settings.
     *
     * @param page The page to open; back returns to the browser.
     */
    fun onNavigateToSettings(page: SettingsPage = SettingsPage.HOME) {
        endAddressEditing()
        navigateToRoute(page.route.createRoute())
    }

    /**
     * Shows the privacy policy in the browser and closes the settings.
     *
     * It opens inside the app because leaving it would start the wipe of the session. It uses the
     * current tab when that is blank, and when no more tabs fit, so that every protection level can
     * reach it.
     */
    fun onOpenPrivacyPolicy() {
        if (!currentModel().sessionActive) {
            emitShowError(R.string.browser_error_session_start)
            return
        }
        val tabs = tabRepository.getState().value
        val isBlankTab = tabs.tabs.any { it.id == tabs.activeTabId && it.url.isBlank() }
        if (!isBlankTab && hasRoomForTab()) tabRepository.addTab()
        runBrowserCommand { browserEngine.navigate(PRIVACY_POLICY_URL) }
        popBackStack(AppRoutes.browser.createRoute(), inclusive = false)
    }

    // ── Tab-switcher visibility ───────────────────────────────────────────────

    /**
     * Navigates to the tab-switcher destination and records it as visible in the UI state.
     */
    fun onShowTabSwitcher() {
        endAddressEditing()
        updateUiData(
            currentModel()
                .copy(
                    isTabSwitcherVisible = true,
                    tabSwitcherSearchQuery = "",
                )
                .withTabSwitcherUiModel()
        )
        navigateToRoute(AppRoutes.tabSwitcher.createRoute())
    }

    /**
     * Pops the tab-switcher destination and records it as hidden in the UI state.
     */
    fun onHideTabSwitcher() {
        updateUiData(
            currentModel()
                .copy(
                    isTabSwitcherVisible = false,
                    tabSwitcherSearchQuery = "",
                )
                .withTabSwitcherUiModel()
        )
        navigateUp()
    }

    // ── Tab lifecycle ─────────────────────────────────────────────────────────

    /**
     * Opens a blank tab and returns to the browser screen. Nothing is loaded: the screen for a
     * blank tab is native.
     *
     * A level that keeps a single tab replaces it with a fresh one, so the screen asks first. At
     * the tab limit of the other levels nothing opens and a message says why.
     */
    fun onNewTab() {
        if (!currentModel().sessionActive) {
            emitShowError(R.string.browser_error_session_start)
            return
        }
        if (observeProtectionPolicyUseCase().value.maxTabs == 1) {
            tabRepository.closeAllTabs()
        } else if (hasRoomForTab()) {
            tabRepository.addTab()
        } else {
            emitShowError(R.string.browser_error_tab_limit)
            return
        }
        showBlankPage()
        onHideTabSwitcher()
    }

    /**
     * Updates the tab-switcher search query and refreshes the filtered grid state.
     *
     * @param query Raw text from the search field.
     */
    fun onTabSwitcherSearchChanged(query: String) {
        updateUiData(
            currentModel()
                .copy(tabSwitcherSearchQuery = query)
                .withTabSwitcherUiModel()
        )
    }

    /**
     * Closes the tab identified by [id]. If it was the last tab the repository opens a
     * replacement automatically; if it was the active tab an adjacent tab is activated.
     *
     * @param id ID of the tab to close.
     */
    fun onCloseTab(id: UUID) {
        // A second tap on a row that is still leaving the list must not count against another tab.
        if (currentModel().tabManagerState.tabs.none { it.id == id }) return
        if (currentModel().tabManagerState.tabCount <= 1) {
            replaceLastTabWithBlankTab(id)
            return
        }
        tabRepository.closeTab(id)
    }

    /**
     * Closes a tab from the tab-switcher grid.
     *
     * When the dismissed tab is the last remaining one, the browser returns to a blank tab
     * instead of keeping the tab switcher open with a synthetic replacement tile visible.
     *
     * @param id ID of the tab dismissed by swipe or close button.
     */
    fun onDismissTabFromSwitcher(id: UUID) {
        onCloseTab(id)
    }

    /**
     * Makes [id] the active tab, syncs the address bar to the newly active URL, and
     * returns to the browser screen.
     *
     * @param id ID of the tab to bring to the foreground.
     */
    fun onSwitchToTab(id: UUID) {
        tabRepository.switchToTab(id)
        tabRepository.activeTab?.let { activeTab ->
            val sanitizedTab = activeTab.sanitizedForDisplay(previousTab = currentModel().toBrowserTabSnapshot())
            updateUiData(
                currentModel()
                    .merge(sanitizedTab)
                    .withTabSwitcherUiModel()
            )
        }
        onHideTabSwitcher()
    }

    /**
     * Closes every open tab (the repository opens one blank replacement) and returns to
     * the browser screen.
     */
    fun onCloseAllTabs() {
        tabRepository.closeAllTabs()
        onHideTabSwitcher()
    }

    // ── Context menu actions ──────────────────────────────────────────────────

    /**
     * Opens [url] in a new tab by registering a new tab in [tabRepository] and navigating
     * the active browser session to [url]. Clears the context menu.
     *
     * When no more tabs fit, nothing opens: the link would replace the current page. Only web
     * addresses open, as in [onOpenLinkHere].
     *
     * @param url The link address to navigate to in the new tab.
     */
    fun onOpenLinkInNewTab(url: String) {
        if (!isWebAddress(url)) {
            emitShowError(R.string.browser_error_link_not_supported)
        } else if (!hasRoomForTab()) {
            emitShowError(R.string.browser_error_tab_limit)
        } else {
            tabRepository.addTab()
            runBrowserCommand { browserEngine.navigate(url) }
        }
        dismissContextMenu()
    }

    /**
     * Opens [url] in place of the current page and clears the context menu.
     *
     * Only web addresses open: loading another scheme from here would give an address chosen by the
     * page the app's own privileges.
     *
     * @param url The link address to navigate to.
     */
    fun onOpenLinkHere(url: String) {
        if (isWebAddress(url)) {
            runBrowserCommand { browserEngine.navigate(url) }
        } else {
            emitShowError(R.string.browser_error_link_not_supported)
        }
        dismissContextMenu()
    }

    /**
     * Copies [url] to the system clipboard and clears the context menu.
     *
     * @param url The URL text to place on the clipboard.
     */
    fun onCopyLink(url: String) {
        // MAXIMUM removes the clipboard as an exfiltration surface: the menu item is hidden, and
        // this guard makes the restriction hold even if an action is triggered another way.
        if (!currentModel().areClipboardActionsEnabled) {
            dismissContextMenu()
            return
        }
        val clipboard = appContext.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(null, url))
        dismissContextMenu()
    }

    /**
     * Hides the context menu bottom sheet without performing any action.
     */
    fun onDismissContextMenu() {
        dismissContextMenu()
    }

    // ── Private ───────────────────────────────────────────────────────────────

    private fun isWebAddress(url: String): Boolean =
        WebSchemes.any { url.startsWith(it, ignoreCase = true) }

    private fun hasRoomForTab(): Boolean =
        currentModel().tabManagerState.tabCount < observeProtectionPolicyUseCase().value.maxTabs

    private fun dismissContextMenu() {
        updateUiData(currentModel().copy(contextMenuTarget = null))
        browserEngine.clearContextMenuTarget()
    }

    private fun observeTabState() {
        viewModelScope.launch {
            tabRepository.getState().collectLatest { tabState ->
                if (tabState.activeTabId != currentModel().tabManagerState.activeTabId) {
                    findInPage.close()
                }
                updateUiData(
                    currentModel()
                        .copy(tabManagerState = tabState)
                        .withTabSwitcherUiModel()
                )
            }
        }
    }

    private fun observeContextMenuTarget() {
        viewModelScope.launch {
            browserEngine.contextMenuTarget.collect { target ->
                // An image only offers copying, so without the clipboard its menu would be empty.
                if (target is ContextMenuTarget.Image && !currentModel().areClipboardActionsEnabled) {
                    dismissContextMenu()
                } else {
                    updateUiData(currentModel().copy(contextMenuTarget = target))
                }
            }
        }
    }

    private fun observePagePrompts() {
        viewModelScope.launch {
            browserPromptRepository.activePrompt.collect { prompt ->
                updateUiData(currentModel().copy(activePrompt = prompt))
            }
        }
    }

    private fun observeFavourites() {
        viewModelScope.launch {
            favouritesRepository.favourites.collect { favourites ->
                updateUiData(currentModel().copy(favourites = favourites.toImmutableList()))
            }
        }
        // A failure is told once the user opens the list: an empty one would look like a loss.
        loadFavourites(isSilent = true)
    }

    private fun loadFavourites(isSilent: Boolean = false) {
        if (areFavouritesLoaded) return
        useFavourites(R.string.favourites_error_read.takeUnless { isSilent }) {
            load()
            areFavouritesLoaded = true
        }
    }

    private fun toggleFavourite() {
        val page = currentModel()
        if (!page.canBeFavourite) return
        useFavourites {
            if (page.isFavourite) {
                remove(page.url)
            } else if (!add(Favourite(url = page.url, title = page.title))) {
                emitShowError(R.string.favourites_error_full)
            }
        }
    }

    /** Failures are told without their cause, which means nothing to the user. */
    private fun useFavourites(
        @StringRes errorRes: Int? = R.string.favourites_error_save,
        action: suspend FavouritesRepository.() -> Unit,
    ) {
        viewModelScope.launch {
            try {
                favouritesRepository.action()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                errorRes?.let { emitShowError(it) }
            }
        }
    }

    private fun observeTextSize() {
        viewModelScope.launch {
            observeTextSizeUseCase().collect { percent ->
                updateUiData(currentModel().copy(textSizePercent = percent))
            }
        }
    }

    private fun stepTextSize(larger: Boolean) {
        val step = if (larger) TextSize.STEP else -TextSize.STEP
        viewModelScope.launch {
            try {
                // Read here, so that each of several quick taps starts from the one before.
                setTextSizeUseCase(observeTextSizeUseCase().value + step)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                emitShowError(R.string.browser_error_text_size)
            }
        }
    }

    private fun observeFullScreen() {
        viewModelScope.launch {
            browserEngine.isFullScreen.collect { isFullScreen ->
                if (isFullScreen) findInPage.close()
                updateUiData(currentModel().copy(isFullScreen = isFullScreen))
            }
        }
    }

    private fun observeDynamicToolbarVisibility() {
        viewModelScope.launch {
            browserEngine.isDynamicToolbarVisible.collect { isVisible ->
                updateUiData(currentModel().copy(isDynamicToolbarVisible = isVisible))
            }
        }
    }

    private fun observeProtectionPolicy() {
        viewModelScope.launch {
            observeProtectionPolicyUseCase().collect { policy ->
                updateUiData(
                    currentModel().copy(
                        protectionLevel = policy.level,
                        protectionPolicy = policy,
                        protectionState = policy.protectionState(),
                        areClipboardActionsEnabled = policy.clipboardActionsEnabled,
                    )
                )
            }
        }
    }

    private fun beginStartup() = executeAsync {
        showStartupOverlay(canSkip = false)
        if (sessionCoordinator.prepareForStartup() is Resource.Error) {
            clearStartupOverlay()
            emitShowError(R.string.browser_error_session_start)
            return@executeAsync
        }

        when (getBlocklistStartupRequirementUseCase()) {
            BlocklistStartupRequirement.UpToDate -> {
                loadBlocklistsFromDiskUseCase()
                continueWithSessionStart()
            }
            BlocklistStartupRequirement.RefreshRecommended -> {
                loadBlocklistsFromDiskUseCase()
                showStartupOverlay(canSkip = true)
                launchStartupRefresh()
            }
            BlocklistStartupRequirement.RefreshRequired -> {
                showStartupOverlay(canSkip = false)
                launchStartupRefresh()
            }
        }
    }

    /**
     * Refreshes the lists and then starts the session. When the lists are required and cannot be
     * downloaded, the session stays closed and the refresh is attempted again after a pause, so a
     * first launch without network recovers on its own once the connection is back.
     */
    private fun launchStartupRefresh() {
        startupRefreshJob?.cancel()
        startupRefreshJob = viewModelScope.launch {
            var failedAttempts = 0
            while (!runStartupRefresh()) {
                showStartupRetry()
                delay(StartupRetryDelays[failedAttempts.coerceAtMost(StartupRetryDelays.lastIndex)])
                failedAttempts++
            }
        }
    }

    /**
     * Runs one startup refresh attempt.
     *
     * @return `false` when the attempt failed and no cached lists allow the session to start.
     */
    private suspend fun runStartupRefresh(): Boolean {
        val canContinueAfterFailure = currentModel().canSkipInitialization
        var failureMessage: String? = null
        runCatching {
            refreshBlocklistsForStartupUseCase().collect { refreshState ->
                when (refreshState) {
                    BlocklistRefreshState.Checking -> showStartupProgress(
                        message = stringResolver.get(R.string.browser_initializing_protection),
                    )
                    is BlocklistRefreshState.Downloading -> showStartupProgress(
                        message = stringResolver.get(R.string.browser_initializing_protection_refreshing),
                        progress = refreshState.progressPercent,
                        listName = resolveBlocklistName(refreshState.listKey),
                    )
                    is BlocklistRefreshState.Applying -> showStartupProgress(
                        message = stringResolver.get(R.string.browser_initializing_protection_applying),
                        progress = refreshState.progressPercent,
                    )
                    is BlocklistRefreshState.Completed -> Unit
                    is BlocklistRefreshState.Failed ->
                        failureMessage = resolveBlocklistFailureReason(refreshState.reason)
                }
            }
        }.onFailure { throwable ->
            if (throwable is CancellationException) throw throwable
            failureMessage = stringResolver.get(R.string.browser_error_session_start)
        }

        val failure = failureMessage
        if (failure != null && !canContinueAfterFailure) return false

        clearStartupOverlay()
        failure?.let { emitEffect(BrowserEvent.ShowError(it)) }
        runCatching { continueWithSessionStart() }.onFailure { throwable ->
            if (throwable is CancellationException) throw throwable
            emitShowError(R.string.browser_error_session_start)
        }
        return true
    }

    private fun retryStartupBlocklistRefresh() {
        if (!currentModel().canRetryInitialization) return

        showStartupOverlay(canSkip = false)
        launchStartupRefresh()
    }

    private fun skipStartupBlocklistRefresh() {
        if (!currentModel().canSkipInitialization) return

        executeAsync {
            startupRefreshJob?.cancelAndJoin()
            startupRefreshJob = null
            clearStartupOverlay()
            continueWithSessionStart()
        }
    }

    private suspend fun continueWithSessionStart() {
        if (hasStartedSession) return
        hasStartedSession = true

        when (sessionCoordinator.activate()) {
            is Resource.Success -> {
                updateUiData(
                    currentModel().copy(
                        sessionActive = true,
                        isInitializing = false,
                        initializingMessage = "",
                        initializingProgress = null,
                        initializingListName = "",
                        canSkipInitialization = false,
                    )
                )
                runCatching { applyPersistedEngineSettingsUseCase() }
                runCatching { restoreTextSizeUseCase() }
                observePageState()
            }
            is Resource.Error -> {
                hasStartedSession = false
                clearStartupOverlay()
                emitShowError(R.string.browser_error_session_start)
            }
        }
    }

    /**
     * Tabs that have held a page. Such a tab is not blank even when the engine reports no address
     * for it, as it does for a page that moved to `about:blank`, and the New tab screen must not cover it.
     * The address is not restored from here: it could belong to a page that is no longer there.
     */
    private val tabsWithPage = mutableSetOf<UUID>()

    private fun observePageState() {
        viewModelScope.launch {
            var lastUrl = ""
            // collect (not collectLatest) to guarantee every page-state emission is processed;
            // updateUiData is synchronous so there is no meaningful cancellation window.
            browserEngine.pageState.collect { pageState ->
                val activeTabId = tabRepository.activeTab?.id
                if (activeTabId != null && pageState.id != activeTabId) {
                    // A report from the tab the user has just left. It belongs to that tab only.
                    tabRepository.updateTab(pageState)
                    return@collect
                }
                val sanitizedPageState = pageState.sanitizedForDisplay(
                    previousTab = tabRepository.activeTab ?: currentModel().toBrowserTabSnapshot()
                )
                val wasLoading = currentModel().isLoading
                // A page may rewrite its own address while it is read, for example on scrolling to a
                // match. Only a load brings another page.
                val isOtherPage = sanitizedPageState.url.substringBefore('#') !=
                        currentModel().url.substringBefore('#')
                if (sanitizedPageState.isLoading && (!wasLoading || isOtherPage)) findInPage.close()
                if (sanitizedPageState.isHome) {
                    activeTabId?.let(tabsWithPage::remove)
                } else if (sanitizedPageState.url.isNotBlank()) {
                    activeTabId?.let(tabsWithPage::add)
                }
                // Reset the blocked-request counter whenever the page URL changes.
                if (sanitizedPageState.url != lastUrl && sanitizedPageState.url.isNotEmpty()) {
                    lastUrl = sanitizedPageState.url
                    updateUiData(currentModel().merge(sanitizedPageState).copy(blockedRequestsCount = 0))
                } else {
                    updateUiData(currentModel().merge(sanitizedPageState))
                }
                // Mirror navigation state into TabManagerImpl so the tab switcher shows
                // the correct URL, title, and loading indicator for the active tab.
                if (activeTabId != null) tabRepository.updateTab(sanitizedPageState)
                if (wasLoading && !sanitizedPageState.isLoading && sanitizedPageState.progress >= 100 &&
                    !sanitizedPageState.isHome
                ) {
                    captureThumbnail()
                }
            }
        }
        viewModelScope.launch {
            adblockEngine.blockedRequests.collect { count ->
                updateUiData(currentModel().copy(blockedRequestsCount = currentModel().blockedRequestsCount + count))
            }
        }
    }

    /**
     * Requests a PixelCopy thumbnail of the current page from the host Activity.
     *
     * Emits [BrowserEvent.CaptureThumbnail] so [MainActivity] can perform the capture
     * via [android.view.PixelCopy] — the only mechanism that works with GeckoView's
     * hardware-accelerated SurfaceView surface without acquiring a GeckoDisplay.
     */
    private fun captureThumbnail() {
        // Levels above PRIVATE never render page pixels into a bitmap in the first place; the
        // tab manager also discards late captures, so both ends of the path are covered.
        if (!observeProtectionPolicyUseCase().value.thumbnailsEnabled) return
        val activeTabId = tabRepository.activeTab?.id ?: return
        emitEffect(BrowserEvent.CaptureThumbnail(activeTabId))
    }

    /**
     * Stores a PixelCopy thumbnail delivered by the host Activity after a
     * [BrowserEvent.CaptureThumbnail] effect was handled.
     *
     * @param tabId ID of the tab the bytes belong to.
     * @param bytes PNG-encoded screenshot bytes.
     */
    fun onThumbnailCaptured(tabId: UUID, bytes: ByteArray) {
        tabRepository.updateThumbnail(tabId, bytes)
    }

    private fun openFindInPage() {
        endAddressEditing()
        if (currentModel().run { hasPage || url.isNotBlank() }) findInPage.open()
    }

    private fun updateAddressBarText(text: String) {
        updateUiData(currentModel().copy(addressBarText = text))
    }

    private fun updateAddressBarFocus(focused: Boolean) {
        val currentModel = currentModel()
        updateUiData(
            currentModel.copy(
                isAddressBarFocused = focused,
                addressBarText = if (focused) {
                    currentModel.addressBarText.ifBlank { currentModel.url }
                } else {
                    currentModel.url
                },
            )
        )
    }

    /** Drops an unfinished address, which would otherwise stay open over another page or screen. */
    private fun endAddressEditing() {
        if (currentModel().isAddressBarFocused) updateAddressBarFocus(false)
    }

    private fun leaveAddressBarAndRun(command: () -> Unit) {
        endAddressEditing()
        runBrowserCommand(command)
    }

    private fun navigate(input: String) {
        val trimmedInput = input.trim()
        if (trimmedInput.isBlank()) {
            emitShowError(R.string.browser_error_empty_navigation_input)
            return
        }

        updateUiData(
            currentModel().copy(
                addressBarText = trimmedInput,
                isAddressBarFocused = false,
            )
        )

        executeAsync {
            runCatching { navigateUseCase(trimmedInput) }
                .onFailure { emitShowError(R.string.browser_error_session_start) }
        }
    }

    /** A tab that shows the New tab screen already stays as it is, without another history entry. */
    private fun goHome() {
        val state = currentModel()
        if (!state.hasPage && state.url.isBlank() && !state.isLoading) {
            endAddressEditing()
            return
        }
        leaveAddressBarAndRun { browserEngine.navigate(BrowserTab.HOME_URL) }
    }

    /** Clears what the previous page left on screen, before the engine reports the new tab. */
    private fun showBlankPage() {
        updateUiData(
            currentModel().copy(
                addressBarText = "",
                isAddressBarFocused = false,
                url = "",
                title = "",
                hasPage = false,
                isLoading = false,
                progress = 0,
                canGoBack = false,
                canGoForward = false,
                blockedRequestsCount = 0,
            )
        )
    }

    private fun reopenClosedTab() {
        endAddressEditing()
        runBrowserCommand(tabRepository::reopenClosedTab)
    }

    private fun replaceLastTabWithBlankTab(id: UUID) {
        tabRepository.closeTab(id)
        showBlankPage()
        updateUiData(
            currentModel()
                .copy(isTabSwitcherVisible = false, tabSwitcherSearchQuery = "")
                .withTabSwitcherUiModel()
        )
        navigateUp()
    }

    private fun panicClose() = executeAsync {
        findInPage.close()
        runCatching { panicCloseUseCase() }
            .onFailure {
                emitShowError(R.string.browser_error_panic_close)
            }
    }

    private fun pauseNonEssentialOperations() {
        val currentModel = currentModel()
        if (!currentModel.sessionActive) return

        if (currentModel.isLoading) {
            runBrowserCommand(browserEngine::stopLoading)
        }

        updateUiData(
            currentModel().copy(
                isAddressBarFocused = false,
                addressBarText = currentModel.url,
                isProtectionPanelVisible = false,
            )
        )
    }

    private fun setProtectionPanelVisibility(visible: Boolean) {
        updateUiData(currentModel().copy(isProtectionPanelVisible = visible))
    }

    private fun runBrowserCommand(command: () -> Unit) {
        runCatching(command)
            .onFailure {
                emitShowError(R.string.browser_error_session_start)
            }
    }

    private fun showStartupOverlay(canSkip: Boolean) {
        updateUiData(
            currentModel().copy(
                isInitializing = true,
                initializingMessage = stringResolver.get(R.string.browser_initializing_protection),
                initializingProgress = null,
                initializingListName = "",
                canSkipInitialization = canSkip,
                canRetryInitialization = false,
            )
        )
    }

    private fun showStartupProgress(message: String, progress: Int? = null, listName: String = "") {
        updateUiData(
            currentModel().copy(
                isInitializing = true,
                initializingMessage = message,
                initializingProgress = progress,
                initializingListName = listName,
                canRetryInitialization = false,
            )
        )
    }

    private fun showStartupRetry() {
        updateUiData(
            currentModel().copy(
                isInitializing = true,
                initializingMessage = stringResolver.get(R.string.browser_initializing_protection_failed),
                initializingProgress = null,
                initializingListName = "",
                canRetryInitialization = true,
            )
        )
    }

    private fun clearStartupOverlay() {
        updateUiData(
            currentModel().copy(
                isInitializing = false,
                initializingMessage = "",
                initializingProgress = null,
                initializingListName = "",
                canSkipInitialization = false,
                canRetryInitialization = false,
            )
        )
    }

    /** Exception messages are technical and only in English, so they are never shown. */
    private fun emitShowError(@StringRes messageRes: Int) {
        emitEffect(BrowserEvent.ShowError(stringResolver.get(messageRes)))
    }

    private fun resolveBlocklistFailureReason(reason: BlocklistFailureReason): String = when (reason) {
        BlocklistFailureReason.DOWNLOAD_FAILED ->
            stringResolver.get(R.string.blocklist_failure_download_failed)
        BlocklistFailureReason.UPDATE_CHECK_FAILED ->
            stringResolver.get(R.string.blocklist_failure_update_check_failed)
    }

    private fun resolveBlocklistName(listKey: String): String = stringResolver.get(
        when (listKey) {
            BlocklistKey.EASYLIST -> R.string.blocklist_name_easylist
            BlocklistKey.EASYPRIVACY -> R.string.blocklist_name_easyprivacy
            BlocklistKey.ISTILLDONTCARE_COOKIE -> R.string.blocklist_name_istilldontcare
            BlocklistKey.EASYLIST_COOKIE -> R.string.blocklist_name_easylist_cookie
            else -> R.string.blocklist_name_unknown
        }
    )

    private fun currentModel(): BrowserUiState = uiState.value.data ?: BrowserUiState()

    private fun BrowserUiState.withTabSwitcherUiModel(): BrowserUiState = copy(
        tabSwitcherUiModel = buildTabSwitcherUiModel(this),
    )

    private fun buildTabSwitcherUiModel(state: BrowserUiState): TabSwitcherUiModel {
        val normalizedQuery = state.tabSwitcherSearchQuery.trim()
        val visibleTabs = state.tabManagerState.tabs
            .asSequence()
            .map { tab -> tab.toTabSwitcherTabUiModel(activeTabId = state.tabManagerState.activeTabId) }
            .filter { tab ->
                if (normalizedQuery.isBlank()) {
                    true
                } else {
                    val query = normalizedQuery.lowercase()
                    tab.title.lowercase().contains(query) || tab.subtitle.lowercase().contains(query)
                }
            }
            .toList()
            .toPersistentList()

        return TabSwitcherUiModel(
            searchQuery = state.tabSwitcherSearchQuery,
            visibleTabs = visibleTabs,
            allTabsCount = state.tabManagerState.tabCount,
            filteredTabsCount = visibleTabs.size,
            activeTabId = state.tabManagerState.activeTabId,
        )
    }

    private fun BrowserUiState.merge(pageState: BrowserTab): BrowserUiState = copy(
        hasPage = tabRepository.activeTab?.id in tabsWithPage,
        url = pageState.url,
        title = pageState.title.orEmpty(),
        isLoading = pageState.isLoading,
        progress = pageState.progress.coerceIn(0, 100),
        canGoBack = pageState.canGoBack,
        canGoForward = pageState.canGoForward,
        addressBarText = if (isAddressBarFocused) addressBarText else pageState.url,
        sessionActive = true,
    )

    private fun BrowserTab.sanitizedForDisplay(previousTab: BrowserTab?): BrowserTab {
        if (url != PlaceholderUrl) return this

        val previousUrl = previousTab?.url
            ?.takeIf { it.isNotBlank() && it != PlaceholderUrl }
            .orEmpty()
        val previousTitle = previousTab?.title.orEmpty()

        return copy(
            url = previousUrl,
            title = title.ifBlank { previousTitle },
        )
    }

    private fun BrowserUiState.toBrowserTabSnapshot(): BrowserTab = BrowserTab(
        id = tabManagerState.activeTabId ?: UUID.randomUUID(),
        url = url,
        title = title,
        isLoading = isLoading,
        progress = progress,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
    )

    private fun BrowserTab.toTabSwitcherTabUiModel(activeTabId: UUID?): TabSwitcherTabUiModel {
        val resolvedTitle = title.ifBlank {
            if (url.isBlank()) {
                stringResolver.get(R.string.tab_switcher_new_tab_label)
            } else {
                extractTabSubtitle(url)
            }
        }

        return TabSwitcherTabUiModel(
            id = id,
            title = resolvedTitle,
            subtitle = extractTabSubtitle(url),
            thumbnailBytes = thumbnailBytes,
            isActive = id == activeTabId,
        )
    }

    private fun extractTabSubtitle(url: String): String {
        if (url.isBlank()) return ""

        val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
        if (host.isNotBlank()) return host.removePrefix("www.")

        return url
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
    }

}
