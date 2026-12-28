package com.pan115.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.pan115.player.domain.BoostSpeedHelper
import com.pan115.player.domain.BtFolderProcessor
import com.pan115.player.ui.common.RiskControlWebDialog
import com.pan115.player.ui.theme.EmeraldOk
import com.pan115.player.ui.theme.GlassFillDark
import com.pan115.player.ui.theme.GlassFillElevated
import com.pan115.player.ui.theme.GlassFillHud
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.LiquidGlassIconButton
import com.pan115.player.ui.theme.LiquidGlassPill
import com.pan115.player.ui.theme.LiquidGlassSurface
import com.pan115.player.ui.theme.LiquidMotion
import com.pan115.player.ui.theme.MicroBadgeTextStyle
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import com.pan115.player.ui.theme.TextSecondary
import com.pan115.player.ui.theme.VipAmber
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PlayerAspectMode(val label: String) {
    FIT("适应"),
    FILL("铺满"),
    RATIO_16_9("16:9")
}

sealed interface GestureHudFeedback {
    data class Brightness(val fraction: Float) : GestureHudFeedback
    data class Volume(val fraction: Float) : GestureHudFeedback
    data class SeekJump(val deltaSeconds: Int) : GestureHudFeedback
    data class Notice(val message: String) : GestureHudFeedback
}

private enum class DragGestureAxis {
    NONE, HORIZONTAL_SEEK, VERTICAL_BRIGHTNESS, VERTICAL_VOLUME
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    mediaOkHttpClient: OkHttpClient,
    onBack: () -> Unit,
    onRequireLogin: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsState()
    val credential by viewModel.credential.collectAsState()

    var showControls by remember { mutableStateOf(true) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var showLockOrb by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(uiState.request.durationSeconds * 1000L) }
    var bufferedPosMs by remember { mutableLongStateOf(0L) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var aspectMode by remember { mutableStateOf(PlayerAspectMode.FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isLongPressBoosting by remember { mutableStateOf(false) }
    var activeBoostSpeed by remember { mutableFloatStateOf(uiState.longPressBoostSpeed) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }
    var scrubOriginMs by remember { mutableLongStateOf(0L) }
    var gestureFeedback by remember { mutableStateOf<GestureHudFeedback?>(null) }
    var resumePromptMs by remember { mutableStateOf<Long?>(null) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var autoCoverCaptured by remember { mutableStateOf(uiState.hasLocalCover) }

    val mainTextureViewRef = remember { mutableStateOf<TextureView?>(null) }

    val previewEngine = remember(context) {
        RealTimeFramePreviewEngine(context, mediaOkHttpClient, scope)
    }
    val previewMode by previewEngine.mode.collectAsState()
    val fallbackPreviewBitmap by previewEngine.fallbackBitmap.collectAsState()
    val isPreviewReady by previewEngine.isFrameReady.collectAsState()

    // Intercept system Back so open menus close cleanly and locked screen prevents accidental exit
    BackHandler(enabled = showSpeedMenu || showQualityMenu || isScreenLocked) {
        when {
            showSpeedMenu -> showSpeedMenu = false
            showQualityMenu -> showQualityMenu = false
            isScreenLocked -> {
                showLockOrb = true
                gestureFeedback = GestureHudFeedback.Notice("屏幕已锁定，轻触左侧锁图标解锁")
            }
        }
    }

    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            previewEngine.release()
        }
    }

    LaunchedEffect(uiState.authExpired) {
        if (uiState.authExpired) onRequireLogin()
    }

    LaunchedEffect(uiState.playInfo) {
        previewEngine.prepare(uiState.playInfo?.previewStream)
    }

    LaunchedEffect(uiState.streamVersion) {
        if (uiState.streamVersion == 1 && uiState.seekTargetOnLoadMs > 3_000L) {
            resumePromptMs = uiState.seekTargetOnLoadMs
        }
    }

    LaunchedEffect(resumePromptMs) {
        if (resumePromptMs != null) {
            delay(5000L)
            resumePromptMs = null
        }
    }

    LaunchedEffect(showLockOrb, isScreenLocked) {
        if (isScreenLocked && showLockOrb) {
            delay(3000L)
            showLockOrb = false
        }
    }

    val exoPlayer = remember(uiState.streamVersion) {
        val activeStream = uiState.activeStream ?: return@remember null
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        val dataSourceFactory = OkHttpDataSource.Factory(mediaOkHttpClient)
            .setDefaultRequestProperties(activeStream.headers)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 90_000, 2_000, 4_000)
            .setTargetBufferBytes(64 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                val itemBuilder = MediaItem.Builder().setUri(Uri.parse(activeStream.url))
                if (activeStream.isHls) {
                    itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                setMediaItem(itemBuilder.build())
                if (uiState.seekTargetOnLoadMs > 0L) {
                    seekTo(uiState.seekTargetOnLoadMs)
                }
                playbackParameters = PlaybackParameters(playbackSpeed)
                playWhenReady = true
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    if (player.duration != C.TIME_UNSET && player.duration > 0L) {
                        durationMs = player.duration
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpCause = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()
                if (httpCause != null) {
                    val handled = viewModel.handleHttpPlaybackError(httpCause.responseCode, player.currentPosition)
                    if (handled) {
                        playbackError = "直链已过期，正在自动续签..."
                        return
                    }
                }
                playbackError = "播放失败：${error.errorCodeName} (${error.message ?: "请尝试切换清晰度"})"
            }
        }
        player.addListener(listener)
        mainTextureViewRef.value?.let { player.setVideoTextureView(it) }

        onDispose {
            val finalPos = player.currentPosition.coerceAtLeast(0L)
            val finalDur = if (player.duration != C.TIME_UNSET) player.duration else durationMs
            if (finalPos > 0L) {
                viewModel.saveProgress(finalPos, finalDur)
            }
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (exoPlayer != null) {
            if (!isScrubbing) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            bufferedPosMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            if (exoPlayer.duration != C.TIME_UNSET && exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            if (tick % 20 == 0 && currentPosMs > 2_000L) {
                viewModel.saveProgress(currentPosMs, durationMs)
            }
            if (!autoCoverCaptured && isPlaying && currentPosMs >= 3_000L) {
                mainTextureViewRef.value?.bitmap?.let { bmp ->
                    if (!isMostlyBlackBitmap(bmp)) {
                        autoCoverCaptured = true
                        viewModel.saveFrameAsCover(bmp, isAutoCapture = true)
                    } else {
                        bmp.recycle()
                    }
                }
            }
            tick++
            delay(500L)
        }
    }

    LaunchedEffect(showControls, isPlaying, isScrubbing, showQualityMenu, showSpeedMenu, isScreenLocked) {
        if (isScreenLocked) {
            showControls = false
        } else if (showControls && isPlaying && !isScrubbing && !showQualityMenu && !showSpeedMenu) {
            delay(4000L)
            showControls = false
        }
    }

    LaunchedEffect(gestureFeedback) {
        if (gestureFeedback != null) {
            delay(1400L)
            gestureFeedback = null
        }
    }

    LaunchedEffect(uiState.coverToastMessage) {
        if (uiState.coverToastMessage != null) {
            delay(2000L)
            viewModel.consumeCoverToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .testTag("player_root")
    ) {
        // 1. Main Video TextureView Layer (bounded by BOTH width & height in portrait & landscape)
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val containerW = maxWidth
            val containerH = maxHeight
            val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else 16f / 9f
            val targetRatio = when (aspectMode) {
                PlayerAspectMode.FIT -> videoAspectRatio.coerceIn(0.4f, 3.0f)
                PlayerAspectMode.RATIO_16_9 -> 16f / 9f
                PlayerAspectMode.FILL -> containerRatio
            }
            val videoModifier = if (aspectMode == PlayerAspectMode.FILL) {
                Modifier.fillMaxSize()
            } else if (containerRatio > targetRatio) {
                Modifier.size(width = containerH * targetRatio, height = containerH)
            } else {
                Modifier.size(width = containerW, height = containerW / targetRatio)
            }

            AndroidView(
                modifier = videoModifier,
                factory = { ctx ->
                    TextureView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        mainTextureViewRef.value = this
                        exoPlayer?.setVideoTextureView(this)
                    }
                },
                update = { tv ->
                    mainTextureViewRef.value = tv
                    exoPlayer?.setVideoTextureView(tv)
                }
            )
        }

        // 2. Unified Gesture Surface Layer (Respects Screen Lock)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    exoPlayer,
                    durationMs,
                    containerSize,
                    uiState.longPressBoostSpeed,
                    playbackSpeed,
                    isScreenLocked
                ) {
                    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val touchSlop = viewConfiguration.touchSlop
                    val longPressTimeoutMs = 320L
                    val doubleTapTimeoutMs = 170L

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        if (isScreenLocked) {
                            var moved = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                if (ch != null) {
                                    if (abs(ch.position.x - downPos.x) > touchSlop ||
                                        abs(ch.position.y - downPos.y) > touchSlop
                                    ) {
                                        moved = true
                                    }
                                }
                                if (!ev.changes.any { it.pressed }) break
                            }
                            if (!moved) {
                                showLockOrb = !showLockOrb
                            }
                            return@awaitEachGesture
                        }

                        val downTimeMs = System.currentTimeMillis()

                        var releasedEarly = false
                        var movedBeyondSlop = false
                        var lastPos = downPos

                        while (true) {
                            val elapsed = System.currentTimeMillis() - downTimeMs
                            val remaining = longPressTimeoutMs - elapsed
                            if (remaining <= 0L) break

                            val event = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                ?: break

                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                releasedEarly = true
                                break
                            }
                            lastPos = change.position
                            val dx = lastPos.x - downPos.x
                            val dy = lastPos.y - downPos.y
                            if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                                movedBeyondSlop = true
                                break
                            }
                        }

                        if (!releasedEarly && !movedBeyondSlop) {
                            val player = exoPlayer
                            if (player != null) {
                                val baseBoost = uiState.longPressBoostSpeed
                                var currentBoost = baseBoost
                                val wasPlayingBefore = player.isPlaying
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                activeBoostSpeed = currentBoost
                                isLongPressBoosting = true
                                if (!wasPlayingBefore) player.play()
                                player.playbackParameters = PlaybackParameters(currentBoost)

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (!event.changes.any { it.pressed }) break

                                        val activeChange = event.changes.firstOrNull { it.pressed }
                                        if (activeChange != null) {
                                            activeChange.consume()
                                            val dragX = activeChange.position.x - downPos.x
                                            val nextBoost = BoostSpeedHelper.resolveBoostSpeed(
                                                baseBoostSpeed = baseBoost,
                                                horizontalDragPx = dragX,
                                                stepThresholdPx = 180f
                                            )
                                            if (nextBoost != currentBoost) {
                                                currentBoost = nextBoost
                                                activeBoostSpeed = currentBoost
                                                player.playbackParameters = PlaybackParameters(currentBoost)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                } finally {
                                    isLongPressBoosting = false
                                    player.playbackParameters = PlaybackParameters(playbackSpeed)
                                    if (!wasPlayingBefore) player.pause()
                                }
                            }
                        } else if (movedBeyondSlop) {
                            var dragAccumX = lastPos.x - downPos.x
                            var dragAccumY = lastPos.y - downPos.y
                            val axis = if (abs(dragAccumX) > abs(dragAccumY)) {
                                scrubOriginMs = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: currentPosMs
                                scrubTargetMs = scrubOriginMs
                                isScrubbing = true
                                DragGestureAxis.HORIZONTAL_SEEK
                            } else if (downPos.x < containerSize.width / 2f) {
                                DragGestureAxis.VERTICAL_BRIGHTNESS
                            } else {
                                DragGestureAxis.VERTICAL_VOLUME
                            }

                            val initialBrightness = activity?.window?.attributes?.screenBrightness
                                ?.takeIf { it >= 0f } ?: 0.5f
                            val initialVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val activeChange = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (activeChange == null || !activeChange.pressed) break

                                    val delta = activeChange.positionChange()
                                    activeChange.consume()
                                    dragAccumX += delta.x
                                    dragAccumY += delta.y

                                    when (axis) {
                                        DragGestureAxis.HORIZONTAL_SEEK -> {
                                            if (durationMs > 0L) {
                                                val spanMs = (durationMs * 0.08).toLong().coerceIn(45_000L, 300_000L)
                                                val widthPx = containerSize.width.coerceAtLeast(1).toFloat()
                                                val deltaMs = ((dragAccumX / widthPx) * spanMs).toLong()
                                                val target = (scrubOriginMs + deltaMs).coerceIn(0L, durationMs)
                                                scrubTargetMs = target
                                                previewEngine.requestPreviewFrame(target)
                                            }
                                        }
                                        DragGestureAxis.VERTICAL_BRIGHTNESS -> {
                                            val heightPx = containerSize.height.coerceAtLeast(1).toFloat()
                                            val deltaRatio = -dragAccumY / (heightPx * 0.7f)
                                            val next = (initialBrightness + deltaRatio).coerceIn(0.05f, 1.0f)
                                            activity?.window?.let { win ->
                                                val lp = win.attributes
                                                lp.screenBrightness = next
                                                win.attributes = lp
                                            }
                                            gestureFeedback = GestureHudFeedback.Brightness(next)
                                        }
                                        DragGestureAxis.VERTICAL_VOLUME -> {
                                            val heightPx = containerSize.height.coerceAtLeast(1).toFloat()
                                            val deltaRatio = -dragAccumY / (heightPx * 0.7f)
                                            val smoothFraction = ((initialVolume.toFloat() / maxVolume.toFloat()) + deltaRatio)
                                                .coerceIn(0f, 1f)
                                            val next = (smoothFraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                            gestureFeedback = GestureHudFeedback.Volume(smoothFraction)
                                        }
                                        DragGestureAxis.NONE -> Unit
                                    }
                                }
                            } finally {
                                if (axis == DragGestureAxis.HORIZONTAL_SEEK && isScrubbing) {
                                    exoPlayer?.seekTo(scrubTargetMs)
                                    currentPosMs = scrubTargetMs
                                    isScrubbing = false
                                }
                            }
                        } else {
                            val secondDown = withTimeoutOrNull(doubleTapTimeoutMs) {
                                awaitFirstDown(requireUnconsumed = false)
                            }
                            if (secondDown != null &&
                                abs(secondDown.position.x - downPos.x) < touchSlop * 4 &&
                                abs(secondDown.position.y - downPos.y) < touchSlop * 4
                            ) {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (!ev.changes.any { it.pressed }) break
                                }
                                val player = exoPlayer
                                if (player != null) {
                                    val width = containerSize.width.coerceAtLeast(1)
                                    if (secondDown.position.x < width * 0.35f) {
                                        val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
                                        player.seekTo(target)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        gestureFeedback = GestureHudFeedback.SeekJump(-10)
                                    } else if (secondDown.position.x > width * 0.65f) {
                                        val maxDur = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                                        val target = (player.currentPosition + 10_000L).coerceAtMost(maxDur)
                                        player.seekTo(target)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        gestureFeedback = GestureHudFeedback.SeekJump(10)
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (player.isPlaying) player.pause() else player.play()
                                    }
                                }
                            } else {
                                showControls = !showControls
                            }
                        }
                    }
                }
        )

        // 3. Full Liquid Glass Cinema HUD Overlay Layer
        val mediaMetaSubtitle = remember(uiState.activeStream, uiState.request.sizeBytes, aspectMode) {
            buildList {
                uiState.activeStream?.label?.takeIf { it.isNotBlank() }?.let { add(it) }
                BtFolderProcessor.formatFileSize(uiState.request.sizeBytes).takeIf { it.isNotBlank() }?.let { add(it) }
                if (aspectMode != PlayerAspectMode.FIT) add(aspectMode.label)
            }.joinToString(" · ")
        }
        PlayerHudOverlay(
            title = uiState.playInfo?.title ?: uiState.request.title,
            mediaSubtitle = mediaMetaSubtitle,
            activeStreamLabel = uiState.activeStream?.label ?: "清晰度",
            isOriginalStream = uiState.activeStream?.isOriginal == true,
            streams = uiState.playInfo?.streams.orEmpty(),
            activeStreamId = uiState.activeStream?.id,
            previewMode = previewMode,
            isPreviewReady = isPreviewReady,
            fallbackPreviewBitmap = fallbackPreviewBitmap,
            showControls = showControls,
            isScreenLocked = isScreenLocked,
            showLockOrb = showLockOrb,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            isLoadingStream = uiState.isLoading,
            displayError = uiState.errorMessage ?: playbackError,
            currentPosMs = currentPosMs,
            durationMs = durationMs,
            bufferedPosMs = bufferedPosMs,
            aspectMode = aspectMode,
            playbackSpeed = playbackSpeed,
            longPressBoostSpeed = uiState.longPressBoostSpeed,
            isLongPressBoosting = isLongPressBoosting,
            activeBoostSpeed = activeBoostSpeed,
            isLandscape = isLandscape,
            isScrubbing = isScrubbing,
            scrubTargetMs = scrubTargetMs,
            scrubOriginMs = scrubOriginMs,
            gestureFeedback = gestureFeedback,
            coverToastMessage = uiState.coverToastMessage,
            resumePromptMs = resumePromptMs,
            showSpeedMenu = showSpeedMenu,
            showQualityMenu = showQualityMenu,
            onBack = onBack,
            onToggleLock = {
                isScreenLocked = !isScreenLocked
                if (isScreenLocked) {
                    showControls = false
                    showLockOrb = true
                    gestureFeedback = GestureHudFeedback.Notice("已锁定屏幕防误触")
                } else {
                    showLockOrb = false
                    showControls = true
                    gestureFeedback = GestureHudFeedback.Notice("已解锁屏幕")
                }
            },
            onCaptureCover = {
                mainTextureViewRef.value?.bitmap?.let { bmp ->
                    viewModel.saveFrameAsCover(bmp, isAutoCapture = false)
                }
            },
            onCycleAspectMode = {
                aspectMode = when (aspectMode) {
                    PlayerAspectMode.FIT -> PlayerAspectMode.FILL
                    PlayerAspectMode.FILL -> PlayerAspectMode.RATIO_16_9
                    PlayerAspectMode.RATIO_16_9 -> PlayerAspectMode.FIT
                }
                gestureFeedback = GestureHudFeedback.Notice("画面比例：${aspectMode.label}")
            },
            onToggleOrientation = {
                activity?.requestedOrientation = if (!isLandscape) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            },
            onTogglePlayPause = {
                exoPlayer?.let { p ->
                    if (p.isPlaying) p.pause() else p.play()
                }
            },
            onSeekByMs = { deltaMs ->
                exoPlayer?.let { p ->
                    val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                    val target = (p.currentPosition + deltaMs).coerceIn(0L, max)
                    p.seekTo(target)
                    currentPosMs = target
                }
            },
            onScrubChange = { target ->
                if (!isScrubbing) {
                    scrubOriginMs = currentPosMs
                    isScrubbing = true
                }
                scrubTargetMs = target
                previewEngine.requestPreviewFrame(target)
            },
            onScrubFinished = {
                exoPlayer?.seekTo(scrubTargetMs)
                currentPosMs = scrubTargetMs
                isScrubbing = false
            },
            onRestartFromBeginning = {
                resumePromptMs = null
                exoPlayer?.seekTo(0L)
                currentPosMs = 0L
                gestureFeedback = GestureHudFeedback.Notice("已从头开始播放")
            },
            onOpenSpeedMenu = { showSpeedMenu = true },
            onDismissSpeedMenu = { showSpeedMenu = false },
            onSelectPlaybackSpeed = { spd ->
                playbackSpeed = spd
                exoPlayer?.playbackParameters = PlaybackParameters(spd)
                showSpeedMenu = false
            },
            onSelectLongPressBoostSpeed = viewModel::updateLongPressBoostSpeed,
            onOpenQualityMenu = { showQualityMenu = true },
            onDismissQualityMenu = { showQualityMenu = false },
            onSelectStream = { stream ->
                showQualityMenu = false
                if (stream.id != uiState.activeStream?.id) {
                    viewModel.switchStream(stream, currentPosMs)
                }
            },
            onRetryLoad = { viewModel.loadVideo() },
            onAttachPreviewTexture = { tv -> previewEngine.attachTextureView(tv) },
            onDetachPreviewTexture = { previewEngine.attachTextureView(null) }
        )
    }

    uiState.riskControlUrl?.let { url ->
        RiskControlWebDialog(
            verifyUrl = url,
            credential = credential,
            onDismiss = viewModel::dismissRiskControl,
            onVerifiedRetry = {
                viewModel.dismissRiskControl()
                viewModel.loadVideo()
            }
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.PlayerHudOverlay(
    title: String,
    mediaSubtitle: String = "",
    activeStreamLabel: String,
    isOriginalStream: Boolean,
    streams: List<com.pan115.player.data.model.VideoStreamSource>,
    activeStreamId: String?,
    previewMode: PreviewMode,
    isPreviewReady: Boolean,
    fallbackPreviewBitmap: Bitmap?,
    showControls: Boolean,
    isScreenLocked: Boolean,
    showLockOrb: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isLoadingStream: Boolean,
    displayError: String?,
    currentPosMs: Long,
    durationMs: Long,
    bufferedPosMs: Long,
    aspectMode: PlayerAspectMode,
    playbackSpeed: Float,
    longPressBoostSpeed: Float,
    isLongPressBoosting: Boolean,
    activeBoostSpeed: Float,
    isLandscape: Boolean,
    isScrubbing: Boolean,
    scrubTargetMs: Long,
    scrubOriginMs: Long,
    gestureFeedback: GestureHudFeedback?,
    coverToastMessage: String?,
    resumePromptMs: Long?,
    showSpeedMenu: Boolean,
    showQualityMenu: Boolean,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onCaptureCover: () -> Unit,
    onCycleAspectMode: () -> Unit,
    onToggleOrientation: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekByMs: (Long) -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: () -> Unit,
    onRestartFromBeginning: () -> Unit,
    onOpenSpeedMenu: () -> Unit,
    onDismissSpeedMenu: () -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSelectLongPressBoostSpeed: (Float) -> Unit,
    onOpenQualityMenu: () -> Unit,
    onDismissQualityMenu: () -> Unit,
    onSelectStream: (com.pan115.player.data.model.VideoStreamSource) -> Unit,
    onRetryLoad: () -> Unit,
    onAttachPreviewTexture: (TextureView) -> Unit,
    onDetachPreviewTexture: () -> Unit
) {
    // Loading / Buffering Glass Orb (hidden behind modals to prevent double-vision ghosting)
    AnimatedVisibility(
        visible = !(showSpeedMenu || showQualityMenu) &&
            (isLoadingStream || (isBuffering && displayError == null)),
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
        modifier = Modifier.align(Alignment.Center)
    ) {
        LiquidGlassSurface(
            shape = RoundedCornerShape(22.dp),
            tintColor = GlassFillHud
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = SkyAccent, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                if (isLoadingStream) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("正在解析 115 视频流...", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    // Error Glass Overlay
    if (displayError != null && !isLoadingStream) {
        LiquidGlassSurface(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(24.dp),
            shape = RoundedCornerShape(22.dp),
            tintColor = GlassFillElevated
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = displayError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassPill(
                        label = "重新加载",
                        selected = true,
                        onClick = onRetryLoad
                    )
                    val altStream = streams.firstOrNull { it.id != activeStreamId }
                    if (altStream != null) {
                        LiquidGlassPill(
                            label = "切换 ${altStream.label}",
                            selected = false,
                            onClick = { onSelectStream(altStream) }
                        )
                    }
                }
            }
        }
    }

    // Floating Left-Edge Screen Lock / Unlock Control (shared spatial anchor for seamless continuity)
    AnimatedVisibility(
        visible = (!isScreenLocked && showControls && !isScrubbing && !(showSpeedMenu || showQualityMenu)) ||
            (isScreenLocked && showLockOrb),
        enter = scaleIn(LiquidMotion.TactileSpring, initialScale = 0.85f) + fadeIn(tween(140)),
        exit = scaleOut(tween(130), targetScale = 0.9f) + fadeOut(tween(140)),
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 16.dp)
    ) {
        if (isScreenLocked) {
            LiquidGlassPill(
                label = "解锁屏幕",
                selected = true,
                accentColor = VipAmber,
                icon = Icons.Default.LockOpen,
                minHeight = 44.dp,
                onClick = onToggleLock,
                modifier = Modifier.testTag("btn_unlock_screen")
            )
        } else {
            LiquidGlassIconButton(
                icon = Icons.Default.Lock,
                contentDescription = "锁定屏幕",
                onClick = onToggleLock,
                size = 42.dp,
                touchTargetSize = 48.dp,
                iconSize = 19.dp,
                modifier = Modifier.testTag("btn_lock_screen")
            )
        }
    }

    // Animated Liquid-Amber Long-Press Boost Pill
    AnimatedVisibility(
        visible = isLongPressBoosting,
        enter = scaleIn(spring(dampingRatio = 0.68f, stiffness = 500f), initialScale = 0.82f) + fadeIn(tween(140)),
        exit = scaleOut(tween(130), targetScale = 0.88f) + fadeOut(tween(120)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 48.dp)
    ) {
        LongPressBoostCapsule(
            activeBoostSpeed = activeBoostSpeed,
            normalSpeed = playbackSpeed,
            modifier = Modifier.testTag("long_press_boost_pill")
        )
    }

    // Visual Optical HUD Feedback (Brightness / Volume Meter, Double-Tap Directional Jump, Notices)
    val effectiveFeedback = coverToastMessage?.let { GestureHudFeedback.Notice(it) } ?: gestureFeedback
    AnimatedVisibility(
        visible = effectiveFeedback != null && !isScrubbing,
        enter = scaleIn(spring(0.75f, 520f), initialScale = 0.88f) + fadeIn(tween(120)),
        exit = fadeOut(tween(160)),
        modifier = Modifier.align(
            when (effectiveFeedback) {
                is GestureHudFeedback.SeekJump ->
                    if (effectiveFeedback.deltaSeconds < 0) Alignment.CenterStart else Alignment.CenterEnd
                else -> Alignment.Center
            }
        )
    ) {
        when (val fb = effectiveFeedback) {
            is GestureHudFeedback.Brightness -> GestureMeterCapsule(
                icon = Icons.Default.BrightnessHigh,
                label = "亮度",
                fraction = fb.fraction,
                accentColor = VipAmber,
                modifier = Modifier.testTag("gesture_meter_brightness")
            )
            is GestureHudFeedback.Volume -> GestureMeterCapsule(
                icon = if (fb.fraction <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                label = "音量",
                fraction = fb.fraction,
                accentColor = IceCyan,
                modifier = Modifier.testTag("gesture_meter_volume")
            )
            is GestureHudFeedback.SeekJump -> {
                val isForward = fb.deltaSeconds > 0
                LiquidGlassSurface(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    shape = RoundedCornerShape(22.dp),
                    tintColor = GlassFillHud,
                    accentTint = IceCyan,
                    highlightIntensity = 1.25f
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isForward) Icons.Default.FastForward else Icons.Default.FastRewind,
                            contentDescription = null,
                            tint = IceCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isForward) "快进 ${fb.deltaSeconds} 秒" else "快退 ${abs(fb.deltaSeconds)} 秒",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum"))
                        )
                    }
                }
            }
            is GestureHudFeedback.Notice -> {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(50),
                    tintColor = GlassFillHud,
                    highlightIntensity = 1.2f
                ) {
                    Text(
                        text = fb.message,
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum")),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                    )
                }
            }
            null -> Unit
        }
    }

    // Animated Liquid Glass Real-Time Frame Preview Lens (landscape-scaled, zero HUD collision)
    AnimatedVisibility(
        visible = isScrubbing,
        enter = scaleIn(spring(dampingRatio = 0.72f, stiffness = 480f), initialScale = 0.86f) + fadeIn(tween(140)),
        exit = scaleOut(tween(130), targetScale = 0.90f) + fadeOut(tween(120)),
        modifier = Modifier
            .align(Alignment.Center)
            .padding(bottom = if (isLandscape) 24.dp else 56.dp)
    ) {
        RealTimeFramePreviewPopup(
            targetMs = scrubTargetMs,
            originMs = scrubOriginMs,
            durationMs = durationMs,
            previewMode = previewMode,
            isFrameReady = isPreviewReady,
            fallbackBitmap = fallbackPreviewBitmap,
            compactLandscape = isLandscape,
            onAttachTextureView = onAttachPreviewTexture,
            onDetachTextureView = onDetachPreviewTexture,
            modifier = Modifier.testTag("realtime_frame_preview")
        )
    }

    // Transient Resume Banner ("已续播至 12:34 · 从头播放")
    AnimatedVisibility(
        visible = resumePromptMs != null && !isScrubbing && !isScreenLocked && !(showSpeedMenu || showQualityMenu),
        enter = slideInVertically { it / 2 } + fadeIn(tween(180)),
        exit = slideOutVertically { it / 2 } + fadeOut(tween(160)),
        modifier = Modifier
            .align(Alignment.BottomStart)
            .navigationBarsPadding()
            .padding(
                start = 16.dp,
                bottom = if (showControls) (if (isLandscape) 128.dp else 148.dp) else 28.dp
            )
    ) {
        LiquidGlassSurface(
            shape = RoundedCornerShape(50),
            tintColor = Color(0xD90A1323),
            accentTint = IceCyan,
            highlightIntensity = 1.2f,
            modifier = Modifier.testTag("resume_prompt_banner")
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "已从 ${BtFolderProcessor.formatTimeMs(resumePromptMs ?: 0L)} 继续播放",
                    color = TextPrimary,
                    style = MaterialTheme.typography.labelMedium.merge(TextStyle(fontFeatureSettings = "tnum"))
                )
                LiquidGlassPill(
                    label = "从头播放",
                    selected = true,
                    icon = Icons.Default.Replay,
                    minHeight = 30.dp,
                    onClick = onRestartFromBeginning
                )
            }
        }
    }

    // 3. Floating Top Liquid Glass HUD Island (auto-hides during scrub so preview lens never overlaps in landscape)
    AnimatedVisibility(
        visible = !isScreenLocked && showControls && !isScrubbing,
        enter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = 440f)) { -it / 2 } + fadeIn(tween(180)),
        exit = slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(140)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = if (isLandscape) 10.dp else 18.dp)
    ) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            tintColor = GlassFillHud,
            highlightIntensity = 1.15f
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    size = 38.dp,
                    touchTargetSize = 44.dp,
                    iconSize = 19.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (mediaSubtitle.isNotBlank()) {
                        Text(
                            text = mediaSubtitle,
                            color = IceCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MicroBadgeTextStyle,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    LiquidGlassIconButton(
                        icon = Icons.Default.PhotoCamera,
                        contentDescription = "将当前帧设为影片封面",
                        onClick = onCaptureCover,
                        size = 36.dp,
                        touchTargetSize = 44.dp,
                        iconSize = 18.dp
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Default.AspectRatio,
                        contentDescription = "切换画面比例",
                        onClick = onCycleAspectMode,
                        active = aspectMode != PlayerAspectMode.FIT,
                        size = 36.dp,
                        touchTargetSize = 44.dp,
                        iconSize = 18.dp
                    )
                    LiquidGlassIconButton(
                        icon = Icons.Default.ScreenRotation,
                        contentDescription = "旋转横竖屏",
                        onClick = onToggleOrientation,
                        size = 36.dp,
                        touchTargetSize = 44.dp,
                        iconSize = 18.dp
                    )
                }
            }
        }
    }

    // 4. Floating Bottom Liquid Glass Control Dock
    AnimatedVisibility(
        visible = !isScreenLocked && (showControls || isScrubbing),
        enter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = 440f)) { it / 2 } + fadeIn(tween(180)),
        exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(140)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = if (isLandscape) 10.dp else 20.dp)
    ) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            tintColor = GlassFillHud,
            highlightIntensity = 1.15f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val sliderDuration = durationMs.coerceAtLeast(1L).toFloat()
                val shownPosMs = if (isScrubbing) scrubTargetMs else currentPosMs
                val sliderPosition = shownPosMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat()
                val bufferedFraction = (bufferedPosMs.toFloat() / sliderDuration).coerceIn(0f, 1f)
                val thumbScale by animateFloatAsState(
                    targetValue = if (isScrubbing) 1.08f else 0.78f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
                    label = "scrubber_thumb_scale"
                )
                val visualTrackHeight by animateDpAsState(
                    targetValue = if (isScrubbing) 7.dp else 5.dp,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
                    label = "scrubber_track_h"
                )

                // Dedicated tabular timestamp row cleanly aligned with dock controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = BtFolderProcessor.formatTimeMs(shownPosMs),
                        color = if (isScrubbing) IceCyan else TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    val remainingMs = (durationMs - shownPosMs).coerceAtLeast(0L)
                    Text(
                        text = "${BtFolderProcessor.formatTimeMs(durationMs)}  (-${BtFolderProcessor.formatTimeMs(remainingMs)})",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                // Generous 38dp touch height for effortless thumb scrubbing
                Slider(
                    value = sliderPosition,
                    valueRange = 0f..sliderDuration,
                    onValueChange = { newValue -> onScrubChange(newValue.toLong()) },
                    onValueChangeFinished = onScrubFinished,
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = thumbScale
                                    scaleY = thumbScale
                                }
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(
                                    width = 2.dp,
                                    color = SkyAccent.copy(alpha = 0.90f),
                                    shape = CircleShape
                                )
                        )
                    },
                    track = { sliderState ->
                        val activeFraction = ((sliderState.value - sliderState.valueRange.start) /
                            (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(1f))
                            .coerceIn(0f, 1f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                        ) {
                            val trackH = visualTrackHeight.toPx()
                            val cy = size.height / 2f
                            val top = cy - trackH / 2f
                            val radius = CornerRadius(trackH / 2f, trackH / 2f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.16f),
                                topLeft = Offset(0f, top),
                                size = Size(size.width, trackH),
                                cornerRadius = radius
                            )
                            if (bufferedFraction > activeFraction) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.28f),
                                    topLeft = Offset(0f, top),
                                    size = Size(size.width * bufferedFraction, trackH),
                                    cornerRadius = radius
                                )
                            }
                            if (activeFraction > 0.002f) {
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(listOf(SkyAccent, IceCyan)),
                                    topLeft = Offset(0f, top),
                                    size = Size((size.width * activeFraction).coerceAtLeast(trackH), trackH),
                                    cornerRadius = radius
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .testTag("player_seekbar")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LiquidGlassIconButton(
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                            onClick = onTogglePlayPause,
                            active = isPlaying,
                            size = 44.dp,
                            touchTargetSize = 46.dp,
                            iconSize = 24.dp,
                            modifier = Modifier.testTag("btn_play_pause")
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Default.Replay10,
                            contentDescription = "快退10秒",
                            onClick = { onSeekByMs(-10_000L) },
                            size = 38.dp,
                            touchTargetSize = 44.dp,
                            iconSize = 19.dp
                        )
                        LiquidGlassIconButton(
                            icon = Icons.Default.Forward10,
                            contentDescription = "快进10秒",
                            onClick = { onSeekByMs(10_000L) },
                            size = 38.dp,
                            touchTargetSize = 44.dp,
                            iconSize = 19.dp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassPill(
                            label = "${playbackSpeed}x",
                            selected = playbackSpeed != 1.0f,
                            minHeight = 36.dp,
                            onClick = onOpenSpeedMenu,
                            modifier = Modifier.testTag("btn_speed_selector")
                        )
                        LiquidGlassPill(
                            label = activeStreamLabel,
                            selected = true,
                            accentColor = if (isOriginalStream) VipAmber else SkyAccent,
                            minHeight = 36.dp,
                            onClick = onOpenQualityMenu,
                            modifier = Modifier.testTag("btn_quality_selector")
                        )
                    }
                }
            }
        }
    }

    // 5. Centered Liquid Glass Speed, Long-Press Boost & Gesture Guide Modal
    AnimatedVisibility(
        visible = showSpeedMenu,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.66f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissSpeedMenu
                ),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .animateEnterExit(
                        enter = scaleIn(LiquidMotion.ShellSpring, initialScale = 0.92f) + fadeIn(tween(140)),
                        exit = scaleOut(tween(110), targetScale = 0.95f) + fadeOut(tween(110))
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("speed_picker_overlay")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .width(if (isLandscape) 356.dp else 316.dp)
                        .heightIn(max = (maxHeight - 8.dp).coerceAtLeast(220.dp)),
                    shape = RoundedCornerShape(26.dp),
                    tintColor = Color(0xEE0D1728),
                    highlightIntensity = 1.15f
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "播放倍速",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            LiquidGlassIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = "关闭倍速面板",
                                onClick = onDismissSpeedMenu,
                                size = 32.dp,
                                touchTargetSize = 44.dp,
                                iconSize = 16.dp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).chunked(3).forEach { rowSpeeds ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowSpeeds.forEach { spd ->
                                        LiquidGlassPill(
                                            label = "${spd}x",
                                            selected = spd == playbackSpeed,
                                            minHeight = 36.dp,
                                            onClick = { onSelectPlaybackSpeed(spd) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "长按画面加速默认倍速",
                            style = MaterialTheme.typography.titleSmall,
                            color = VipAmber,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(2.0f, 3.0f, 4.0f).forEach { spd ->
                                LiquidGlassPill(
                                    label = BoostSpeedHelper.formatSpeed(spd),
                                    selected = spd == longPressBoostSpeed,
                                    accentColor = VipAmber,
                                    minHeight = 36.dp,
                                    onClick = { onSelectLongPressBoostSpeed(spd) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Structured 2x2 Gesture Cheat Sheet (zero orphan characters or awkward line breaks)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassFillDark)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TouchApp,
                                    contentDescription = null,
                                    tint = IceCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "快捷手势速查",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IceCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GestureHintItem("双击左右", "快退 / 快进 10s", Modifier.weight(1f))
                                GestureHintItem("横滑画面", "实时帧预览跳转", Modifier.weight(1f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GestureHintItem("左右上下", "调节亮度 / 音量", Modifier.weight(1f))
                                GestureHintItem("长按+横滑", "无级调倍速", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    // 6. Centered Liquid Glass Quality Picker Overlay
    AnimatedVisibility(
        visible = showQualityMenu,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.66f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissQualityMenu
                ),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .animateEnterExit(
                        enter = scaleIn(LiquidMotion.ShellSpring, initialScale = 0.92f) + fadeIn(tween(140)),
                        exit = scaleOut(tween(110), targetScale = 0.95f) + fadeOut(tween(110))
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("quality_picker_overlay")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .width(304.dp)
                        .heightIn(max = (maxHeight - 8.dp).coerceAtLeast(200.dp)),
                    shape = RoundedCornerShape(26.dp),
                    tintColor = Color(0xEE0D1728),
                    highlightIntensity = 1.15f
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "切换画质",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            LiquidGlassIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = "关闭画质面板",
                                onClick = onDismissQualityMenu,
                                size = 32.dp,
                                touchTargetSize = 44.dp,
                                iconSize = 16.dp
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            streams.forEach { stream ->
                                val selected = stream.id == activeStreamId
                                val accent = if (stream.isOriginal) VipAmber else SkyAccent
                                LiquidGlassSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    tintColor = if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                                    accentTint = accent,
                                    highlightIntensity = if (selected) 1.15f else 0.55f,
                                    onClick = { onSelectStream(stream) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = stream.label,
                                                color = if (selected) TextPrimary else TextPrimary.copy(alpha = 0.88f),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = if (stream.isOriginal) "115 原画直链 · 保留原音轨" else "云端转码流 · 低流量秒开",
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (selected) {
                                            Text(
                                                text = "当前",
                                                color = if (stream.isOriginal) VipAmber else IceCyan,
                                                style = MicroBadgeTextStyle,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(accent.copy(alpha = 0.2f))
                                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureMeterCapsule(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val pct = (clamped * 100).toInt()
    LiquidGlassSurface(
        modifier = modifier.width(214.dp),
        shape = RoundedCornerShape(22.dp),
        tintColor = GlassFillHud,
        accentTint = accentColor,
        highlightIntensity = 1.3f
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = label,
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Text(
                    text = "$pct%",
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum"))
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            ) {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    size = size,
                    cornerRadius = r
                )
                if (clamped > 0.01f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.85f), accentColor)),
                        size = Size((size.width * clamped).coerceAtLeast(size.height), size.height),
                        cornerRadius = r
                    )
                }
            }
        }
    }
}

@Composable
private fun LongPressBoostCapsule(
    activeBoostSpeed: Float,
    normalSpeed: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "boost_wave")
    val wave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "boost_wave_step"
    )

    LiquidGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        tintColor = Color(0xD93B2500),
        accentTint = VipAmber,
        highlightIntensity = 1.45f
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 3) {
                    val dist = abs(wave - i).coerceAtMost(1.5f)
                    val alpha = (1f - dist * 0.55f).coerceIn(0.3f, 1f)
                    Text(
                        text = "▶",
                        color = VipAmber.copy(alpha = alpha),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${BoostSpeedHelper.formatSpeed(activeBoostSpeed)} 倍速播放中",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge.merge(TextStyle(fontFeatureSettings = "tnum"))
                )
            }
            Text(
                text = "左右滑调速 · 松手恢复 ${BoostSpeedHelper.formatSpeed(normalSpeed)}",
                color = VipAmber.copy(alpha = 0.88f),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun GestureHintItem(
    gesture: String,
    action: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = gesture,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = action,
            style = MicroBadgeTextStyle,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun RealTimeFramePreviewPopup(
    targetMs: Long,
    originMs: Long,
    durationMs: Long,
    previewMode: PreviewMode,
    isFrameReady: Boolean,
    fallbackBitmap: Bitmap?,
    compactLandscape: Boolean = false,
    onAttachTextureView: (TextureView) -> Unit,
    onDetachTextureView: () -> Unit,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        onDispose { onDetachTextureView() }
    }
    val deltaSec = (targetMs - originMs) / 1000L
    val deltaText = when {
        deltaSec > 0 -> "+${BtFolderProcessor.formatDurationSeconds(deltaSec)}"
        deltaSec < 0 -> "-${BtFolderProcessor.formatDurationSeconds(-deltaSec)}"
        else -> "00:00"
    }

    LiquidGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        tintColor = GlassFillHud,
        accentTint = IceCyan,
        highlightIntensity = 1.35f
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(if (compactLandscape) 196.dp else 232.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (previewMode) {
                    PreviewMode.HLS_SIDECAR -> {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                TextureView(ctx).also { tv -> onAttachTextureView(tv) }
                            },
                            update = { tv -> onAttachTextureView(tv) }
                        )
                        if (!isFrameReady) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = SkyAccent,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                    PreviewMode.KEYFRAME_RANGE -> {
                        if (fallbackBitmap != null) {
                            Image(
                                bitmap = fallbackBitmap.asImageBitmap(),
                                contentDescription = "实时预览帧",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = SkyAccent,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                    PreviewMode.NONE -> {
                        Text("跳转预览", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                }

                if (previewMode != PreviewMode.NONE) {
                    Text(
                        text = previewMode.badge,
                        color = IceCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(GlassFillHud)
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${BtFolderProcessor.formatTimeMs(targetMs)} / ${BtFolderProcessor.formatTimeMs(durationMs)}",
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = deltaText,
                    color = if (deltaSec >= 0) IceCyan else EmeraldOk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

private fun isMostlyBlackBitmap(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8) return true
    var brightSamples = 0
    val steps = 6
    for (xi in 1..steps) {
        for (yi in 1..steps) {
            val px = bitmap.getPixel((w * xi) / (steps + 1), (h * yi) / (steps + 1))
            val r = (px shr 16) and 0xff
            val g = (px shr 8) and 0xff
            val b = px and 0xff
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            if (luma > 24) brightSamples++
        }
    }
    return brightSamples < 4
}
