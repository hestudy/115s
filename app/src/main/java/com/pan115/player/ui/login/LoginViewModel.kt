package com.pan115.player.ui.login

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pan115.player.core.util.QrCodeGenerator
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.PendingQrSession
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.repository.LoginDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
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
    private val repository: LoginDataSource,
    private val nowProvider: () -> Long = System::currentTimeMillis,
    private val qrBitmapGenerator: (String, Int) -> Bitmap? = QrCodeGenerator::generate,
    private val bitmapDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val pollWaitingDelayMs: Long = 800L,
    private val pollScannedDelayMs: Long = 700L,
    private val pollErrorRetryDelayMs: Long = 1500L
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private var qrPollingJob: Job? = null
    private var webLoginJob: Job? = null
    private var activeSession: QrCodeSession? = null
    private var lastRejectedWebCookieSig: String? = null

    init {
        restoreOrStartQrSession()
    }

    fun selectLoginApp(app: LoginApp) {
        _uiState.update { it.copy(selectedApp = app) }
        viewModelScope.launch {
            runCatching { repository.updatePendingQrLoginApp(app) }
        }
    }

    /**
     * Restores a recent persisted QR session (e.g. after switching to the 115 App on the same phone
     * and Android killing/recreating our Activity) and immediately checks whether the user already
     * confirmed login, instead of silently generating a brand-new QR code.
     */
    fun restoreOrStartQrSession() {
        qrPollingJob?.cancel()
        qrPollingJob = viewModelScope.launch {
            val pending = runCatching { repository.loadPendingQrSession() }.getOrNull()
            if (pending != null && pending.isFresh(nowProvider())) {
                val restoredApp = LoginApp.fromApiValue(pending.loginApp)
                val session = pending.toQrCodeSession()
                activeSession = session
                val bitmap = withContext(bitmapDispatcher) {
                    qrBitmapGenerator(session.qrcodeContent, 720)
                }
                _uiState.update {
                    it.copy(
                        selectedApp = restoredApp,
                        qrPhase = QrUiPhase.WAITING_SCAN,
                        qrBitmap = bitmap,
                        qrContent = session.qrcodeContent,
                        statusMessage = "正在检查扫码状态...",
                        errorMessage = null
                    )
                }
                probeAndPollSession(session, autoRefreshIfExpired = true)
            } else {
                if (pending != null) {
                    runCatching { repository.clearPendingQrSession() }
                }
                fetchAndStartFreshSession()
            }
        }
    }

    fun startNewQrSession() {
        qrPollingJob?.cancel()
        activeSession = null
        qrPollingJob = viewModelScope.launch {
            runCatching { repository.clearPendingQrSession() }
            fetchAndStartFreshSession()
        }
    }

    fun resumePollingIfNeeded() {
        val state = _uiState.value
        if (state.isLoggedIn || qrPollingJob?.isActive == true) return
        if (state.qrPhase == QrUiPhase.LOGGING_IN) return

        val session = activeSession
        if (session != null) {
            qrPollingJob = viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        qrPhase = if (it.qrPhase == QrUiPhase.SCANNED_CONFIRM) {
                            QrUiPhase.SCANNED_CONFIRM
                        } else {
                            QrUiPhase.WAITING_SCAN
                        },
                        statusMessage = "正在检查扫码状态...",
                        errorMessage = null
                    )
                }
                probeAndPollSession(session, autoRefreshIfExpired = false)
            }
            return
        }

        restoreOrStartQrSession()
    }

    private suspend fun fetchAndStartFreshSession() {
        activeSession = null
        _uiState.update {
            it.copy(
                qrPhase = QrUiPhase.LOADING,
                qrBitmap = null,
                qrContent = "",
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
            return
        }

        activeSession = session
        runCatching {
            repository.savePendingQrSession(
                PendingQrSession(
                    uid = session.uid,
                    time = session.time,
                    sign = session.sign,
                    qrcodeContent = session.qrcodeContent,
                    loginApp = _uiState.value.selectedApp.apiValue,
                    createdAtMs = nowProvider()
                )
            )
        }

        val bitmap = withContext(bitmapDispatcher) {
            qrBitmapGenerator(session.qrcodeContent, 720)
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

        pollUntilDone(session, autoRefreshIfExpired = false)
    }

    /**
     * Immediately probes 115's login exchange endpoint once before entering the status long-poll.
     * On 115, probing an unconfirmed uid returns 40101017 without invalidating the QR session,
     * while an already-confirmed uid completes login immediately (~150ms) even after process death
     * or backgrounding during single-phone QR scanning.
     */
    private suspend fun probeAndPollSession(
        session: QrCodeSession,
        autoRefreshIfExpired: Boolean
    ) {
        when (val probe = tryCompleteQrLoginOnce(session)) {
            ProbeResult.LoggedIn -> return
            ProbeResult.Expired -> {
                handleExpiredSession(autoRefresh = autoRefreshIfExpired)
                return
            }
            is ProbeResult.FatalApiError -> {
                _uiState.update {
                    it.copy(
                        qrPhase = QrUiPhase.ERROR,
                        statusMessage = "登录凭证换取失败",
                        errorMessage = probe.message
                    )
                }
                return
            }
            ProbeResult.NotConfirmedYet, ProbeResult.TransientFailure -> {
                _uiState.update {
                    it.copy(
                        qrPhase = if (it.qrPhase == QrUiPhase.SCANNED_CONFIRM) {
                            QrUiPhase.SCANNED_CONFIRM
                        } else {
                            QrUiPhase.WAITING_SCAN
                        },
                        statusMessage = if (it.qrPhase == QrUiPhase.SCANNED_CONFIRM) {
                            "已扫码！请在手机 115 App 上点击确认登录"
                        } else {
                            "请打开手机 115 App 扫一扫"
                        },
                        errorMessage = null
                    )
                }
                pollUntilDone(session, autoRefreshIfExpired = autoRefreshIfExpired)
            }
        }
    }

    private sealed interface ProbeResult {
        data object LoggedIn : ProbeResult
        data object NotConfirmedYet : ProbeResult
        data object Expired : ProbeResult
        data object TransientFailure : ProbeResult
        data class FatalApiError(val message: String) : ProbeResult
    }

    private suspend fun tryCompleteQrLoginOnce(session: QrCodeSession): ProbeResult {
        return try {
            repository.completeQrLogin(session, _uiState.value.selectedApp)
            activeSession = null
            _uiState.update {
                it.copy(
                    qrPhase = QrUiPhase.LOGGING_IN,
                    isLoggedIn = true,
                    statusMessage = "登录成功！",
                    errorMessage = null
                )
            }
            ProbeResult.LoggedIn
        } catch (e: CancellationException) {
            throw e
        } catch (e: Pan115Exception.ApiError) {
            when (e.errorCode) {
                Pan115Constants.QR_NOT_CONFIRMED_CODE -> ProbeResult.NotConfirmedYet
                Pan115Constants.QR_EXPIRED_CODE -> ProbeResult.Expired
                else -> ProbeResult.FatalApiError(e.message ?: "请点击刷新二维码重试")
            }
        } catch (_: Exception) {
            ProbeResult.TransientFailure
        }
    }

    private suspend fun handleExpiredSession(autoRefresh: Boolean) {
        activeSession = null
        runCatching { repository.clearPendingQrSession() }
        if (autoRefresh) {
            fetchAndStartFreshSession()
        } else {
            _uiState.update {
                it.copy(
                    qrPhase = QrUiPhase.EXPIRED,
                    statusMessage = "二维码已过期，请点击刷新",
                    errorMessage = null
                )
            }
        }
    }

    private suspend fun pollUntilDone(
        session: QrCodeSession,
        autoRefreshIfExpired: Boolean
    ) {
        while (currentCoroutineContext().isActive) {
            val status = try {
                repository.pollQrStatus(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Pan115Exception.ApiError) {
                _uiState.update {
                    it.copy(
                        qrPhase = QrUiPhase.ERROR,
                        statusMessage = "二维码状态异常，请点击刷新",
                        errorMessage = e.message
                    )
                }
                return
            } catch (_: Exception) {
                delay(pollErrorRetryDelayMs)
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
                    delay(pollWaitingDelayMs)
                }
                status.isScanned -> {
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.SCANNED_CONFIRM,
                            statusMessage = "已扫码！请在手机 115 App 上点击确认登录"
                        )
                    }
                    delay(pollScannedDelayMs)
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
                        activeSession = null
                        _uiState.update {
                            it.copy(
                                isLoggedIn = true,
                                statusMessage = "登录成功！",
                                errorMessage = null
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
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
                    // Last-chance exchange in case the user confirmed right before /get/status expired
                    if (tryCompleteQrLoginOnce(session) == ProbeResult.LoggedIn) {
                        return
                    }
                    handleExpiredSession(autoRefresh = autoRefreshIfExpired)
                    return
                }
                status.isCanceled -> {
                    activeSession = null
                    runCatching { repository.clearPendingQrSession() }
                    _uiState.update {
                        it.copy(
                            qrPhase = QrUiPhase.EXPIRED,
                            statusMessage = "已取消登录，请点击刷新二维码",
                            errorMessage = null
                        )
                    }
                    return
                }
                else -> delay(pollWaitingDelayMs)
            }
        }
    }

    fun importWebViewCookies(
        rawCookies: String,
        userAgent: String,
        isAutoCapture: Boolean = false
    ) {
        val cookieMap = rawCookies.split(";")
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else {
                    val key = part.substring(0, idx).trim()
                    val value = part.substring(idx + 1).trim()
                    if (key.isEmpty() || value.isEmpty()) null else key to value
                }
            }
            .toMap()

        val uid = cookieMap["UID"].orEmpty()
        val cid = cookieMap["CID"].orEmpty()
        val seid = cookieMap["SEID"].orEmpty()
        val kid = cookieMap["KID"].orEmpty()

        if (uid.isBlank() || cid.isBlank() || seid.isBlank()) {
            if (!isAutoCapture) {
                _uiState.update {
                    it.copy(errorMessage = "尚未检测到完整的 115 登录 Cookie，请先在网页中完成登录")
                }
            }
            return
        }

        val cookieSig = "$uid|$cid|$seid"
        if (isAutoCapture && cookieSig == lastRejectedWebCookieSig) return
        if (webLoginJob?.isActive == true || _uiState.value.isLoggedIn) return

        qrPollingJob?.cancel()
        webLoginJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            try {
                repository.saveWebViewCredential(
                    uid = uid,
                    cid = cid,
                    seid = seid,
                    kid = kid,
                    userAgent = userAgent
                )
                activeSession = null
                lastRejectedWebCookieSig = null
                _uiState.update {
                    it.copy(
                        qrPhase = QrUiPhase.LOGGING_IN,
                        isLoggedIn = true,
                        statusMessage = "网页登录成功！",
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Pan115Exception.AuthExpired) {
                lastRejectedWebCookieSig = cookieSig
                repository.clearWebViewCookies()
                if (!isAutoCapture) {
                    _uiState.update {
                        it.copy(errorMessage = "检测到已失效的旧登录态，已自动清理，请重新扫码登录")
                    }
                }
            } catch (e: Exception) {
                if (!isAutoCapture) {
                    _uiState.update {
                        it.copy(errorMessage = e.message ?: "保存登录状态失败")
                    }
                }
            }
        }
    }

    fun stopPolling() {
        if (_uiState.value.qrPhase == QrUiPhase.LOGGING_IN) return
        qrPollingJob?.cancel()
    }

    override fun onCleared() {
        qrPollingJob?.cancel()
        webLoginJob?.cancel()
        super.onCleared()
    }

    class Factory(private val repository: LoginDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LoginViewModel(repository) as T
    }
}
