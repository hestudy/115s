package com.pan115.player.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pan115.player.BuildConfig
import com.pan115.player.data.update.AppReleaseInfo
import com.pan115.player.data.update.AppUpdateService
import com.pan115.player.data.update.DownloadProgress
import com.pan115.player.data.update.UpdateCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateDialogState {
    data object Hidden : UpdateDialogState
    data class Available(val release: AppReleaseInfo) : UpdateDialogState
    data class Downloading(
        val release: AppReleaseInfo,
        val progress: DownloadProgress
    ) : UpdateDialogState
    data class Verifying(val release: AppReleaseInfo) : UpdateDialogState
    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File,
        val needsPermissionPrompt: Boolean = false
    ) : UpdateDialogState
    data class Error(
        val message: String,
        val release: AppReleaseInfo? = null
    ) : UpdateDialogState
}

data class UpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val isChecking: Boolean = false,
    val statusSummary: String? = null,
    val latestRelease: AppReleaseInfo? = null,
    val dialogState: UpdateDialogState = UpdateDialogState.Hidden
)

class UpdateViewModel(
    private val updateService: AppUpdateService,
    private val updatesDirProvider: () -> File,
    private val currentVersion: String = BuildConfig.VERSION_NAME
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState(currentVersion = currentVersion))
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var hasAutoChecked = false
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun autoCheckOnce() {
        if (hasAutoChecked) return
        hasAutoChecked = true
        checkForUpdate(silent = true)
    }

    fun checkForUpdate(silent: Boolean = false) {
        if (_uiState.value.isChecking) return
        if (_uiState.value.dialogState is UpdateDialogState.Downloading) return

        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isChecking = true,
                    statusSummary = if (silent) it.statusSummary else "正在检查 GitHub 最新版本..."
                )
            }
            try {
                when (val result = updateService.checkForUpdate(currentVersion)) {
                    is UpdateCheckResult.UpToDate -> {
                        _uiState.update {
                            it.copy(
                                isChecking = false,
                                statusSummary = if (silent) null else "已是最新版本 (v${result.currentVersion})"
                            )
                        }
                    }
                    is UpdateCheckResult.UpdateAvailable -> {
                        _uiState.update {
                            it.copy(
                                isChecking = false,
                                latestRelease = result.release,
                                statusSummary = "发现新版本 ${result.release.tagName}",
                                dialogState = UpdateDialogState.Available(result.release)
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isChecking = false,
                        statusSummary = if (silent) null else (e.message ?: "检查更新失败")
                    )
                }
            }
        }
    }

    fun startDownload(release: AppReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    dialogState = UpdateDialogState.Downloading(
                        release = release,
                        progress = DownloadProgress(0L, release.apkSizeBytes)
                    )
                )
            }
            try {
                val apkFile = updateService.downloadApk(
                    release = release,
                    targetDir = updatesDirProvider(),
                    onProgress = { progress ->
                        _uiState.update { state ->
                            if (state.dialogState is UpdateDialogState.Downloading) {
                                state.copy(dialogState = UpdateDialogState.Downloading(release, progress))
                            } else {
                                state
                            }
                        }
                    },
                    onVerifying = {
                        _uiState.update {
                            it.copy(dialogState = UpdateDialogState.Verifying(release))
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        dialogState = UpdateDialogState.ReadyToInstall(
                            release = release,
                            apkFile = apkFile,
                            needsPermissionPrompt = false
                        )
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(dialogState = UpdateDialogState.Available(release)) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        dialogState = UpdateDialogState.Error(
                            message = e.message ?: "下载安装包失败",
                            release = release
                        )
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = when (val d = _uiState.value.dialogState) {
            is UpdateDialogState.Downloading -> d.release
            is UpdateDialogState.Verifying -> d.release
            else -> _uiState.value.latestRelease
        }
        _uiState.update {
            it.copy(
                dialogState = if (release != null) UpdateDialogState.Available(release) else UpdateDialogState.Hidden
            )
        }
    }

    fun markInstallPermissionRequired() {
        _uiState.update { state ->
            val current = state.dialogState as? UpdateDialogState.ReadyToInstall ?: return@update state
            state.copy(dialogState = current.copy(needsPermissionPrompt = true))
        }
    }

    fun reportInstallError(message: String) {
        val release = when (val d = _uiState.value.dialogState) {
            is UpdateDialogState.ReadyToInstall -> d.release
            else -> _uiState.value.latestRelease
        }
        _uiState.update {
            it.copy(dialogState = UpdateDialogState.Error(message = message, release = release))
        }
    }

    fun openAvailableDialogIfPresent() {
        val release = _uiState.value.latestRelease ?: return
        _uiState.update { it.copy(dialogState = UpdateDialogState.Available(release)) }
    }

    fun dismissDialog() {
        if (_uiState.value.dialogState is UpdateDialogState.Downloading) {
            cancelDownload()
        }
        _uiState.update { it.copy(dialogState = UpdateDialogState.Hidden) }
    }

    override fun onCleared() {
        checkJob?.cancel()
        downloadJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val updateService: AppUpdateService,
        private val updatesDirProvider: () -> File,
        private val currentVersion: String = BuildConfig.VERSION_NAME
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            UpdateViewModel(updateService, updatesDirProvider, currentVersion) as T
    }
}
