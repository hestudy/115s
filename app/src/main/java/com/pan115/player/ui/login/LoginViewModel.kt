package com.pan115.player.ui.login

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pan115.player.core.util.QrCodeGenerator
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.repository.Pan115Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class QrUiPhase {
    LOADING,
    WAITING_SCAN,
    SCANNED_CONFIRM,
    LOGGING_IN,
    EXPIRED,
    ERROR
}

data class LoginUiState(
    val selectedApp: LoginApp = LoginApp.ALIPAY_MINI,
    val qrPhase: QrUiPhase = QrUiPhase.LOADING,
    val qrBitmap: Bitmap? = null,
    val qrContent: String = "",
    val statusMessage: String = "正在获取 115 登录二维码...",
    val errorMessage: String? = null,
    val isLoggedIn: Boolean = false
)

class LoginViewModel(
    private val repository: Pan115Repository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private var qrPollingJob: Job? = null

    init {
        startNewQrSession()
    }

    fun selectLoginApp(app: LoginApp) {
        _uiState.update { it.copy(selectedApp = app) }
    }

    fun startNewQrSession() {
        qrPollingJob?.cancel()
        qrPollingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    qrPhase = QrUiPhase.LOADING,
                    qrBitmap = null,
                    statusMessage = "正在生成 115 扫码登录二维码...",
                    errorMessage = null
                )
            }
            val session = try {
                repository.startQrLogin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        qrPhase = QrUiPhase.ERROR,
                        statusMessage = "二维码获取失败",
                        errorMessage = e.message ?: "请检查网络连接"
                    )
                }
                return@launch
            }

            val bitmap = withContext(Dispatchers.Default) {
                QrCodeGenerator.generate(session.qrcodeContent, sizePx = 720)
            }
            _uiState.update {
                it.copy(
                    qrPhase = QrUiPhase.WAITING_SCAN,
                    qrBitmap = bitmap,
                    qrContent = session.qrcodeContent,
                    statusMessage = "请打开手机 115 App 扫一扫",
                    errorMessage = null
                )
            }

            pollUntilDone(session)
        }
    }

    private suspend fun pollUntilDone(session: QrCodeSession) {
        while (viewModelScope.coroutineContext.isActive) {
            val status = try {
                repository.pollQrStatus(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                delay(1500L)
                continue
            }

            when {
                status.isWaiting -> {
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.WAITING_SCAN,
                            statusMessage = "请打开手机 115 App 扫一扫"
                        )
                    }
                    delay(800L)
                }
                status.isScanned -> {
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.SCANNED_CONFIRM,
                            statusMessage = "已扫码！请在手机 115 App 上点击确认登录"
                        )
                    }
                    delay(700L)
                }
                status.isAllowed -> {
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.LOGGING_IN,
                            statusMessage = "确认成功，正在同步 115 会话..."
                        )
                    }
                    try {
                        repository.completeQrLogin(session, _uiState.value.selectedApp)
                        _uiState.update {
                            it.copy(
                                isLoggedIn = true,
                                statusMessage = "登录成功！"
                            )
                        }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                qrPhase = QrUiPhase.ERROR,
                                statusMessage = "登录凭证换取失败",
                                errorMessage = e.message ?: "请点击刷新二维码重试"
                            )
                        }
                    }
                    return
                }
                status.isExpired -> {
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.EXPIRED,
                            statusMessage = "二维码已过期，请点击刷新"
                        )
                    }
                    return
                }
                status.isCanceled -> {
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.EXPIRED,
                            statusMessage = "已取消登录，请点击刷新二维码"
                        )
                    }
                    return
                }
                else -> delay(1000L)
            }
        }
    }

    fun importWebViewCookies(rawCookies: String, userAgent: String) {
        val cookieMap = rawCookies.split(";")
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
            }
            .toMap()

        val uid = cookieMap["UID"].orEmpty()
        val cid = cookieMap["CID"].orEmpty()
        val seid = cookieMap["SEID"].orEmpty()
        val kid = cookieMap["KID"].orEmpty()

        if (uid.isBlank() || cid.isBlank() || seid.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "尚未检测到完整的 115 登录 Cookie，请先在网页中完成登录")
            }
            return
        }

        qrPollingJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(qrPhase = QrUiPhase.LOGGING_IN, errorMessage = null) }
            try {
                repository.saveWebViewCredential(
                    uid = uid,
                    cid = cid,
                    seid = seid,
                    kid = kid,
                    userAgent = userAgent
                )
                _uiState.update { it.copy(isLoggedIn = true, statusMessage = "网页登录成功！") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        qrPhase = QrUiPhase.ERROR,
                        errorMessage = e.message ?: "保存登录状态失败"
                    )
                }
            }
        }
    }

    fun stopPolling() {
        qrPollingJob?.cancel()
    }

    override fun onCleared() {
        qrPollingJob?.cancel()
        super.onCleared()
    }

    class Factory(private val repository: Pan115Repository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LoginViewModel(repository) as T
    }
}
