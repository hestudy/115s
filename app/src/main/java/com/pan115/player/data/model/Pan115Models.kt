package com.pan115.player.data.model

import kotlinx.serialization.Serializable

object Pan115Constants {
    // 115 Browser UA is widely accepted by downurl, m3u8, and webapi endpoints
    const val DEFAULT_USER_AGENT = "Mozilla/5.0 115Browser/27.0.5.7"
    const val WEBVIEW_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 115Browser/36.0.1"
    const val REFERER_115 = "https://115.com/"
    const val VERIFY_WEB_URL = "https://115.com/"
    const val QR_NOT_CONFIRMED_CODE = 40101017
    const val QR_EXPIRED_CODE = 40199002
}

enum class LoginApp(val apiValue: String, val displayName: String, val description: String) {
    ALIPAY_MINI("alipaymini", "支付宝小程序端", "推荐：独立会话槽位，不挤掉手机 115 App"),
    TV("tv", "TV 电视端", "推荐：大屏独立槽位，不挤掉手机 115 App"),
    WECHAT_MINI("wechatmini", "微信小程序端", "独立小程序槽位"),
    WEB("web", "网页端", "与浏览器网页登录互斥"),
    ANDROID("android", "安卓端", "会挤掉官方 115 安卓 App 登录");

    companion object {
        fun fromApiValue(value: String?): LoginApp =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: ALIPAY_MINI

        /**
         * Resolves the terminal slot from an explicit [loginApp] value, or falls back to
         * inferring the slot from 115's UID cookie ssoent segment (`<userId>_<ssoent>_<ts>`).
         */
        fun fromCredential(loginApp: String?, uid: String): LoginApp {
            entries.firstOrNull { it.apiValue.equals(loginApp, ignoreCase = true) }?.let { return it }
            val ssoent = uid.split('_').getOrNull(1)?.uppercase()
            return when (ssoent) {
                "R2" -> ALIPAY_MINI
                "I1" -> TV
                "R1" -> WECHAT_MINI
                "A1" -> WEB
                "F1", "F3" -> ANDROID
                else -> ALIPAY_MINI
            }
        }
    }
}

@Serializable
data class Pan115Credential(
    val uid: String = "",
    val cid: String = "",
    val seid: String = "",
    val kid: String = "",
    val userAgent: String = Pan115Constants.DEFAULT_USER_AGENT,
    val loginApp: String = LoginApp.ALIPAY_MINI.apiValue,
    val userName: String = "",
    val isVip: Boolean = false,
    val avatarUrl: String = ""
) {
    fun isValid(): Boolean = uid.isNotBlank() && cid.isNotBlank() && seid.isNotBlank()

    fun toCookieHeader(): String = buildList {
        if (uid.isNotBlank()) add("UID=$uid")
        if (cid.isNotBlank()) add("CID=$cid")
        if (seid.isNotBlank()) add("SEID=$seid")
        if (kid.isNotBlank()) add("KID=$kid")
    }.joinToString("; ")
}

data class QrCodeSession(
    val uid: String,
    val time: Long,
    val sign: String,
    val qrcodeContent: String
)

data class PendingQrSession(
    val uid: String,
    val time: Long,
    val sign: String,
    val qrcodeContent: String,
    val loginApp: String = LoginApp.ALIPAY_MINI.apiValue,
    val createdAtMs: Long = 0L
) {
    fun isValid(): Boolean =
        uid.isNotBlank() && time > 0L && sign.isNotBlank() && qrcodeContent.isNotBlank()

    fun isFresh(nowMs: Long, maxAgeMs: Long = DEFAULT_MAX_AGE_MS): Boolean =
        isValid() && createdAtMs > 0L && nowMs >= createdAtMs && (nowMs - createdAtMs) <= maxAgeMs

    fun toQrCodeSession(): QrCodeSession = QrCodeSession(
        uid = uid,
        time = time,
        sign = sign,
        qrcodeContent = qrcodeContent
    )

    companion object {
        const val DEFAULT_MAX_AGE_MS = 5 * 60 * 1000L
    }
}

data class SessionMaintenanceMeta(
    val credentialIssuedAtMs: Long = 0L,
    val lastKeepAliveAtMs: Long = 0L,
    val lastRenewAttemptAtMs: Long = 0L
)

data class QrCodeStatus(
    val status: Int,
    val msg: String = "",
    val version: String = ""
) {
    val isWaiting: Boolean get() = status == 0
    val isScanned: Boolean get() = status == 1
    val isAllowed: Boolean get() = status == 2
    val isExpired: Boolean get() = status == -1
    val isCanceled: Boolean get() = status == -2
}

data class UserProfile(
    val userId: String,
    val userName: String,
    val isVip: Boolean,
    val avatarUrl: String
)

enum class FileSortOrder(val apiValue: String, val label: String) {
    USER_PTIME("user_ptime", "添加时间"),
    FILE_NAME("file_name", "名称"),
    FILE_SIZE("file_size", "文件大小")
}

data class CloudItem(
    val id: String,
    val parentId: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val pickCode: String,
    val sha1: String,
    val thumbUrl: String,
    val localCoverPath: String? = null,
    val durationSeconds: Long = 0L,
    val videoDefinition: Int = 0,
    val isVideo: Boolean = false,
    val isImage: Boolean = false,
    val updatedAtSeconds: Long = 0L,
    val createdAtSeconds: Long = 0L,
    val lastPlayedPositionMs: Long = 0L,
    val lastPlayedDurationMs: Long = 0L
) {
    val coverCacheKey: String
        get() = sha1.ifBlank { pickCode.ifBlank { id } }

    val definitionBadge: String?
        get() = when {
            videoDefinition >= 5 -> "4K"
            videoDefinition == 4 -> "原画"
            videoDefinition == 3 -> "1080P"
            videoDefinition == 2 -> "720P"
            videoDefinition == 1 -> "标清"
            else -> null
        }

    val playbackProgressFraction: Float
        get() {
            val dur = if (lastPlayedDurationMs > 0L) lastPlayedDurationMs else durationSeconds * 1000L
            if (dur <= 0L || lastPlayedPositionMs <= 0L) return 0f
            return (lastPlayedPositionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }
}

data class FilePageResult(
    val cid: String,
    val items: List<CloudItem>,
    val totalCount: Int,
    val offset: Int,
    val hasMore: Boolean
)

data class VideoStreamSource(
    val id: String,
    val label: String,
    val resolutionHeight: Int,
    val bandwidth: Long,
    val url: String,
    val isHls: Boolean,
    val isOriginal: Boolean,
    val headers: Map<String, String> = emptyMap()
)

data class VideoPlayInfo(
    val pickCode: String,
    val title: String,
    val durationSeconds: Long,
    val thumbUrl: String,
    val streams: List<VideoStreamSource>,
    val previewStream: VideoStreamSource?
) {
    fun bestDefaultStream(preferOriginal: Boolean): VideoStreamSource? {
        if (streams.isEmpty()) return null
        if (preferOriginal) {
            streams.firstOrNull { it.isOriginal }?.let { return it }
        }
        return streams.firstOrNull { !it.isOriginal } ?: streams.first()
    }
}

data class UserSettings(
    val filterNonVideoFiles: Boolean = true,
    val minVideoSizeMb: Int = 50,
    val useFolderImageAsCover: Boolean = false,
    val autoExtractCovers: Boolean = true,
    val preferOriginalQuality: Boolean = true,
    val longPressBoostSpeed: Float = 2.0f,
    val gridColumns: Int = 2,
    val sortOrder: FileSortOrder = FileSortOrder.USER_PTIME,
    val sortAscending: Boolean = false
)

sealed class Pan115Exception(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class AuthExpired(message: String = "登录已失效，请重新扫码或网页登录") : Pan115Exception(message)
    class RiskControlRequired(
        val verifyUrl: String = Pan115Constants.VERIFY_WEB_URL,
        val errorCode: Int = 911,
        message: String = "触发 115 安全验证，请在弹窗中完成验证"
    ) : Pan115Exception(message)
    class ApiError(val errorCode: Int, message: String) : Pan115Exception(message)
    class NetworkError(message: String, cause: Throwable? = null) : Pan115Exception(message, cause)
}
