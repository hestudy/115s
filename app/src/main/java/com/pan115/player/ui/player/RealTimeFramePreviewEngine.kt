package com.pan115.player.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.pan115.player.data.model.VideoStreamSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

enum class PreviewMode(val badge: String) {
    NONE(""),
    HLS_SIDECAR("实时帧 · m3u8"),
    KEYFRAME_RANGE("实时帧 · 关键帧")
}

/**
 * Dual-mode real-time frame scrubbing preview engine:
 * - Mode A (HLS_SIDECAR): Dedicated muted ExoPlayer pointed at 115's lowest-bitrate m3u8 stream
 *   with SeekParameters.CLOSEST_SYNC, rendering directly to a preview TextureView.
 * - Mode B (KEYFRAME_RANGE): Fallback MediaMetadataRetriever over HTTP Range with 2s LRU bitmap cache
 *   when a cold BT video has not been transcoded into m3u8 yet.
 */
@OptIn(UnstableApi::class)
class RealTimeFramePreviewEngine(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val scope: CoroutineScope
) {
    private var sidecarPlayer: ExoPlayer? = null
    private var currentTextureView: TextureView? = null
    private var fallbackSource: VideoStreamSource? = null
    private var retriever: MediaMetadataRetriever? = null
    private var lastSeekDispatchMs: Long = 0L
    private var lastRequestedPosMs: Long = -1L
    private var pendingSeekJob: Job? = null

    private val frameCache = object : LruCache<Long, Bitmap>(24) {}

    private val _mode = MutableStateFlow(PreviewMode.NONE)
    val mode: StateFlow<PreviewMode> = _mode.asStateFlow()

    private val _fallbackBitmap = MutableStateFlow<Bitmap?>(null)
    val fallbackBitmap: StateFlow<Bitmap?> = _fallbackBitmap.asStateFlow()

    private val _isFrameReady = MutableStateFlow(false)
    val isFrameReady: StateFlow<Boolean> = _isFrameReady.asStateFlow()

    fun prepare(previewSource: VideoStreamSource?) {
        releaseInternal()
        if (previewSource == null) {
            _mode.value = PreviewMode.NONE
            return
        }

        if (previewSource.isHls) {
            setupHlsSidecar(previewSource)
        } else {
            setupRangeFallback(previewSource)
        }
    }

    private fun setupHlsSidecar(source: VideoStreamSource) {
        _mode.value = PreviewMode.HLS_SIDECAR
        _isFrameReady.value = false

        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setDefaultRequestProperties(source.headers)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 1_500,
                /* maxBufferMs = */ 6_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 500
            )
            .build()

        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                playWhenReady = false
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        _isFrameReady.value = true
                    }
                })
                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.parse(source.url))
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()
                setMediaItem(mediaItem)
                prepare()
            }

        sidecarPlayer = player
        currentTextureView?.let { player.setVideoTextureView(it) }
    }

    private fun setupRangeFallback(source: VideoStreamSource) {
        _mode.value = PreviewMode.KEYFRAME_RANGE
        _isFrameReady.value = false
        fallbackSource = source
    }

    fun attachTextureView(textureView: TextureView?) {
        currentTextureView = textureView
        sidecarPlayer?.setVideoTextureView(textureView)
        if (textureView != null && lastRequestedPosMs >= 0L && _mode.value == PreviewMode.HLS_SIDECAR) {
            sidecarPlayer?.seekTo(lastRequestedPosMs)
        }
    }

    fun requestPreviewFrame(targetPositionMs: Long) {
        val safePos = targetPositionMs.coerceAtLeast(0L)
        lastRequestedPosMs = safePos
        when (_mode.value) {
            PreviewMode.HLS_SIDECAR -> seekSidecarThrottled(safePos)
            PreviewMode.KEYFRAME_RANGE -> extractRangeFrameDebounced(safePos)
            PreviewMode.NONE -> Unit
        }
    }

    private fun seekSidecarThrottled(targetPositionMs: Long) {
        val player = sidecarPlayer ?: return
        val now = System.currentTimeMillis()
        val elapsed = now - lastSeekDispatchMs
        if (elapsed >= 90L) {
            lastSeekDispatchMs = now
            pendingSeekJob?.cancel()
            player.seekTo(targetPositionMs)
        } else {
            pendingSeekJob?.cancel()
            pendingSeekJob = scope.launch {
                delay(90L - elapsed)
                lastSeekDispatchMs = System.currentTimeMillis()
                sidecarPlayer?.seekTo(targetPositionMs)
            }
        }
    }

    private fun extractRangeFrameDebounced(targetPositionMs: Long) {
        val bucketKey = targetPositionMs / 2000L
        frameCache.get(bucketKey)?.let { cached ->
            _fallbackBitmap.value = cached
            _isFrameReady.value = true
            return
        }

        pendingSeekJob?.cancel()
        pendingSeekJob = scope.launch {
            delay(180L)
            val source = fallbackSource ?: return@launch
            val bmp = withContext(Dispatchers.IO) {
                try {
                    val mmr = retriever ?: MediaMetadataRetriever().also {
                        it.setDataSource(source.url, source.headers)
                        retriever = it
                    }
                    val raw = mmr.getFrameAtTime(
                        targetPositionMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                    raw?.let { scalePreviewBitmap(it, 360) }
                } catch (_: Exception) {
                    null
                }
            }
            if (bmp != null) {
                frameCache.put(bucketKey, bmp)
                _fallbackBitmap.value = bmp
                _isFrameReady.value = true
            }
        }
    }

    private fun scalePreviewBitmap(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, maxWidth, h, true)
        if (scaled != src) src.recycle()
        return scaled
    }

    private fun releaseInternal() {
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        sidecarPlayer?.release()
        sidecarPlayer = null
        fallbackSource = null
        try {
            retriever?.release()
        } catch (_: Exception) {
        }
        retriever = null
        frameCache.evictAll()
        _fallbackBitmap.value = null
        _isFrameReady.value = false
    }

    fun release() {
        currentTextureView = null
        releaseInternal()
        _mode.value = PreviewMode.NONE
    }
}
