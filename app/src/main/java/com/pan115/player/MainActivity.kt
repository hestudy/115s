package com.pan115.player

import android.graphics.Color as AndroidColor
import android.os.Bundle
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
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

private sealed interface AppRoute {
    data object Bootstrapping : AppRoute
    data object Login : AppRoute
    data object Browser : AppRoute
    data class Player(val request: PlayerLaunchRequest) : AppRoute
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        val container = (application as Pan115App).container

        setContent {
            Pan115Theme {
                Pan115Root(container = container)
            }
        }
    }
}

@Composable
private fun Pan115Root(container: AppContainer) {
    var route by remember { mutableStateOf<AppRoute>(AppRoute.Bootstrapping) }
    var browserRefreshToken by remember { mutableStateOf(0) }
    var showUpdateDialogOnLogin by remember { mutableStateOf(false) }

    val updateVm: UpdateViewModel = viewModel(
        key = "app_update_vm",
        factory = UpdateViewModel.Factory(
            updateService = container.appUpdateService,
            updatesDirProvider = container.updatesDirectoryProvider
        )
    )
    val updateState by updateVm.uiState.collectAsState()

    LaunchedEffect(Unit) {
        val cred = container.repository.hydrateSession()
        route = if (cred.isValid()) AppRoute.Browser else AppRoute.Login
        updateVm.autoCheckOnce()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                if (targetState is AppRoute.Player) {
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
                    val loginVm: LoginViewModel = viewModel(
                        key = "login_vm",
                        factory = LoginViewModel.Factory(container.repository)
                    )
                    LoginScreen(
                        viewModel = loginVm,
                        updateState = updateState,
                        onOpenUpdateDialog = {
                            showUpdateDialogOnLogin = true
                            updateVm.openAvailableDialogIfPresent()
                        },
                        onLoginSuccess = {
                            showUpdateDialogOnLogin = false
                            route = AppRoute.Browser
                        }
                    )
                }

                AppRoute.Browser -> {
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
                        onCheckForUpdate = {
                            if (updateState.latestRelease != null) {
                                updateVm.openAvailableDialogIfPresent()
                            } else {
                                updateVm.checkForUpdate(silent = false)
                            }
                        },
                        onPlayVideo = { item ->
                            route = AppRoute.Player(
                                PlayerLaunchRequest(
                                    pickCode = item.pickCode,
                                    fileId = item.id,
                                    parentId = item.parentId,
                                    title = item.name,
                                    sizeBytes = item.sizeBytes,
                                    sha1 = item.sha1,
                                    thumbUrl = item.thumbUrl,
                                    durationSeconds = item.durationSeconds
                                )
                            )
                        },
                        onPlayHistory = { hist ->
                            route = AppRoute.Player(
                                PlayerLaunchRequest(
                                    pickCode = hist.pickCode,
                                    fileId = hist.fileId,
                                    parentId = hist.parentId,
                                    title = hist.title,
                                    sizeBytes = hist.sizeBytes,
                                    sha1 = hist.sha1,
                                    durationSeconds = hist.durationMs / 1000L
                                )
                            )
                        },
                        onRequireLogin = {
                            showUpdateDialogOnLogin = false
                            route = AppRoute.Login
                        }
                    )
                }

                is AppRoute.Player -> {
                    val playerVm: PlayerViewModel = viewModel(
                        key = "player_${active.request.pickCode}",
                        factory = PlayerViewModel.Factory(active.request, container.repository)
                    )
                    PlayerScreen(
                        viewModel = playerVm,
                        mediaOkHttpClient = container.mediaOkHttpClient,
                        onBack = {
                            browserRefreshToken++
                            route = AppRoute.Browser
                        },
                        onRequireLogin = {
                            route = AppRoute.Login
                        }
                    )
                }
            }
        }

        val allowUpdateOverlay = route == AppRoute.Browser ||
            (route == AppRoute.Login && showUpdateDialogOnLogin)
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
