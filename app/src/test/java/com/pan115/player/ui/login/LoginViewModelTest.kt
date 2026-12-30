package com.pan115.player.ui.login

import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.PendingQrSession
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.model.QrCodeStatus
import com.pan115.player.data.repository.LoginDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeLoginDataSource(
        var pending: PendingQrSession? = null
    ) : LoginDataSource {
        var startQrCount = 0
        var pollCount = 0
        var completeCount = 0
        var clearPendingCount = 0
        var clearWebViewCookiesCount = 0
        var saveWebViewCount = 0
        var lastCompletedApp: LoginApp? = null
        var lastCompletedUid: String? = null

        var nextQrSession: () -> QrCodeSession = {
            val idx = ++startQrCount
            QrCodeSession(
                uid = "uid_$idx",
                time = 1798596400L + idx,
                sign = "sign_$idx",
                qrcodeContent = "https://115.com/scan/dg-uid_$idx"
            )
        }
        var onPoll: suspend (QrCodeSession) -> QrCodeStatus = {
            awaitCancellation()
        }
        var onComplete: suspend (QrCodeSession, LoginApp) -> Pan115Credential = { _, _ ->
            throw Pan115Exception.ApiError(Pan115Constants.QR_NOT_CONFIRMED_CODE, "老乡验证失败！")
        }
        var onSaveWebView: suspend (String, String, String, String, String) -> Pan115Credential =
            { uid, cid, seid, kid, ua ->
                Pan115Credential(uid = uid, cid = cid, seid = seid, kid = kid, userAgent = ua, loginApp = "web")
            }

        override suspend fun loadPendingQrSession(): PendingQrSession? = pending

        override suspend fun savePendingQrSession(session: PendingQrSession) {
            pending = session
        }

        override suspend fun updatePendingQrLoginApp(app: LoginApp) {
            pending = pending?.copy(loginApp = app.apiValue)
        }

        override suspend fun clearPendingQrSession() {
            clearPendingCount++
            pending = null
        }

        override suspend fun startQrLogin(): QrCodeSession = nextQrSession()

        override suspend fun pollQrStatus(session: QrCodeSession): QrCodeStatus {
            pollCount++
            return onPoll(session)
        }

        override suspend fun completeQrLogin(session: QrCodeSession, app: LoginApp): Pan115Credential {
            completeCount++
            lastCompletedUid = session.uid
            lastCompletedApp = app
            val cred = onComplete(session, app)
            pending = null
            return cred
        }

        override suspend fun saveWebViewCredential(
            uid: String,
            cid: String,
            seid: String,
            kid: String,
            userAgent: String
        ): Pan115Credential {
            saveWebViewCount++
            val cred = onSaveWebView(uid, cid, seid, kid, userAgent)
            pending = null
            return cred
        }

        override fun clearWebViewCookies() {
            clearWebViewCookiesCount++
        }
    }

    private fun createViewModel(
        repo: FakeLoginDataSource,
        nowMs: Long = 1_000_000L
    ): LoginViewModel = LoginViewModel(
        repository = repo,
        nowProvider = { nowMs },
        qrBitmapGenerator = { _, _ -> null },
        bitmapDispatcher = testDispatcher,
        pollWaitingDelayMs = 10L,
        pollScannedDelayMs = 10L,
        pollErrorRetryDelayMs = 10L
    )

    @Test
    fun processDeathRestore_completesLoginImmediatelyWhenUserConfirmedIn115App() = runTest(testDispatcher) {
        val now = 2_000_000L
        val persisted = PendingQrSession(
            uid = "uid_saved",
            time = 1798596500L,
            sign = "sig_saved",
            qrcodeContent = "https://115.com/scan/dg-uid_saved",
            loginApp = LoginApp.TV.apiValue,
            createdAtMs = now - 25_000L
        )
        val repo = FakeLoginDataSource(pending = persisted).apply {
            onComplete = { session, app ->
                assertEquals("uid_saved", session.uid)
                assertEquals(LoginApp.TV, app)
                Pan115Credential(uid = "U1", cid = "C1", seid = "S1", loginApp = app.apiValue)
            }
        }

        val vm = createViewModel(repo, nowMs = now)
        advanceUntilIdle()

        assertEquals(0, repo.startQrCount)
        assertEquals(1, repo.completeCount)
        assertEquals(0, repo.pollCount)
        assertTrue(vm.uiState.value.isLoggedIn)
        assertEquals(LoginApp.TV, vm.uiState.value.selectedApp)
        assertNull(repo.pending)
    }

    @Test
    fun processDeathRestore_keepsSameQrCodeWhenNotYetConfirmedAndResumesPolling() = runTest(testDispatcher) {
        val now = 2_000_000L
        val persisted = PendingQrSession(
            uid = "uid_saved",
            time = 1798596500L,
            sign = "sig_saved",
            qrcodeContent = "https://115.com/scan/dg-uid_saved",
            loginApp = LoginApp.WECHAT_MINI.apiValue,
            createdAtMs = now - 20_000L
        )
        var confirmed = false
        val repo = FakeLoginDataSource(pending = persisted).apply {
            onComplete = { _, app ->
                if (!confirmed) {
                    throw Pan115Exception.ApiError(Pan115Constants.QR_NOT_CONFIRMED_CODE, "老乡验证失败！")
                }
                Pan115Credential(uid = "U2", cid = "C2", seid = "S2", loginApp = app.apiValue)
            }
            onPoll = { session ->
                assertEquals("uid_saved", session.uid)
                confirmed = true
                QrCodeStatus(status = 2, msg = "allowed")
            }
        }

        val vm = createViewModel(repo, nowMs = now)
        advanceUntilIdle()

        assertEquals(0, repo.startQrCount)
        assertEquals("https://115.com/scan/dg-uid_saved", vm.uiState.value.qrContent)
        assertEquals(LoginApp.WECHAT_MINI, vm.uiState.value.selectedApp)
        assertTrue(vm.uiState.value.isLoggedIn)
        assertEquals(2, repo.completeCount)
    }

    @Test
    fun processDeathRestore_expiredPersistedSessionAutoRefreshesToFreshQr() = runTest(testDispatcher) {
        val now = 2_000_000L
        val persisted = PendingQrSession(
            uid = "uid_old",
            time = 1798596000L,
            sign = "sig_old",
            qrcodeContent = "https://115.com/scan/dg-uid_old",
            loginApp = LoginApp.ALIPAY_MINI.apiValue,
            createdAtMs = now - 60_000L
        )
        val repo = FakeLoginDataSource(pending = persisted).apply {
            onPoll = { session ->
                if (session.uid == "uid_old") {
                    QrCodeStatus(status = -1, msg = "二维码已过期")
                } else {
                    awaitCancellation()
                }
            }
        }

        val vm = createViewModel(repo, nowMs = now)
        runCurrent()

        assertEquals(1, repo.startQrCount)
        assertEquals("https://115.com/scan/dg-uid_1", vm.uiState.value.qrContent)
        assertEquals(QrUiPhase.WAITING_SCAN, vm.uiState.value.qrPhase)
        assertEquals("uid_1", repo.pending?.uid)
        vm.stopPolling()
    }

    @Test
    fun backgroundStopAndResume_preservesQrAndCompletesImmediatelyIfConfirmedWhileAway() = runTest(testDispatcher) {
        var confirmed = false
        val repo = FakeLoginDataSource().apply {
            onComplete = { session, app ->
                if (!confirmed) {
                    throw Pan115Exception.ApiError(Pan115Constants.QR_NOT_CONFIRMED_CODE, "老乡验证失败！")
                }
                Pan115Credential(uid = "U3", cid = "C3", seid = "S3", loginApp = app.apiValue)
            }
            onPoll = {
                awaitCancellation()
            }
        }

        val vm = createViewModel(repo)
        runCurrent()
        assertEquals(1, repo.startQrCount)
        assertEquals("https://115.com/scan/dg-uid_1", vm.uiState.value.qrContent)
        assertEquals("uid_1", repo.pending?.uid)

        // User switches to 115 App (ON_STOP)
        vm.stopPolling()
        // User scans & confirms inside 115 App
        confirmed = true
        // User returns to 115s (ON_RESUME)
        vm.resumePollingIfNeeded()
        advanceUntilIdle()

        assertEquals("Must NOT generate a new QR code on resume", 1, repo.startQrCount)
        assertEquals("uid_1", repo.lastCompletedUid)
        assertTrue(vm.uiState.value.isLoggedIn)
        assertNull(repo.pending)
    }

    @Test
    fun selectLoginApp_persistsUpdatedAppSlotWithoutRegeneratingQr() = runTest(testDispatcher) {
        val repo = FakeLoginDataSource()
        val vm = createViewModel(repo)
        runCurrent()

        assertEquals(1, repo.startQrCount)
        assertEquals(LoginApp.ALIPAY_MINI.apiValue, repo.pending?.loginApp)

        vm.selectLoginApp(LoginApp.TV)
        runCurrent()

        assertEquals(1, repo.startQrCount)
        assertEquals(LoginApp.TV, vm.uiState.value.selectedApp)
        assertEquals(LoginApp.TV.apiValue, repo.pending?.loginApp)
        vm.stopPolling()
    }

    @Test
    fun manualRefresh_clearsPersistedSessionAndFetchesFreshQr() = runTest(testDispatcher) {
        val repo = FakeLoginDataSource()
        val vm = createViewModel(repo)
        runCurrent()
        assertEquals("uid_1", repo.pending?.uid)

        vm.startNewQrSession()
        runCurrent()
        assertEquals(2, repo.startQrCount)
        assertEquals("uid_2", repo.pending?.uid)
        assertEquals("https://115.com/scan/dg-uid_2", vm.uiState.value.qrContent)
        vm.stopPolling()
    }

    @Test
    fun webViewImport_rejectsStaleExpiredCookiesWithoutLoggingInAndDeduplicatesAutoCapture() = runTest(testDispatcher) {
        val repo = FakeLoginDataSource().apply {
            onSaveWebView = { _, _, _, _, _ ->
                throw Pan115Exception.AuthExpired("请先登录,后操作！")
            }
        }
        val vm = createViewModel(repo)
        runCurrent()

        val staleCookies = "UID=old_u; CID=old_c; SEID=old_s"
        // First auto-capture detects expired cookies, clears WebView cookies, does NOT log in or flash error
        vm.importWebViewCookies(staleCookies, Pan115Constants.WEBVIEW_USER_AGENT, isAutoCapture = true)
        runCurrent()

        assertFalse(vm.uiState.value.isLoggedIn)
        assertEquals(1, repo.saveWebViewCount)
        assertEquals(1, repo.clearWebViewCookiesCount)
        assertNull(vm.uiState.value.errorMessage)

        // Repeated periodic auto-capture of the same rejected cookie does not spam API calls
        vm.importWebViewCookies(staleCookies, Pan115Constants.WEBVIEW_USER_AGENT, isAutoCapture = true)
        runCurrent()
        assertEquals(1, repo.saveWebViewCount)

        // Manual click surfaces a clear message
        vm.importWebViewCookies(staleCookies, Pan115Constants.WEBVIEW_USER_AGENT, isAutoCapture = false)
        runCurrent()
        assertEquals(2, repo.saveWebViewCount)
        assertNotNull(vm.uiState.value.errorMessage)

        // Once fresh valid cookies arrive, auto-capture succeeds cleanly
        repo.onSaveWebView = { uid, cid, seid, kid, ua ->
            Pan115Credential(uid = uid, cid = cid, seid = seid, kid = kid, userAgent = ua, loginApp = "web")
        }
        vm.importWebViewCookies("UID=new_u; CID=new_c; SEID=new_s; KID=new_k", Pan115Constants.WEBVIEW_USER_AGENT, isAutoCapture = true)
        runCurrent()

        assertTrue(vm.uiState.value.isLoggedIn)
        assertNull(repo.pending)
        vm.stopPolling()
    }
}
