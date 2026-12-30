package com.pan115.player.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.PendingQrSession
import com.pan115.player.data.model.SessionMaintenanceMeta
import com.pan115.player.data.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.pan115DataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pan115_session",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class SessionStore(private val context: Context) {

    private object Keys {
        val UID = stringPreferencesKey("uid")
        val CID = stringPreferencesKey("cid")
        val SEID = stringPreferencesKey("seid")
        val KID = stringPreferencesKey("kid")
        val USER_AGENT = stringPreferencesKey("user_agent")
        val LOGIN_APP = stringPreferencesKey("login_app")
        val USER_NAME = stringPreferencesKey("user_name")
        val IS_VIP = booleanPreferencesKey("is_vip")
        val AVATAR_URL = stringPreferencesKey("avatar_url")

        val FILTER_NON_VIDEO = booleanPreferencesKey("filter_non_video")
        val MIN_VIDEO_SIZE_MB = intPreferencesKey("min_video_size_mb")
        val USE_FOLDER_IMAGE_COVER = booleanPreferencesKey("use_folder_image_cover")
        val AUTO_EXTRACT_COVERS = booleanPreferencesKey("auto_extract_covers")
        val PREFER_ORIGINAL = booleanPreferencesKey("prefer_original")
        val LONG_PRESS_BOOST_SPEED = floatPreferencesKey("long_press_boost_speed")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val SORT_ASC = booleanPreferencesKey("sort_asc")

        val PENDING_QR_UID = stringPreferencesKey("pending_qr_uid")
        val PENDING_QR_TIME = longPreferencesKey("pending_qr_time")
        val PENDING_QR_SIGN = stringPreferencesKey("pending_qr_sign")
        val PENDING_QR_CONTENT = stringPreferencesKey("pending_qr_content")
        val PENDING_QR_APP = stringPreferencesKey("pending_qr_app")
        val PENDING_QR_CREATED_AT = longPreferencesKey("pending_qr_created_at")

        val CREDENTIAL_ISSUED_AT = longPreferencesKey("credential_issued_at")
        val LAST_KEEP_ALIVE_AT = longPreferencesKey("last_keep_alive_at")
        val LAST_RENEW_ATTEMPT_AT = longPreferencesKey("last_renew_attempt_at")
    }

    private val _cachedCredential = MutableStateFlow(Pan115Credential())
    val cachedCredential: StateFlow<Pan115Credential> = _cachedCredential.asStateFlow()

    val credentialFlow: Flow<Pan115Credential> = context.pan115DataStore.data.map { prefs ->
        Pan115Credential(
            uid = prefs[Keys.UID].orEmpty(),
            cid = prefs[Keys.CID].orEmpty(),
            seid = prefs[Keys.SEID].orEmpty(),
            kid = prefs[Keys.KID].orEmpty(),
            userAgent = prefs[Keys.USER_AGENT].orEmpty().ifBlank { Pan115Constants.DEFAULT_USER_AGENT },
            loginApp = prefs[Keys.LOGIN_APP].orEmpty().ifBlank { LoginApp.ALIPAY_MINI.apiValue },
            userName = prefs[Keys.USER_NAME].orEmpty(),
            isVip = prefs[Keys.IS_VIP] ?: false,
            avatarUrl = prefs[Keys.AVATAR_URL].orEmpty()
        )
    }

    private fun readSettings(prefs: Preferences): UserSettings = UserSettings(
        filterNonVideoFiles = prefs[Keys.FILTER_NON_VIDEO] ?: true,
        minVideoSizeMb = prefs[Keys.MIN_VIDEO_SIZE_MB] ?: 50,
        useFolderImageAsCover = prefs[Keys.USE_FOLDER_IMAGE_COVER] ?: false,
        autoExtractCovers = prefs[Keys.AUTO_EXTRACT_COVERS] ?: true,
        preferOriginalQuality = prefs[Keys.PREFER_ORIGINAL] ?: true,
        longPressBoostSpeed = prefs[Keys.LONG_PRESS_BOOST_SPEED] ?: 2.0f,
        gridColumns = prefs[Keys.GRID_COLUMNS] ?: 2,
        sortOrder = FileSortOrder.entries.firstOrNull { it.apiValue == prefs[Keys.SORT_ORDER] }
            ?: FileSortOrder.USER_PTIME,
        sortAscending = prefs[Keys.SORT_ASC] ?: false
    )

    val settingsFlow: Flow<UserSettings> = context.pan115DataStore.data.map(::readSettings)

    suspend fun hydrate(): Pan115Credential {
        val loaded = credentialFlow.first()
        _cachedCredential.value = loaded
        return loaded
    }

    fun currentCredential(): Pan115Credential = _cachedCredential.value

    suspend fun saveCredential(
        credential: Pan115Credential,
        issuedAtMs: Long? = null
    ) {
        _cachedCredential.value = credential
        context.pan115DataStore.edit { prefs ->
            prefs[Keys.UID] = credential.uid
            prefs[Keys.CID] = credential.cid
            prefs[Keys.SEID] = credential.seid
            prefs[Keys.KID] = credential.kid
            prefs[Keys.USER_AGENT] = credential.userAgent
            prefs[Keys.LOGIN_APP] = credential.loginApp
            prefs[Keys.USER_NAME] = credential.userName
            prefs[Keys.IS_VIP] = credential.isVip
            prefs[Keys.AVATAR_URL] = credential.avatarUrl
            if (issuedAtMs != null && issuedAtMs > 0L) {
                prefs[Keys.CREDENTIAL_ISSUED_AT] = issuedAtMs
                prefs[Keys.LAST_KEEP_ALIVE_AT] = issuedAtMs
                prefs.remove(Keys.LAST_RENEW_ATTEMPT_AT)
            }
        }
    }

    suspend fun clearCredential() {
        _cachedCredential.value = Pan115Credential()
        context.pan115DataStore.edit { prefs ->
            prefs.remove(Keys.UID)
            prefs.remove(Keys.CID)
            prefs.remove(Keys.SEID)
            prefs.remove(Keys.KID)
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.IS_VIP)
            prefs.remove(Keys.AVATAR_URL)
            prefs.remove(Keys.CREDENTIAL_ISSUED_AT)
            prefs.remove(Keys.LAST_KEEP_ALIVE_AT)
            prefs.remove(Keys.LAST_RENEW_ATTEMPT_AT)
        }
    }

    suspend fun loadMaintenanceMeta(): SessionMaintenanceMeta {
        val prefs = context.pan115DataStore.data.first()
        return SessionMaintenanceMeta(
            credentialIssuedAtMs = prefs[Keys.CREDENTIAL_ISSUED_AT] ?: 0L,
            lastKeepAliveAtMs = prefs[Keys.LAST_KEEP_ALIVE_AT] ?: 0L,
            lastRenewAttemptAtMs = prefs[Keys.LAST_RENEW_ATTEMPT_AT] ?: 0L
        )
    }

    suspend fun updateMaintenanceMeta(transform: (SessionMaintenanceMeta) -> SessionMaintenanceMeta) {
        context.pan115DataStore.edit { prefs ->
            val current = SessionMaintenanceMeta(
                credentialIssuedAtMs = prefs[Keys.CREDENTIAL_ISSUED_AT] ?: 0L,
                lastKeepAliveAtMs = prefs[Keys.LAST_KEEP_ALIVE_AT] ?: 0L,
                lastRenewAttemptAtMs = prefs[Keys.LAST_RENEW_ATTEMPT_AT] ?: 0L
            )
            val updated = transform(current)
            if (updated.credentialIssuedAtMs > 0L) {
                prefs[Keys.CREDENTIAL_ISSUED_AT] = updated.credentialIssuedAtMs
            } else {
                prefs.remove(Keys.CREDENTIAL_ISSUED_AT)
            }
            if (updated.lastKeepAliveAtMs > 0L) {
                prefs[Keys.LAST_KEEP_ALIVE_AT] = updated.lastKeepAliveAtMs
            } else {
                prefs.remove(Keys.LAST_KEEP_ALIVE_AT)
            }
            if (updated.lastRenewAttemptAtMs > 0L) {
                prefs[Keys.LAST_RENEW_ATTEMPT_AT] = updated.lastRenewAttemptAtMs
            } else {
                prefs.remove(Keys.LAST_RENEW_ATTEMPT_AT)
            }
        }
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.pan115DataStore.edit { prefs ->
            val updated = transform(readSettings(prefs))
            prefs[Keys.FILTER_NON_VIDEO] = updated.filterNonVideoFiles
            prefs[Keys.MIN_VIDEO_SIZE_MB] = updated.minVideoSizeMb
            prefs[Keys.USE_FOLDER_IMAGE_COVER] = updated.useFolderImageAsCover
            prefs[Keys.AUTO_EXTRACT_COVERS] = updated.autoExtractCovers
            prefs[Keys.PREFER_ORIGINAL] = updated.preferOriginalQuality
            prefs[Keys.LONG_PRESS_BOOST_SPEED] = updated.longPressBoostSpeed
            prefs[Keys.GRID_COLUMNS] = updated.gridColumns
            prefs[Keys.SORT_ORDER] = updated.sortOrder.apiValue
            prefs[Keys.SORT_ASC] = updated.sortAscending
        }
    }

    suspend fun loadPendingQrSession(): PendingQrSession? {
        val prefs = context.pan115DataStore.data.first()
        val uid = prefs[Keys.PENDING_QR_UID].orEmpty()
        val time = prefs[Keys.PENDING_QR_TIME] ?: 0L
        val sign = prefs[Keys.PENDING_QR_SIGN].orEmpty()
        val content = prefs[Keys.PENDING_QR_CONTENT].orEmpty()
        val loginApp = prefs[Keys.PENDING_QR_APP].orEmpty().ifBlank { LoginApp.ALIPAY_MINI.apiValue }
        val createdAtMs = prefs[Keys.PENDING_QR_CREATED_AT] ?: 0L
        val candidate = PendingQrSession(
            uid = uid,
            time = time,
            sign = sign,
            qrcodeContent = content,
            loginApp = loginApp,
            createdAtMs = createdAtMs
        )
        return candidate.takeIf { it.isValid() }
    }

    suspend fun savePendingQrSession(session: PendingQrSession) {
        context.pan115DataStore.edit { prefs ->
            prefs[Keys.PENDING_QR_UID] = session.uid
            prefs[Keys.PENDING_QR_TIME] = session.time
            prefs[Keys.PENDING_QR_SIGN] = session.sign
            prefs[Keys.PENDING_QR_CONTENT] = session.qrcodeContent
            prefs[Keys.PENDING_QR_APP] = session.loginApp
            prefs[Keys.PENDING_QR_CREATED_AT] = session.createdAtMs
        }
    }

    suspend fun updatePendingQrLoginApp(loginApp: String) {
        context.pan115DataStore.edit { prefs ->
            if (!prefs[Keys.PENDING_QR_UID].isNullOrBlank()) {
                prefs[Keys.PENDING_QR_APP] = loginApp
            }
        }
    }

    suspend fun clearPendingQrSession() {
        context.pan115DataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_QR_UID)
            prefs.remove(Keys.PENDING_QR_TIME)
            prefs.remove(Keys.PENDING_QR_SIGN)
            prefs.remove(Keys.PENDING_QR_CONTENT)
            prefs.remove(Keys.PENDING_QR_APP)
            prefs.remove(Keys.PENDING_QR_CREATED_AT)
        }
    }
}
