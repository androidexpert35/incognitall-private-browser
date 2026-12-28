package com.tony.incognitall.presentation.ui.theme.activity

import android.Manifest
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tony.coreui.presentation.navigation.NavigationManager
import com.tony.incognitall.data.browser.GeckoViewBrowserEngine
import com.tony.incognitall.domain.model.SessionState
import com.tony.incognitall.domain.repository.ProcessController
import com.tony.incognitall.domain.session.SessionCoordinator
import com.tony.incognitall.presentation.navigation.AppNavigation
import com.tony.incognitall.presentation.notification.SessionNotificationService
import com.tony.incognitall.presentation.state.browser.BrowserScreenState
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.PrivateTextInput
import com.tony.incognitall.presentation.ui.theme.ProportionalDensity
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity.Companion.THUMBNAIL_HEIGHT
import com.tony.incognitall.presentation.ui.theme.activity.MainActivity.Companion.THUMBNAIL_WIDTH
import com.tony.incognitall.presentation.viewmodel.browser.BrowserEvent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserViewModel
import com.tony.incognitall.presentation.viewmodel.guide.GuideViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * Hosts the primary private-browsing surface and enforces process-level privacy safeguards.
 *
 * The notification of the active session comes from [SessionNotificationService]. Any other one must
 * also use `NotificationCompat.VISIBILITY_SECRET`, so nothing appears on the lock screen.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    internal lateinit var browserEngine: GeckoViewBrowserEngine

    @Inject
    internal lateinit var sessionCoordinator: SessionCoordinator

    @Inject
    internal lateinit var processController: ProcessController

    @Inject
    internal lateinit var navigationManager: NavigationManager

    private val browserViewModel: BrowserViewModel by viewModels()

    /** Guide of the first run. The settings open the guide again with a ViewModel of their own. */
    private val guideViewModel: GuideViewModel by viewModels()

    /**
     * Remembers which Gecko session is currently attached to [geckoView] so the Activity
     * never calls `setSession` twice for the same instance.
     */
    private var attachedSession: GeckoSession? = null

    /** `true` when the clipboard changed while this activity was in the foreground. */
    private var hasCopiedInApp: Boolean = false

    /** Shows the notification at once when the user allows it, as the service already runs. */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted && sessionCoordinator.state.value is SessionState.Active) {
                startSessionNotification()
            }
        }

    private val geckoView: GeckoView by lazy(LazyThreadSafetyMode.NONE) {
        GeckoView(this)
    }

    /**
     * Enables screenshot blocking before Compose content is attached and starts the browser UI.
     *
     * `FLAG_SECURE` is set unconditionally because it prevents screenshots and also
     * hides the app's contents from the Recents screen preview.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        browserViewModel
        observeInAppCopies()
        observeActiveSession()
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        browserEngine.isFullScreen.value -> browserEngine.exitFullScreen()
                        browserEngine.canGoBack -> browserEngine.goBack()
                    }
                }
            },
        )
        enableEdgeToEdge()
        setContent {
            ProportionalDensity {
                PrivateTextInput {
                    MainActivityContent()
                }
            }
        }
    }

    /**
     * Clears the system clipboard when the app leaves the foreground, but only if it changed while
     * the app was in front. Anything older was copied in another app and is not ours to erase.
     */
    override fun onPause() {
        super.onPause()
        if (hasCopiedInApp) {
            hasCopiedInApp = false
            getSystemService(ClipboardManager::class.java)?.clearPrimaryClip()
        }
    }

    /** Cancels a pending background wipe when the browser returns to the foreground. */
    override fun onStart() {
        super.onStart()
        browserEngine.setHostVisible(true)
        sessionCoordinator.onAppForegrounded()
    }

    /** Restores page-driven fullscreen state after the Activity returns to the foreground. */
    override fun onResume() {
        super.onResume()
        applyFullScreenSystemUi(browserEngine.isFullScreen.value)
    }

    /**
     * Leaves page fullscreen immediately when the device rotates so Gecko content and system
     * bars stay in sync without recreating the activity.
     *
     * @param newConfig Updated device configuration delivered by the system.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (
            browserEngine.isFullScreen.value &&
            newConfig.orientation == Configuration.ORIENTATION_PORTRAIT
        ) {
            browserEngine.exitFullScreen()
            applyFullScreenSystemUi(isFullScreen = false)
        } else {
            applyFullScreenSystemUi(browserEngine.isFullScreen.value)
        }
    }

    /** Notifies the ViewModel when an active private session is backgrounded. */
    override fun onStop() {
        if (browserViewModel.uiState.value.data?.sessionActive == true) {
            browserViewModel.onEvent(BrowserIntent.AppBackgrounded)
        }
        browserEngine.setHostVisible(false)
        sessionCoordinator.onAppBackgrounded()
        super.onStop()
    }

    /**
     * Re-applies immersive mode after focus changes because GeckoView fullscreen content can
     * temporarily cause the system bars to reappear.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyFullScreenSystemUi(browserEngine.isFullScreen.value)
        }
    }

    private fun observeInAppCopies() {
        val clipboardManager = getSystemService(ClipboardManager::class.java) ?: return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                clipboardManager.primaryClipChanges().collect { hasCopiedInApp = true }
            }
        }
    }

    /**
     * Shows the notification from the start of the session, as Android would refuse it once the user
     * has left, and again on every return to the app, in case the user dismissed it.
     */
    private fun observeActiveSession() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                sessionCoordinator.state.collect { state ->
                    if (state is SessionState.Starting || state is SessionState.Active) {
                        startSessionNotification()
                    }
                }
            }
        }
    }

    /** The browser must keep working if Android refuses to start the service. */
    private fun startSessionNotification() {
        runCatching { SessionNotificationService.start(this) }
    }

    /**
     * Asks whether notifications may be shown, until the user answers. After a refusal they can
     * still allow them in the system settings.
     */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val isGranted = ContextCompat.checkSelfPermission(this, permission) ==
            PackageManager.PERMISSION_GRANTED
        if (isGranted || shouldShowRequestPermissionRationale(permission)) return
        notificationPermission.launch(permission)
    }

    private fun ClipboardManager.primaryClipChanges(): Flow<Unit> = callbackFlow {
        val listener = ClipboardManager.OnPrimaryClipChangedListener { trySend(Unit) }
        addPrimaryClipChangedListener(listener)
        awaitClose { removePrimaryClipChangedListener(listener) }
    }

    @Composable
    private fun MainActivityContent() {
        val uiState by browserViewModel.uiState.collectAsStateWithLifecycle()
        val guideState by guideViewModel.guideState.collectAsStateWithLifecycle()

        // Re-attach GeckoView whenever the active tab changes so that every tab switch
        // displays the newly active GeckoSession (owned by TabManagerImpl).
        LaunchedEffect(uiState.data?.tabManagerState?.activeTabId) {
            browserEngine.currentSession?.let { session ->
                if (attachedSession !== session) {
                    geckoView.setSession(session)
                    attachedSession = session
                }
            }
        }

        LaunchedEffect(browserEngine) {
            browserEngine.reopenedSessions.collect { session ->
                if (attachedSession === session) {
                    geckoView.releaseSession()
                    geckoView.setSession(session)
                }
            }
        }

        LaunchedEffect(uiState.data?.isFullScreen) {
            applyFullScreenSystemUi(uiState.data?.isFullScreen == true)
        }

        LaunchedEffect(browserViewModel) {
            browserViewModel.uiEffect.collect { event ->
                when (event) {
                    is BrowserEvent.ShowError -> {
                        Toast.makeText(this@MainActivity, event.message, Toast.LENGTH_SHORT).show()
                    }
                    is BrowserEvent.CaptureThumbnail -> captureTabThumbnail(event.tabId)
                }
            }
        }

        // The guide of the first run comes before the question of the system.
        val canAskForNotifications =
            uiState.data?.sessionActive == true && guideState.isFirstRun == false
        LaunchedEffect(canAskForNotifications) {
            if (canAskForNotifications) askForNotifications()
        }

        LaunchedEffect(sessionCoordinator) {
            sessionCoordinator.terminationRequests.collect {
                finishAndRemoveTask()
                processController.killCurrentProcess()
            }
        }

        IncognitAllPrivateBrowserTheme {
            AppNavigation(
                navigationManager = navigationManager,
                guideState = guideState,
                onGuideEvent = guideViewModel::onEvent,
                browserScreenState = BrowserScreenState(
                    uiState = uiState,
                    geckoView = geckoView,
                    onIntent = browserViewModel::onEvent,
                    onShowTabSwitcher = browserViewModel::onShowTabSwitcher,
                    onHideTabSwitcher = browserViewModel::onHideTabSwitcher,
                    onNewTab = browserViewModel::onNewTab,
                    onCloseTab = browserViewModel::onDismissTabFromSwitcher,
                    onTabSwitcherSearchChanged = browserViewModel::onTabSwitcherSearchChanged,
                    onSwitchToTab = browserViewModel::onSwitchToTab,
                    onNavigateToSettings = browserViewModel::onNavigateToSettings,
                    onOpenPrivacyPolicy = browserViewModel::onOpenPrivacyPolicy,
                    onOpenLinkInNewTab = browserViewModel::onOpenLinkInNewTab,
                    onOpenLinkHere = browserViewModel::onOpenLinkHere,
                    onCopyLink = browserViewModel::onCopyLink,
                    onDismissContextMenu = browserViewModel::onDismissContextMenu,
                ),
            )
        }
    }

    /**
     * Captures a [THUMBNAIL_WIDTH]×[THUMBNAIL_HEIGHT] PNG snapshot of the GeckoView surface
     * via [PixelCopy] and delivers the bytes to [BrowserViewModel.onThumbnailCaptured].
     *
     * [PixelCopy] reads directly from the hardware-composited SurfaceView layer owned by
     * GeckoView, which avoids acquiring a secondary GeckoDisplay (the root cause of the
     * "Display already acquired" crash in the previous `acquireDisplay`-based approach).
     *
     * The capture is skipped silently if GeckoView has no child [SurfaceView] yet (e.g.
     * the page is blank or the view has not been laid out).
     *
     * @param tabId ID of the tab whose thumbnail entry should be updated.
     */
    private fun captureTabThumbnail(tabId: UUID) {
        // A tab closed from the tab list makes another one active before its session is attached. The
        // surface, alive below the list, still shows the closed tab, which must not be stored.
        if (attachedSession !== browserEngine.currentSession) return
        val surface = findFirstSurfaceView(geckoView) ?: return
        // Abort if GeckoView just detached this SurfaceView (e.g. during a tab switch).
        // PixelCopy throws IllegalArgumentException when the underlying Surface is gone.
        if (!surface.holder.surface.isValid) return
        lifecycleScope.launch {
            val bitmap = Bitmap.createBitmap(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT, Bitmap.Config.ARGB_8888)
            val result = suspendCancellableCoroutine { cont ->
                PixelCopy.request(
                    surface,
                    bitmap,
                    { copyResult -> cont.resume(copyResult) },
                    Handler(Looper.getMainLooper()),
                )
            }
            if (result != PixelCopy.SUCCESS) return@launch
            val bytes = withContext(Dispatchers.Default) {
                runCatching {
                    ByteArrayOutputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 85, out)
                        out.toByteArray()
                    }
                }.getOrNull()
            } ?: return@launch
            browserViewModel.onThumbnailCaptured(tabId, bytes)
        }
    }

    /**
     * Walks [root]'s view hierarchy depth-first and returns the first [SurfaceView] found,
     * or `null` if none exists.
     *
     * GeckoView embeds its compositor surface as a [SurfaceView] child. [PixelCopy] needs
     * a direct reference to that surface rather than the containing [GeckoView] wrapper.
     */
    private fun findFirstSurfaceView(root: View): SurfaceView? {
        if (root is SurfaceView) return root
        if (root !is ViewGroup) return null
        for (i in 0 until root.childCount) {
            val found = findFirstSurfaceView(root.getChildAt(i))
            if (found != null) return found
        }
        return null
    }

    /**
     * Keeps the host window consistent with page-driven fullscreen while always presenting
     * dark-theme system chrome.
     *
     * @param isFullScreen `true` when the page should own the full display.
     */
    private fun applyFullScreenSystemUi(isFullScreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val attributes = window.attributes
        window.statusBarColor = if (isFullScreen) Color.BLACK else Color.TRANSPARENT
        window.navigationBarColor = if (isFullScreen) Color.BLACK else Color.TRANSPARENT
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (isFullScreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        window.attributes = attributes
    }

    private companion object {
        const val THUMBNAIL_WIDTH  = 400
        const val THUMBNAIL_HEIGHT = 250
    }
}
