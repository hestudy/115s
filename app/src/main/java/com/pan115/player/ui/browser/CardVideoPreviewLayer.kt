package com.pan115.player.ui.browser

import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.compose.AsyncImage
import com.pan115.player.domain.BtFolderProcessor
import com.pan115.player.ui.theme.GlassFillHud
import com.pan115.player.ui.theme.IceCyan
import com.pan115.player.ui.theme.MicroBadgeTextStyle
import com.pan115.player.ui.theme.SkyAccent
import com.pan115.player.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.io.File

private val HIGHLIGHT_FRACTIONS = listOf(0.12, 0.29, 0.47, 0.65, 0.82)

/**
 * Inline 16:9 card preview overlay activated by long-pressing a video card in the browser grid/list.
 * Supports two seamless channels:
 * 1. Muted low-bitrate HLS highlight reel (hops across 5 segments, playing ~2.2s of real motion each)
 * 2. Multi-frame HTTP Range / disk-cached keyframe storyboard (smooth crossfade slideshow)
 */
@OptIn(UnstableApi::class)
@Composable
fun CardVideoPreviewLayer(
    preview: CardPreviewState,
    mediaOkHttpClient: OkHttpClient?,
    compact: Boolean,
    onStop: () -> Unit,
    onHlsFallbackRequested: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestOnStop by rememberUpdatedState(onStop)
    val latestOnHlsFallback by rememberUpdatedState(onHlsFallbackRequested)

    var activeSegment by remember(preview.itemId) { mutableIntStateOf(0) }
    var totalSegments by remember(preview.itemId) { mutableIntStateOf(HIGHLIGHT_FRACTIONS.size) }
    var hlsFirstFrameRendered by remember(preview.itemId, preview.hlsStream?.url) { mutableStateOf(false) }
    var currentTimestampMs by remember(preview.itemId) { mutableLongStateOf(0L) }

    val hlsStream = preview.hlsStream
    val hasFrames = preview.framePaths.isNotEmpty()
    val useHlsPlayer = hlsStream != null && mediaOkHttpClient != null && !hasFrames

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("card_video_preview_layer")
    ) {
        if (useHlsPlayer) {
            val context = LocalContext.current
            val textureViewRef = remember { mutableStateOf<TextureView?>(null) }
            val exoPlayer = remember(preview.itemId, hlsStream!!.url) {
                val dataSourceFactory = OkHttpDataSource.Factory(mediaOkHttpClient!!)
                    .setDefaultRequestProperties(hlsStream.headers)
                val loadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ 1_500,
                        /* maxBufferMs = */ 5_000,
                        /* bufferForPlaybackMs = */ 400,
                        /* bufferForPlaybackAfterRebufferMs = */ 500
                    )
                    .build()
                ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .setLoadControl(loadControl)
                    .build()
                    .apply {
                        volume = 0f
                        setSeekParameters(SeekParameters.CLOSEST_SYNC)
                        videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                        val mediaItem = MediaItem.Builder()
                            .setUri(Uri.parse(hlsStream.url))
                            .setMimeType(MimeTypes.APPLICATION_M3U8)
                            .build()
                        setMediaItem(mediaItem)
                        playWhenReady = true
                        prepare()
                    }
            }

            DisposableEffect(exoPlayer) {
                val listener = object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        hlsFirstFrameRendered = true
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        latestOnHlsFallback()
                    }
                }
                exoPlayer.addListener(listener)
                textureViewRef.value?.let { exoPlayer.setVideoTextureView(it) }
                onDispose {
                    exoPlayer.removeListener(listener)
                    exoPlayer.release()
                }
            }

            // Cycle through 5 evenly-spaced highlight segments (~2.2s smooth muted motion each, max 2 sweeps)
            LaunchedEffect(exoPlayer) {
                val fallbackDurMs = preview.video.durationSeconds * 1000L
                var resolvedDurMs = fallbackDurMs
                var waitTicks = 0
                while (resolvedDurMs <= 0L && waitTicks < 30) {
                    val d = exoPlayer.duration
                    if (d != C.TIME_UNSET && d > 0L) {
                        resolvedDurMs = d
                        break
                    }
                    delay(150L)
                    waitTicks++
                }
                val durMs = resolvedDurMs.takeIf { it > 0L } ?: 180_000L
                val targets = if (durMs < 20_000L) {
                    listOf(0L)
                } else {
                    HIGHLIGHT_FRACTIONS.map { f -> (durMs * f).toLong().coerceIn(2_000L, (durMs - 2_000L).coerceAtLeast(2_000L)) }
                }
                totalSegments = targets.size
                val maxSweeps = if (targets.size <= 1) 1 else 2
                for (sweep in 0 until maxSweeps) {
                    for ((idx, targetMs) in targets.withIndex()) {
                        activeSegment = idx
                        currentTimestampMs = targetMs
                        exoPlayer.seekTo(targetMs)
                        exoPlayer.playWhenReady = true
                        delay(if (targets.size == 1) 8_000L else 2_200L)
                    }
                }
                latestOnStop()
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        textureViewRef.value = this
                        exoPlayer.setVideoTextureView(this)
                    }
                },
                update = { tv ->
                    textureViewRef.value = tv
                    exoPlayer.setVideoTextureView(tv)
                }
            )
        } else if (hasFrames) {
            val frames = preview.framePaths
            totalSegments = frames.size.coerceAtLeast(1)

            LaunchedEffect(preview.itemId, frames.size) {
                if (frames.isEmpty()) return@LaunchedEffect
                var loops = 0
                var idx = activeSegment.coerceIn(0, frames.lastIndex)
                while (loops < 4) {
                    activeSegment = idx
                    delay(780L)
                    val next = idx + 1
                    if (next >= frames.size) {
                        idx = 0
                        loops++
                    } else {
                        idx = next
                    }
                }
                latestOnStop()
            }

            val safeIdx = activeSegment.coerceIn(0, frames.lastIndex)
            Crossfade(
                targetState = frames[safeIdx],
                animationSpec = tween(durationMillis = 240),
                label = "card_preview_frame_crossfade"
            ) { path ->
                AsyncImage(
                    model = File(path),
                    contentDescription = "视频预览帧",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Subtle bottom scrim so segment indicator stays legible on bright frames
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                )
        )

        // Loading pill while waiting for first frame (existing cover stays visible behind)
        val isWaitingFirstFrame = preview.isLoading && !hasFrames && !hlsFirstFrameRendered
        if (isWaitingFirstFrame) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(50))
                    .background(GlassFillHud)
                    .border(0.75.dp, IceCyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                CircularProgressIndicator(
                    color = IceCyan,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "预览中",
                    color = TextPrimary,
                    style = MicroBadgeTextStyle,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Top-left live preview badge
        val badgeText = when {
            useHlsPlayer && hlsFirstFrameRendered && currentTimestampMs > 0L ->
                "预览 ${BtFolderProcessor.formatTimeMs(currentTimestampMs)}"
            hasFrames ->
                "预览 ${(activeSegment.coerceIn(0, totalSegments - 1)) + 1}/$totalSegments"
            else -> "预览"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(GlassFillHud)
                .border(0.75.dp, IceCyan.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(IceCyan)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = badgeText,
                color = IceCyan,
                style = MicroBadgeTextStyle,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Top-right compact stop button
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(if (compact) 30.dp else 34.dp)
                .clickable(onClick = onStop)
                .testTag("btn_stop_card_preview"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(GlassFillHud)
                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "停止预览",
                    tint = TextPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        // Bottom segmented highlight progress indicator
        if (totalSegments > 1 && (hlsFirstFrameRendered || hasFrames)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val safeActive = activeSegment.coerceIn(0, totalSegments - 1)
                for (i in 0 until totalSegments) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when {
                                    i == safeActive -> IceCyan
                                    i < safeActive -> SkyAccent.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.25f)
                                }
                            )
                    )
                }
            }
        }
    }
}
