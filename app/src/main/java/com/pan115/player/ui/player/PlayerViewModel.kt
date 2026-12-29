package com.pan115.player.ui.player

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.VideoPlayInfo
import com.pan115.player.data.model.VideoStreamSource
import com.pan115.player.data.remote.M3u8Parser
import com.pan115.player.data.repository.Pan115Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerLaunchRequest(
    val pickCode: String,
    val fileId: String = "",
    val parentId: String = "",
    val title: String = "",
    val sizeBytes: Long = 0L,
    val sha1: String = "",
    val thumbUrl: String = "",
    val durationSeconds: Long = 0L
) {
    val coverCacheKey: String
        get() = sha1.ifBlank { pickCode.ifBlank { fileId } }
}

data class PlayerUiState(
    val request: PlayerLaunchRequest,
    val isLoading: Boolean = true,
    val playInfo: VideoPlayInfo? = null,
    val activeStream: VideoStreamSource? = null,
    val seekTargetOnLoadMs: Long = 0L,
    val streamVersion: Int = 0,
    val longPressBoostSpeed: Float = 2.0f,
    val hasLocalCover: Boolean = false,
    val coverToastMessage: String? = null,
    val errorMessage: String? = null,
    val riskControlUrl: String? = null,
    val authExpired: Boolean = false
)

class PlayerViewModel(
    private val request: PlayerLaunchRequest,
    private val repository: Pan115Repository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            request = request,
            hasLocalCover = repository.getLocalCoverPath(request.coverCacheKey) != null
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val credential: StateFlow<Pan115Credential> = repository.cachedCredential

    private var expiredRefreshAttempts = 0

    init {
        loadVideo()
    }

    fun loadVideo() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, riskControlUrl = null) }
            try {
                val settings = repository.settingsFlow.first()
                _uiState.update { it.copy(longPressBoostSpeed = settings.longPressBoostSpeed) }
                val history = repository.getPlaybackHistory(request.pickCode)
                val info = repository.getVideoPlayInfo(
                    pickCode = request.pickCode,
                    fallbackTitle = request.title,
                    fallbackThumb = request.thumbUrl,
                    fallbackDurationSec = request.durationSeconds
                )

                val preferred = history?.preferredQualityId?.takeIf { it.isNotBlank() }?.let { savedId ->
                    info.streams.firstOrNull { it.id == savedId }
                } ?: info.bestDefaultStream(settings.preferOriginalQuality)

                // Resume from saved position if not already at the very end (>96%)
                val resumeMs = if (history != null && history.positionMs > 3_000L) {
                    val dur = history.durationMs
                    if (dur > 0L && history.positionMs > (dur * 0.96).toLong()) 0L else history.positionMs
                } else {
                    0L
                }

                expiredRefreshAttempts = 0
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        playInfo = info,
                        activeStream = preferred,
                        seekTargetOnLoadMs = resumeMs,
                        streamVersion = it.streamVersion + 1,
                        errorMessage = null
                    )
                }
            } catch (e: Pan115Exception.RiskControlRequired) {
                _uiState.update {
                    it.copy(isLoading = false, riskControlUrl = e.verifyUrl, errorMessage = e.message)
                }
            } catch (e: Pan115Exception.AuthExpired) {
                _uiState.update {
                    it.copy(isLoading = false, authExpired = true, errorMessage = e.message)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "视频加载失败")
                }
            }
        }
    }

    fun switchStream(stream: VideoStreamSource, currentPositionMs: Long) {
        _uiState.update {
            it.copy(
                activeStream = stream,
                seekTargetOnLoadMs = currentPositionMs.coerceAtLeast(0L),
                streamVersion = it.streamVersion + 1,
                errorMessage = null
            )
        }
    }

    /**
     * Automatically refreshes 115's expiring original download URL on HTTP 403/410
     * and resumes playback seamlessly from the exact current position.
     */
    fun handleHttpPlaybackError(httpCode: Int, currentPositionMs: Long): Boolean {
        val active = _uiState.value.activeStream ?: return false
        if ((httpCode == 403 || httpCode == 410) && active.isOriginal && expiredRefreshAttempts < 2) {
            expiredRefreshAttempts++
            viewModelScope.launch {
                try {
                    val fresh = repository.refreshOriginalStream(request.pickCode)
                    val updatedStreams = _uiState.value.playInfo?.streams?.map {
                        if (it.isOriginal) fresh else it
                    }.orEmpty()
                    val updatedPreview = M3u8Parser.selectPreviewStream(updatedStreams)
                    _uiState.update { state ->
                        state.copy(
                            playInfo = state.playInfo?.copy(
                                streams = updatedStreams,
                                previewStream = updatedPreview
                            ),
                            activeStream = fresh,
                            seekTargetOnLoadMs = currentPositionMs.coerceAtLeast(0L),
                            streamVersion = state.streamVersion + 1,
                            errorMessage = null
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Pan115Exception.AuthExpired) {
                    _uiState.update { it.copy(authExpired = true, errorMessage = e.message) }
                } catch (e: Pan115Exception.RiskControlRequired) {
                    _uiState.update { it.copy(riskControlUrl = e.verifyUrl, errorMessage = e.message) }
                } catch (e: Exception) {
                    // Fallback to best HLS stream if original refresh fails
                    val hlsFallback = _uiState.value.playInfo?.streams?.firstOrNull { it.isHls }
                    if (hlsFallback != null) {
                        switchStream(hlsFallback, currentPositionMs)
                    } else {
                        _uiState.update { it.copy(errorMessage = "直链续签失败：${e.message}") }
                    }
                }
            }
            return true
        }
        return false
    }

    fun saveProgress(positionMs: Long, durationMs: Long) {
        val state = _uiState.value
        val coverPath = repository.getLocalCoverPath(request.coverCacheKey).orEmpty()
        // Use an independent persistence scope so disposing/clearing PlayerViewModel on exit
        // never cancels the final Room playback progress write.
        persistenceScope.launch {
            withContext(NonCancellable) {
                runCatching {
                    repository.savePlaybackProgress(
                        pickCode = request.pickCode,
                        fileId = request.fileId,
                        parentId = request.parentId,
                        title = state.playInfo?.title ?: request.title,
                        sizeBytes = request.sizeBytes,
                        sha1 = request.sha1,
                        positionMs = positionMs.coerceAtLeast(0L),
                        durationMs = durationMs.coerceAtLeast(0L),
                        preferredQualityId = state.activeStream?.id.orEmpty(),
                        localCoverPath = coverPath
                    )
                }
            }
        }
    }

    fun saveFrameAsCover(bitmap: Bitmap, isAutoCapture: Boolean) {
        persistenceScope.launch {
            withContext(NonCancellable) {
                var scaled: Bitmap? = null
                try {
                    scaled = scaleDown(bitmap, 480)
                    val path = runCatching {
                        repository.saveCapturedCover(request.coverCacheKey, scaled)
                    }.getOrNull()
                    if (path != null) {
                        _uiState.update {
                            it.copy(
                                hasLocalCover = true,
                                coverToastMessage = if (isAutoCapture) null else "已将当前帧保存为视频封面"
                            )
                        }
                    }
                } finally {
                    if (scaled != null && scaled !== bitmap && !scaled.isRecycled) {
                        scaled.recycle()
                    }
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    fun consumeCoverToast() {
        _uiState.update { it.copy(coverToastMessage = null) }
    }

    fun updateLongPressBoostSpeed(speed: Float) {
        _uiState.update { it.copy(longPressBoostSpeed = speed) }
        viewModelScope.launch {
            repository.updateSettings { it.copy(longPressBoostSpeed = speed) }
        }
    }

    fun dismissRiskControl() {
        _uiState.update { it.copy(riskControlUrl = null) }
    }

    private fun scaleDown(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val height = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, height, true)
    }

    class Factory(
        private val request: PlayerLaunchRequest,
        private val repository: Pan115Repository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PlayerViewModel(request, repository) as T
    }

    companion object {
        private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
