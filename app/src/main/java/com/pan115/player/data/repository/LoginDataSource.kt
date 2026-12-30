package com.pan115.player.data.repository

import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.PendingQrSession
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.model.QrCodeStatus

interface LoginDataSource {
    suspend fun loadPendingQrSession(): PendingQrSession?
    suspend fun savePendingQrSession(session: PendingQrSession)
    suspend fun updatePendingQrLoginApp(app: LoginApp)
    suspend fun clearPendingQrSession()
    suspend fun startQrLogin(): QrCodeSession
    suspend fun pollQrStatus(session: QrCodeSession): QrCodeStatus
    suspend fun completeQrLogin(session: QrCodeSession, app: LoginApp): Pan115Credential
    suspend fun saveWebViewCredential(
        uid: String,
        cid: String,
        seid: String,
        kid: String,
        userAgent: String
    ): Pan115Credential
    fun clearWebViewCookies()
}
