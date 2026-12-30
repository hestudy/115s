package com.pan115.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pan115.player.data.model.CloudItem
import com.pan115.player.ui.browser.BrowserScreen
import com.pan115.player.ui.browser.BrowserViewModel
import com.pan115.player.ui.login.LoginScreen
import com.pan115.player.ui.login.LoginViewModel
import com.pan115.player.ui.player.PlayerLaunchRequest
import com.pan115.player.ui.player.PlayerScreen
import com.pan115.player.ui.player.PlayerViewModel
import com.pan115.player.ui.theme.LiquidAuroraBackdrop
import com.pan115.player.ui.theme.Pan115Theme
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.update.LiquidUpdateDialogOverlay
import com.pan115.player.ui.update.UpdateViewModel
import kotlinx.coroutines.launch

private sealed interface AppRoute {
    data object Bootstrapping : AppRoute
    data object Login : AppRoute
    data object Browser : AppRoute
    data class Player(
        val request: PlayerLaunchRequest,
        val playlist: List<PlayerLaunchRequest> = emptyList(),
        val playlistIndex: Int = -1,
        val launchId: Long = 0L
    ) : AppRoute
}

class MainActivity : ComponentActivity() {

    private var isInPipModeState by mutableStateOf(false)
    private var pipToggleActionToken by mutableIntStateOf(0)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_PLAY) {
                pipToggleActionToken++
            }
        }
    }

    private fun supportsPip(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun buildPipParams(videoAspectRatio: Float, isPlaying: Boolean): PictureInPictureParams {
        val clamped = videoAspectRatio.coerceIn(0.5f, 2.35f)
        val width = (clamped * 1000f).toInt().coerceAtLeast(1)
        val intent = Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val label = if (isPlaying) "暂停" else "播放"
        val toggleAction = RemoteAction(
            Icon.createWithResource(this, iconRes),
            label,
            label,
            pendingIntent
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(width, 1000))
            .setActions(listOf(toggleAction))
            .build()
    }

    private fun enterPlayerPip(videoAspectRatio: Float, isPlaying: Boolean) {
        if (!supportsPip()) return
        runCatching { enterPictureInPictureMode(buildPipParams(videoAspectRatio, isPlaying)) }
    }

    private fun updatePlayerPipParams(videoAspectRatio: Float, isPlaying: Boolean) {
        if (!supportsPip() || !isInPictureInPictureMode) return
        runCatching { setPictureInPictureParams(buildPipParams(videoAspectRatio, isPlaying)) }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_PLAY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val container = (application as Pan115App).container

        setContent {
            Pan115Theme {
                Pan115Root(
                    activity = this,
                    container = container,
                    isInPipMode = isInPipModeState,
                    canEnterPip = supportsPip(),
                    pipToggleActionToken = pipToggleActionToken,
                    onEnterPip = ::enterPlayerPip,
                    onUpdatePipParams = ::updatePlayerPipParams
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PIP_TOGGLE_PLAY = "com.pan115.player.action.PIP_TOGGLE_PLAY"
    }
}

private fun CloudItem.toPlayerLaunchRequest(): PlayerLaunchRequest = PlayerLaunchRequest(
    pickCode = pickCode,
    fileId = id,
    parentId = parentId,
    title = name,
    sizeBytes = sizeBytes,
    sha1 = sha1,
    thumbUrl = thumbUrl,
    durationSeconds = durationSeconds
)

@Composable
private fun Pan115Root(
    activity: ComponentActivity,
    container: AppContainer,
    isInPipMode: Boolean,
    canEnterPip: Boolean,
    pipToggleActionToken: Int,
    onEnterPip: (Float, Boolean) -> Unit,
    onUpdatePipParams: (Float, Boolean) -> Unit
) {
    val rootScope = rememberCoroutineScope()
    var route by remember { mutableStateOf<AppRoute>(AppRoute.Bootstrapping) }
    var browserRefreshToken by remember { mutableIntStateOf(0) }
    var browserSessionKey by remember { mutableIntStateOf(0) }
    var playerLaunchSeq by remember { mutableLongStateOf(1L) }
    var showUpdateDialogOnLogin by remember { mutableStateOf(false) }
    var loginAuthNotice by remember { mutableStateOf<String?>(null) }
    val browserGridState = remember(browserSessionKey) { LazyGridState() }
    val isInPlayerRoute = route is AppRoute.Player

    // Scoped ViewModelStoreOwner for the active logged-in Browser session; cleared on logout/re-login
    // so old BrowserViewModel collectors and background cover jobs can never leak across accounts.
    val browserStoreOwner = remember(browserSessionKey) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(browserSessionKey) {
        onDispose {
            browserStoreOwner.viewModelStore.clear()
        }
    }

    DisposableEffect(isInPlayerRoute) {
        if (!isInPlayerRoute) return@DisposableEffect onDispose {}
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity.window.attributes = activity.window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val navigateToLoginAfterAuthLoss: () -> Unit = {
        val wasUnexpectedAuthLoss = container.repository.currentCredential().isValid()
        showUpdateDialogOnLogin = false
        rootScope.launch {
            container.repository.clearExpiredSession()
            if (wasUnexpectedAuthLoss) {
                loginAuthNotice = "登录状态已失效，请重新登录"
            }
            browserSessionKey++
            route = AppRoute.Login
        }
    }

    val updateVm: UpdateViewModel = viewModel(
        key = "app_update_vm",
        factory = UpdateViewModel.Factory(
            updateService = container.appUpdateService,
            updatesDirProvider = container.updatesDirectoryProvider
        )
    )
    val updateState by updateVm.uiState.collectAsState()

    LaunchedEffect(Unit) {
        val cred = runCatching { container.repository.hydrateSession() }.getOrNull()
        route = if (cred?.isValid() == true) AppRoute.Browser else AppRoute.Login
        updateVm.autoCheckOnce()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(route) {
        if (route == AppRoute.Browser) {
            rootScope.launch {
                runCatching { container.repository.maintainSessionIfDue() }
            }
        }
    }
    DisposableEffect(lifecycleOwner, route) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && route == AppRoute.Browser) {
                rootScope.launch {
                    runCatching { container.repository.maintainSessionIfDue() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                if (initialState is AppRoute.Player && targetState is AppRoute.Player) {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                } else if (targetState is AppRoute.Player) {
                    (scaleIn(initialScale = 0.94f, animationSpec = tween(260)) + fadeIn(tween(220))) togetherWith
                        (scaleOut(targetScale = 1.03f, animationSpec = tween(200)) + fadeOut(tween(180)))
                } else if (initialState is AppRoute.Player) {
                    (scaleIn(initialScale = 1.03f, animationSpec = tween(240)) + fadeIn(tween(220))) togetherWith
                        (scaleOut(targetScale = 0.94f, animationSpec = tween(180)) + fadeOut(tween(160)))
                } else {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                }
            },
            label = "app_route_transition"
        ) { active ->
            when (active) {
                AppRoute.Bootstrapping -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidAuroraBackdrop()
                        CircularProgressIndicator(color = SkyAccent)
                    }
                }

                AppRoute.Login -> {
                    val loginStoreOwner = remember(browserSessionKey) {
                        object : ViewModelStoreOwner {
                            override val viewModelStore: ViewModelStore = ViewModelStore()
                        }
                    }
                    DisposableEffect(loginStoreOwner) {
                        onDispose {
                            loginStoreOwner.viewModelStore.clear()
                        }
                    }
                    CompositionLocalProvider(LocalViewModelStoreOwner provides loginStoreOwner) {
                        val loginVm: LoginViewModel = viewModel(
                            key = "login_vm",
                            factory = LoginViewModel.Factory(container.repository)
                        )
                        LoginScreen(
                            viewModel = loginVm,
                            updateState = updateState,
                            initialNotice = loginAuthNotice,
                            onConsumeNotice = { loginAuthNotice = null },
                            onOpenUpdateDialog = {
                                showUpdateDialogOnLogin = true
                                updateVm.openAvailableDialogIfPresent()
                            },
                            onLoginSuccess = {
                                showUpdateDialogOnLogin = false
                                loginAuthNotice = null
                                route = AppRoute.Browser
                            }
                        )
                    }
                }

                AppRoute.Browser -> {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides browserStoreOwner) {
                        val browserVm: BrowserViewModel = viewModel(
                            key = "browser_vm",
                            factory = BrowserViewModel.Factory(container.repository)
                        )
                        LaunchedEffect(browserRefreshToken) {
                            if (browserRefreshToken > 0) {
                                browserVm.reloadLocalStateAfterPlayback()
                            }
                        }
                        BrowserScreen(
                            viewModel = browserVm,
                            updateState = updateState,
                            gridState = browserGridState,
                            mediaOkHttpClient = container.mediaOkHttpClient,
                            onCheckForUpdate = {
                                if (updateState.latestRelease != null) {
                                    updateVm.openAvailableDialogIfPresent()
                                } else {
                                    updateVm.checkForUpdate(silent = false)
                                }
                            },
                            onPlayVideo = { item, playlistItems ->
                                browserVm.pauseBackgroundWorkForPlayback()
                                val targetReq = item.toPlayerLaunchRequest()
                                val playlistReqs = playlistItems.map { it.toPlayerLaunchRequest() }
                                val idx = playlistReqs.indexOfFirst { it.pickCode == targetReq.pickCode }
                                route = AppRoute.Player(
                                    request = targetReq,
                                    playlist = if (idx >= 0) playlistReqs else listOf(targetReq),
                                    playlistIndex = if (idx >= 0) idx else 0,
                                    launchId = playerLaunchSeq++
                                )
                            },
                            onPlayHistory = { hist ->
                                browserVm.pauseBackgroundWorkForPlayback()
                                val req = PlayerLaunchRequest(
                                    pickCode = hist.pickCode,
                                    fileId = hist.fileId,
                                    parentId = hist.parentId,
                                    title = hist.title,
                                    sizeBytes = hist.sizeBytes,
                                    sha1 = hist.sha1,
                                    durationSeconds = hist.durationMs / 1000L
                                )
                                route = AppRoute.Player(
                                    request = req,
                                    playlist = listOf(req),
                                    playlistIndex = 0,
                                    launchId = playerLaunchSeq++
                                )
                            },
                            onRequireLogin = navigateToLoginAfterAuthLoss
                        )
                    }
                }

                is AppRoute.Player -> {
                    val sessionStoreOwner = remember(active.launchId) {
                        object : ViewModelStoreOwner {
                            override val viewModelStore: ViewModelStore = ViewModelStore()
                        }
                    }
                    DisposableEffect(active.launchId) {
                        onDispose {
                            sessionStoreOwner.viewModelStore.clear()
                        }
                    }
                    CompositionLocalProvider(LocalViewModelStoreOwner provides sessionStoreOwner) {
                        val playerVm: PlayerViewModel = viewModel(
                            key = "player_${active.launchId}",
                            factory = PlayerViewModel.Factory(active.request, container.repository)
                        )
                        val hasPrev = active.playlistIndex > 0 && active.playlist.isNotEmpty()
                        val hasNext = active.playlistIndex in 0 until (active.playlist.size - 1)
                        PlayerScreen(
                            viewModel = playerVm,
                            mediaOkHttpClient = container.mediaOkHttpClient,
                            isInPipMode = isInPipMode,
                            canEnterPip = canEnterPip,
                            pipToggleActionToken = pipToggleActionToken,
                            onEnterPip = onEnterPip,
                            onUpdatePipParams = onUpdatePipParams,
                            hasPreviousEpisode = hasPrev,
                            hasNextEpisode = hasNext,
                            onPreviousEpisode = {
                                if (hasPrev) {
                                    val prevIdx = active.playlistIndex - 1
                                    browserRefreshToken++
                                    route = active.copy(
                                        request = active.playlist[prevIdx],
                                        playlistIndex = prevIdx,
                                        launchId = playerLaunchSeq++
                                    )
                                }
                            },
                            onNextEpisode = {
                                if (hasNext) {
                                    val nextIdx = active.playlistIndex + 1
                                    browserRefreshToken++
                                    route = active.copy(
                                        request = active.playlist[nextIdx],
                                        playlistIndex = nextIdx,
                                        launchId = playerLaunchSeq++
                                    )
                                }
                            },
                            onBack = {
                                browserRefreshToken++
                                route = AppRoute.Browser
                            },
                            onRequireLogin = navigateToLoginAfterAuthLoss
                        )
                    }
                }
            }
        }

        val allowUpdateOverlay = !isInPipMode && (
            route == AppRoute.Browser ||
                (route == AppRoute.Login && showUpdateDialogOnLogin)
            )
        if (allowUpdateOverlay) {
            LiquidUpdateDialogOverlay(
                uiState = updateState,
                onStartDownload = updateVm::startDownload,
                onCancelDownload = updateVm::cancelDownload,
                onDismiss = {
                    showUpdateDialogOnLogin = false
                    updateVm.dismissDialog()
                },
                onInstallPermissionRequired = updateVm::markInstallPermissionRequired,
                onInstallError = updateVm::reportInstallError
            )
        }
    }
}
