package com.pan115.player.data.remote

import com.pan115.player.core.crypto.M115Crypto
import com.pan115.player.core.network.ApiRateLimiter
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FilePageResult
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.model.QrCodeStatus
import com.pan115.player.data.model.UserProfile
import com.pan115.player.data.model.VideoPlayInfo
import com.pan115.player.data.model.VideoStreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Pan115Endpoints(
    val qrTokenUrl: String = "https://qrcodeapi.115.com/api/1.0/web/1.0/token",
    val qrStatusUrl: String = "https://qrcodeapi.115.com/get/status/",
    val qrScanUrl: String = "https://qrcodeapi.115.com/api/2.0/prompt.php",
    val qrConfirmUrl: String = "https://qrcodeapi.115.com/api/2.0/slogin.php",
    val qrLoginTemplate: String = "https://passportapi.115.com/app/1.0/%s/1.0/login/qrcode",
    val statusCheckUrl: String = "https://my.115.com/?ct=guide&ac=status",
    val userInfoUrl: String = "https://my.115.com/?ct=ajax&ac=nav",
    val fileListUrl: String = "https://webapi.115.com/files",
    val fileListNatsortUrl: String = "https://aps.115.com/natsort/files.php",
    val fileSearchUrl: String = "https://webapi.115.com/files/search",
    val videoInfoUrl: String = "https://webapi.115.com/files/video",
    val videoM3u8PrimaryTemplate: String = "https://115.com/api/video/m3u8/%s.m3u8",
    val videoM3u8FallbackTemplate: String = "https://v.anxia.com/site/api/video/m3u8/%s.m3u8",
    val chromeDownUrl: String = "https://proapi.115.com/app/chrome/downurl",
    val androidDownUrl: String = "https://proapi.115.com/android/2.0/ufile/download"
)

class Pan115ApiClient(
    private val okHttpClient: OkHttpClient,
    private val credentialProvider: () -> Pan115Credential,
    private val endpoints: Pan115Endpoints = Pan115Endpoints(),
    private val rateLimiter: ApiRateLimiter = ApiRateLimiter(minIntervalMs = 450L)
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val videoExtensions = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts",
        "rmvb", "rm", "mpg", "mpeg", "vob", "3gp", "f4v", "asf", "ogm", "divx"
    )
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

    suspend fun startQrLogin(): QrCodeSession = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(endpoints.qrTokenUrl)
            .header("User-Agent", currentUserAgent())
            .get()
            .build()
        val root = executeJsonCancellable(req)
        checkQrError(root)
        val data = root["data"]?.asObjectOrNull()
            ?: throw Pan115Exception.ApiError(-1, "二维码响应缺少 data")
        QrCodeSession(
            uid = data.str("uid"),
            time = data.lng("time"),
            sign = data.str("sign"),
            qrcodeContent = data.str("qrcode")
        )
    }

    /**
     * Long-polling call to 115 QR status endpoint. Does NOT go through the general rate limiter
     * because 115 holds the HTTP connection open until scan/timeout. Uses cancellable OkHttp
     * execution so coroutine cancellation aborts the underlying socket immediately instead of
     * leaving orphaned long-polls that could swallow a status=2 confirmation.
     */
    suspend fun pollQrStatus(session: QrCodeSession): QrCodeStatus = withContext(Dispatchers.IO) {
        val url = endpoints.qrStatusUrl.toHttpUrl().newBuilder()
            .addQueryParameter("uid", session.uid)
            .addQueryParameter("time", session.time.toString())
            .addQueryParameter("sign", session.sign)
            .addQueryParameter("_", (System.currentTimeMillis() / 1000L).toString())
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", currentUserAgent())
            .get()
            .build()
        val root = executeJsonCancellable(req)
        val state = root.int("state", 1)
        val code = root.int("code", 0)
        // Code 40199002 means QR expired
        if (code == Pan115Constants.QR_EXPIRED_CODE) {
            return@withContext QrCodeStatus(status = -1, msg = "二维码已过期")
        }
        val data = root["data"]?.asObjectOrNull()
        if (state == 0) {
            if (code != 0) {
                throw Pan115Exception.ApiError(code, root.str("message").ifBlank { "二维码状态查询失败($code)" })
            }
            if (data == null || data["status"] == null) {
                return@withContext QrCodeStatus(status = -1, msg = "二维码已过期")
            }
        }
        if (data == null) return@withContext QrCodeStatus(status = 0)
        QrCodeStatus(
            status = data.int("status", 0),
            msg = data.str("msg"),
            version = data.str("version")
        )
    }

    suspend fun finishQrLogin(session: QrCodeSession, app: LoginApp): Pan115Credential = withContext(Dispatchers.IO) {
        val url = String.format(Locale.US, endpoints.qrLoginTemplate, app.apiValue)
        val body = FormBody.Builder()
            .add("account", session.uid)
            .add("app", app.apiValue)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", currentUserAgent())
            .post(body)
            .build()
        val root = executeJsonCancellable(req)
        checkQrError(root)
        val data = root["data"]?.asObjectOrNull()
            ?: throw Pan115Exception.ApiError(-1, "登录响应缺少 data")
        val cookieObj = data["cookie"]?.asObjectOrNull()
            ?: throw Pan115Exception.ApiError(-1, "登录响应缺少 cookie")
        val faceObj = data["face"]?.asObjectOrNull()
        val credential = Pan115Credential(
            uid = cookieObj.str("UID"),
            cid = cookieObj.str("CID"),
            seid = cookieObj.str("SEID"),
            kid = cookieObj.str("KID"),
            userAgent = currentUserAgent(),
            loginApp = app.apiValue,
            userName = data.str("user_name"),
            isVip = data.lng("is_vip") > 0L,
            avatarUrl = faceObj?.str("face_m").orEmpty().ifBlank { faceObj?.str("face_s").orEmpty() }
        )
        if (!credential.isValid()) {
            throw Pan115Exception.ApiError(-1, "未能获取到完整的 115 登录凭证")
        }
        credential
    }

    suspend fun checkSessionValid(): Boolean = rateLimiter.withPermit {
        withContext(Dispatchers.IO) {
            val cred = credentialProvider()
            if (!cred.isValid()) return@withContext false
            val url = endpoints.statusCheckUrl.toHttpUrl().newBuilder()
                .addQueryParameter("_", System.currentTimeMillis().toString())
                .build()
            val req = authedRequestBuilder(url.toString(), cred).get().build()
            try {
                val root = executeJsonCancellable(req)
                root.bool("state")
            } catch (_: Pan115Exception.AuthExpired) {
                false
            } catch (_: Pan115Exception.ApiError) {
                // 115 returns an HTML redirect page instead of JSON on /?ct=guide&ac=status when logged out
                false
            }
        }
    }

    /**
     * Silently renews an active 115 session by self-scanning and confirming a fresh QR token
     * with the existing valid cookies, then exchanging it for new credentials on the same
     * terminal slot without kicking out other devices.
     */
    suspend fun selfRenewCredential(currentCred: Pan115Credential): Pan115Credential = withContext(Dispatchers.IO) {
        if (!currentCred.isValid()) throw Pan115Exception.AuthExpired()

        val qrSession = rateLimiter.withPermit { startQrLogin() }

        rateLimiter.withPermit {
            val scanUrl = endpoints.qrScanUrl.toHttpUrl().newBuilder()
                .addQueryParameter("uid", qrSession.uid)
                .build()
            val scanReq = authedRequestBuilder(scanUrl.toString(), currentCred).get().build()
            val scanRoot = executeJsonCancellable(scanReq)
            checkBasicError(scanRoot)
        }

        rateLimiter.withPermit {
            val confirmUrl = endpoints.qrConfirmUrl.toHttpUrl().newBuilder()
                .addQueryParameter("key", qrSession.uid)
                .addQueryParameter("uid", qrSession.uid)
                .addQueryParameter("client", "0")
                .build()
            val confirmReq = authedRequestBuilder(confirmUrl.toString(), currentCred).get().build()
            val confirmRoot = executeJsonCancellable(confirmReq)
            checkBasicError(confirmRoot)
        }

        val targetApp = LoginApp.fromCredential(currentCred.loginApp, currentCred.uid)
        val fresh = rateLimiter.withPermit { finishQrLogin(qrSession, targetApp) }
        fresh.copy(
            userAgent = currentCred.userAgent.ifBlank { fresh.userAgent },
            userName = fresh.userName.ifBlank { currentCred.userName },
            isVip = fresh.isVip || currentCred.isVip,
            avatarUrl = fresh.avatarUrl.ifBlank { currentCred.avatarUrl }
        )
    }

    suspend fun fetchUserProfile(): UserProfile = rateLimiter.withPermit {
        withContext(Dispatchers.IO) {
            fetchUserProfileForCredentialInternal(requireCredential())
        }
    }

    /**
     * Validates a candidate credential (e.g. captured from WebView CookieManager) against 115's
     * non-destructive user nav endpoint before committing it to session storage.
     * Throws [Pan115Exception.AuthExpired] when 115 explicitly reports the cookies are not logged in.
     */
    suspend fun validateWebViewCredential(cred: Pan115Credential): UserProfile = withContext(Dispatchers.IO) {
        if (!cred.isValid()) throw Pan115Exception.AuthExpired()
        val req = authedRequestBuilder(endpoints.userInfoUrl, cred).get().build()
        val root = executeJsonCancellable(req)
        if (!root.bool("state")) {
            val code = extractErrorCode(root)
            val msg = root.str("error").ifBlank { root.str("msg").ifBlank { root.str("message") } }
            when (code) {
                911 -> throw Pan115Exception.RiskControlRequired(errorCode = code, message = msg.ifBlank { "触发 115 安全验证" })
                else -> throw Pan115Exception.AuthExpired(msg.ifBlank { "网页登录态已失效，请重新登录" })
            }
        }
        parseUserProfile(root, cred)
    }

    private fun fetchUserProfileForCredentialInternal(cred: Pan115Credential): UserProfile {
        val req = authedRequestBuilder(endpoints.userInfoUrl, cred).get().build()
        val root = executeJson(req)
        checkBasicError(root)
        return parseUserProfile(root, cred)
    }

    private fun parseUserProfile(root: JsonObject, cred: Pan115Credential): UserProfile {
        val data = root["data"]?.asObjectOrNull() ?: JsonObject(emptyMap())
        return UserProfile(
            userId = data.str("user_id").ifBlank { cred.uid.substringBefore("_") },
            userName = data.str("user_name").ifBlank { cred.userName },
            isVip = data.int("vip") > 0 || cred.isVip,
            avatarUrl = data.str("face").ifBlank { cred.avatarUrl }
        )
    }

    suspend fun listFiles(
        cid: String = "0",
        offset: Int = 0,
        limit: Int = 100,
        order: FileSortOrder = FileSortOrder.USER_PTIME,
        asc: Boolean = false,
        showDir: Boolean = true,
        fileType: Int? = null
    ): FilePageResult = rateLimiter.withPermit {
        withContext(Dispatchers.IO) {
            val cred = requireCredential()
            val safeCid = cid.ifBlank { "0" }
            val primaryRoot = executeListRequest(
                baseUrl = endpoints.fileListUrl,
                cid = safeCid,
                offset = offset,
                limit = limit,
                order = order,
                asc = asc,
                showDir = showDir,
                fileType = fileType,
                cred = cred
            )

            // 115 returns errNo=20130827 when sorting huge folders by file_name on webapi;
            // switch seamlessly to aps.115.com/natsort/files.php.
            val errCode = extractErrorCode(primaryRoot)
            val root = if (!primaryRoot.bool("state") && errCode == 20130827) {
                executeListRequest(
                    baseUrl = endpoints.fileListNatsortUrl,
                    cid = safeCid,
                    offset = offset,
                    limit = limit,
                    order = order,
                    asc = asc,
                    showDir = showDir,
                    fileType = fileType,
                    cred = cred
                )
            } else {
                primaryRoot
            }

            checkBasicError(root)
            val dataArray = root["data"] as? JsonArray ?: JsonArray(emptyList())
            val items = dataArray.mapNotNull { elem ->
                elem.asObjectOrNull()?.let { parseCloudItem(it, safeCid) }
            }
            val totalCount = root.int("count", items.size)
            val respOffset = root.int("offset", offset)
            val hasMore = (respOffset + items.size) < totalCount && items.isNotEmpty()
            FilePageResult(
                cid = safeCid,
                items = items,
                totalCount = totalCount,
                offset = respOffset,
                hasMore = hasMore
            )
        }
    }

    suspend fun searchFiles(
        cid: String = "0",
        query: String,
        offset: Int = 0,
        limit: Int = 100,
        order: FileSortOrder = FileSortOrder.USER_PTIME,
        asc: Boolean = false,
        fileType: Int? = null
    ): FilePageResult = rateLimiter.withPermit {
        withContext(Dispatchers.IO) {
            val cred = requireCredential()
            val safeCid = cid.ifBlank { "0" }
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext FilePageResult(
                    cid = safeCid,
                    items = emptyList(),
                    totalCount = 0,
                    offset = 0,
                    hasMore = false
                )
            }
            val urlBuilder = endpoints.fileSearchUrl.toHttpUrl().newBuilder()
                .addQueryParameter("aid", "1")
                .addQueryParameter("cid", safeCid)
                .addQueryParameter("search_value", trimmed)
                .addQueryParameter("offset", offset.coerceAtLeast(0).toString())
                .addQueryParameter("limit", limit.coerceIn(1, 500).toString())
                .addQueryParameter("o", order.apiValue)
                .addQueryParameter("asc", if (asc) "1" else "0")
                .addQueryParameter("format", "json")
                .addQueryParameter("fc_mix", "0")
            if (fileType != null) {
                urlBuilder.addQueryParameter("type", fileType.toString())
            }
            val req = authedRequestBuilder(urlBuilder.build().toString(), cred).get().build()
            val root = executeJson(req)
            checkBasicError(root)
            val dataArray = root["data"] as? JsonArray ?: JsonArray(emptyList())
            val items = dataArray.mapNotNull { elem ->
                elem.asObjectOrNull()?.let { parseCloudItem(it, safeCid) }
            }
            val totalCount = root.int("count", items.size)
            val respOffset = root.int("offset", offset)
            val hasMore = (respOffset + items.size) < totalCount && items.isNotEmpty()
            FilePageResult(
                cid = safeCid,
                items = items,
                totalCount = totalCount,
                offset = respOffset,
                hasMore = hasMore
            )
        }
    }

    private fun executeListRequest(
        baseUrl: String,
        cid: String,
        offset: Int,
        limit: Int,
        order: FileSortOrder,
        asc: Boolean,
        showDir: Boolean,
        fileType: Int?,
        cred: Pan115Credential
    ): JsonObject {
        val urlBuilder = baseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("aid", "1")
            .addQueryParameter("cid", cid)
            .addQueryParameter("o", order.apiValue)
            .addQueryParameter("asc", if (asc) "1" else "0")
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("show_dir", if (showDir) "1" else "0")
            .addQueryParameter("limit", limit.coerceIn(1, 500).toString())
            .addQueryParameter("snap", "0")
            .addQueryParameter("natsort", "0")
            .addQueryParameter("record_open_time", "1")
            .addQueryParameter("format", "json")
            .addQueryParameter("fc_mix", "0")
        if (fileType != null) {
            urlBuilder.addQueryParameter("type", fileType.toString())
        }
        val req = authedRequestBuilder(urlBuilder.build().toString(), cred).get().build()
        return executeJson(req)
    }

    /**
     * Fetches all available playback sources for a video:
     * 1. Original direct link (via M115-encrypted downurl) for max BT quality
     * 2. Multi-bitrate HLS m3u8 variants (4K / 1080P / 720P / SD) from 115 transcoding
     * 3. Automatically picks the lowest-bitrate HLS stream for real-time frame scrubbing
     */
    suspend fun getVideoPlayInfo(
        pickCode: String,
        fallbackTitle: String = "",
        fallbackThumb: String = "",
        fallbackDurationSec: Long = 0L
    ): VideoPlayInfo = withContext(Dispatchers.IO) {
        val cred = requireCredential()
        val streams = mutableListOf<VideoStreamSource>()
        var title = fallbackTitle
        var thumbUrl = fallbackThumb
        var durationSec = fallbackDurationSec

        // 1. Fetch video metadata (also gives thumb_url, play_long, sometimes video_url)
        val videoMetaResult = runCatching {
            rateLimiter.withPermit { fetchVideoMetadata(pickCode, cred) }
        }.onFailure {
            if (it is Pan115Exception.RiskControlRequired || it is Pan115Exception.AuthExpired) throw it
        }.getOrNull()

        if (videoMetaResult != null) {
            if (videoMetaResult.title.isNotBlank()) title = videoMetaResult.title
            if (videoMetaResult.thumbUrl.isNotBlank()) thumbUrl = videoMetaResult.thumbUrl
            if (videoMetaResult.durationSec > 0L) durationSec = videoMetaResult.durationSec
            if (videoMetaResult.directVideoUrl.isNotBlank()) {
                streams += VideoStreamSource(
                    id = "meta_hls",
                    label = "在线云播",
                    resolutionHeight = 1080,
                    bandwidth = 0L,
                    url = videoMetaResult.directVideoUrl,
                    isHls = videoMetaResult.directVideoUrl.contains(".m3u8", ignoreCase = true),
                    isOriginal = false,
                    headers = basePlayHeaders(cred)
                )
            }
        }

        // 2. Fetch multi-bitrate HLS m3u8 playlist (critical for low-bitrate real-time frame preview & mobile data)
        val hlsStreams = runCatching {
            rateLimiter.withPermit { fetchHlsVariants(pickCode, cred) }
        }.onFailure {
            if (it is Pan115Exception.RiskControlRequired || it is Pan115Exception.AuthExpired) throw it
        }.getOrDefault(emptyList())
        streams += hlsStreams

        // 3. Fetch original direct URL via M115-encrypted downurl (for full-bitrate BT MKV/MP4 playback)
        val originalStream = runCatching {
            rateLimiter.withPermit { fetchOriginalDownloadStream(pickCode, cred) }
        }.onFailure {
            if (it is Pan115Exception.RiskControlRequired || it is Pan115Exception.AuthExpired) throw it
        }.getOrNull()
        if (originalStream != null) {
            streams.add(0, originalStream)
        }

        val deduped = streams.distinctBy { it.url }
        if (deduped.isEmpty()) {
            throw Pan115Exception.ApiError(-1, "未能获取到该视频的播放地址（可能正在转码或无会员权限）")
        }

        val previewStream = M3u8Parser.selectPreviewStream(deduped)
        VideoPlayInfo(
            pickCode = pickCode,
            title = title.ifBlank { pickCode },
            durationSeconds = durationSec,
            thumbUrl = thumbUrl,
            streams = deduped,
            previewStream = previewStream
        )
    }

    /**
     * Fetches only the fresh original direct download stream (used for 403 auto-refresh mid-playback).
     */
    suspend fun fetchFreshOriginalStream(pickCode: String): VideoStreamSource = rateLimiter.withPermit {
        withContext(Dispatchers.IO) {
            val cred = requireCredential()
            fetchOriginalDownloadStream(pickCode, cred)
                ?: throw Pan115Exception.ApiError(-1, "刷新原画直链失败")
        }
    }

    /**
     * Lightweight preview stream resolver for list-card long-press previews:
     * 1. Prefers the lowest-bitrate 115 HLS m3u8 variant (avoids hitting downurl and minimizes bandwidth).
     * 2. Falls back to the original direct download stream for cold untranscoded BT videos.
     */
    suspend fun fetchCardPreviewStream(pickCode: String): VideoStreamSource? = withContext(Dispatchers.IO) {
        val cred = requireCredential()
        val hlsStreams = runCatching {
            rateLimiter.withPermit { fetchHlsVariants(pickCode, cred) }
        }.onFailure {
            if (it is Pan115Exception.RiskControlRequired || it is Pan115Exception.AuthExpired) throw it
        }.getOrDefault(emptyList())
        M3u8Parser.selectPreviewStream(hlsStreams)?.let { return@withContext it }

        rateLimiter.withPermit {
            fetchOriginalDownloadStream(pickCode, cred)
        }
    }

    private data class VideoMeta(
        val title: String,
        val thumbUrl: String,
        val durationSec: Long,
        val directVideoUrl: String
    )

    private fun fetchVideoMetadata(pickCode: String, cred: Pan115Credential): VideoMeta {
        val url = endpoints.videoInfoUrl.toHttpUrl().newBuilder()
            .addQueryParameter("pickcode", pickCode)
            .addQueryParameter("share_id", "0")
            .addQueryParameter("local", "1")
            .build()
        val req = authedRequestBuilder(url.toString(), cred).get().build()
        val root = executeJson(req)
        // Note: files/video may return state=false if video is untranscoded, handle risk control first
        val errCode = extractErrorCode(root)
        if (errCode == 911) {
            throw Pan115Exception.RiskControlRequired()
        }
        val title = root.str("file_name")
        val thumb = root.str("thumb_url").ifBlank { root.str("thumb") }.ifBlank { root.str("u") }
        val duration = root.lng("play_long")
        val direct = root.str("video_url")
        return VideoMeta(title = title, thumbUrl = thumb, durationSec = duration, directVideoUrl = direct)
    }

    private fun fetchHlsVariants(pickCode: String, cred: Pan115Credential): List<VideoStreamSource> {
        val safePickCode = URLEncoder.encode(pickCode.trim(), Charsets.UTF_8.name())
        val candidates = listOf(
            String.format(Locale.US, endpoints.videoM3u8PrimaryTemplate, safePickCode),
            String.format(Locale.US, endpoints.videoM3u8FallbackTemplate, safePickCode)
        )
        val playHeaders = basePlayHeaders(cred)
        for (playlistUrl in candidates) {
            val req = authedRequestBuilder(playlistUrl, cred).get().build()
            val bodyText = executeTextOrNull(req) ?: continue
            if (bodyText.trimStart().startsWith("#EXTM3U")) {
                val parsed = M3u8Parser.parseMasterPlaylist(playlistUrl, bodyText, playHeaders)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun fetchOriginalDownloadStream(pickCode: String, cred: Pan115Credential): VideoStreamSource? {
        // Primary: Chrome downurl API with M115 RSA+XOR encryption
        val chromeStream = try {
            fetchChromeDownUrl(pickCode, cred)
        } catch (e: Pan115Exception.AuthExpired) {
            throw e
        } catch (e: Pan115Exception.RiskControlRequired) {
            throw e
        } catch (_: Exception) {
            null
        }
        chromeStream?.let { return it }
        // Fallback: Android downurl API
        return try {
            fetchAndroidDownUrl(pickCode, cred)
        } catch (e: Pan115Exception.AuthExpired) {
            throw e
        } catch (e: Pan115Exception.RiskControlRequired) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchChromeDownUrl(pickCode: String, cred: Pan115Credential): VideoStreamSource? {
        val key = M115Crypto.generateKey()
        val payloadJson = buildJsonObject { put("pickcode", pickCode) }.toString()
        val encoded = M115Crypto.encode(payloadJson.toByteArray(Charsets.UTF_8), key)
        val url = endpoints.chromeDownUrl.toHttpUrl().newBuilder()
            .addQueryParameter("t", (System.currentTimeMillis() / 1000L).toString())
            .build()
        val ua = resolveDownUrlUserAgent(cred.userAgent)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", sanitizeHeaderValue(ua))
            .header("Cookie", sanitizeHeaderValue(cred.toCookieHeader()))
            .header("Referer", Pan115Constants.REFERER_115)
            .post(FormBody.Builder().add("data", encoded).build())
            .build()

        val (root, setCookies) = executeJsonWithCookies(req)
        checkBasicError(root)
        val encodedData = root.str("data")
        if (encodedData.isBlank()) return null

        val decodedBytes = M115Crypto.decode(encodedData, key)
        val decodedObj = json.parseToJsonElement(decodedBytes.toString(Charsets.UTF_8)).asObjectOrNull()
            ?: return null

        // Response is map: { "<file_id>": { "file_name": ..., "file_size": ..., "url": { "url": "..." } } }
        for ((_, value) in decodedObj) {
            val entry = value.asObjectOrNull() ?: continue
            val urlField = entry["url"]
            val directUrl = when (urlField) {
                is JsonObject -> urlField.str("url")
                is JsonPrimitive -> urlField.contentOrNull.orEmpty().takeIf { it.startsWith("http") }.orEmpty()
                else -> ""
            }
            if (directUrl.isNotBlank()) {
                val headers = buildMergedDownloadHeaders(ua, cred.toCookieHeader(), setCookies)
                return VideoStreamSource(
                    id = "original_chrome",
                    label = "原画直链",
                    resolutionHeight = 9999,
                    bandwidth = Long.MAX_VALUE,
                    url = directUrl,
                    isHls = false,
                    isOriginal = true,
                    headers = headers
                )
            }
        }
        return null
    }

    private fun fetchAndroidDownUrl(pickCode: String, cred: Pan115Credential): VideoStreamSource? {
        val key = M115Crypto.generateKey()
        val payloadJson = buildJsonObject { put("pick_code", pickCode) }.toString()
        val encoded = M115Crypto.encode(payloadJson.toByteArray(Charsets.UTF_8), key)
        val url = endpoints.androidDownUrl.toHttpUrl().newBuilder()
            .addQueryParameter("t", (System.currentTimeMillis() / 1000L).toString())
            .build()
        val ua = resolveDownUrlUserAgent(cred.userAgent)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", sanitizeHeaderValue(ua))
            .header("Cookie", sanitizeHeaderValue(cred.toCookieHeader()))
            .header("Referer", Pan115Constants.REFERER_115)
            .post(FormBody.Builder().add("data", encoded).build())
            .build()

        val (root, setCookies) = executeJsonWithCookies(req)
        checkBasicError(root)
        val encodedData = root.str("data")
        if (encodedData.isBlank()) return null

        val decodedBytes = M115Crypto.decode(encodedData, key)
        val decodedObj = json.parseToJsonElement(decodedBytes.toString(Charsets.UTF_8)).asObjectOrNull()
            ?: return null
        val directUrl = decodedObj.str("url")
        if (directUrl.isBlank()) return null

        val headers = buildMergedDownloadHeaders(ua, cred.toCookieHeader(), setCookies)
        return VideoStreamSource(
            id = "original_android",
            label = "原画直链",
            resolutionHeight = 9999,
            bandwidth = Long.MAX_VALUE,
            url = directUrl,
            isHls = false,
            isOriginal = true,
            headers = headers
        )
    }

    internal fun parseCloudItem(obj: JsonObject, fallbackParentId: String): CloudItem {
        val fid = obj.str("fid").ifBlank { obj.str("file_id") }
        val cid = obj.str("cid").ifBlank { obj.str("category_id") }
        val pid = obj.str("pid").ifBlank { obj.str("parent_id") }
        val isDir = fid.isBlank()
        val id = if (isDir) cid else fid
        val parentId = if (isDir) pid.ifBlank { fallbackParentId } else cid.ifBlank { fallbackParentId }
        val name = obj.str("n").ifBlank { obj.str("file_name") }
        val ico = obj.str("ico").lowercase(Locale.US)
        val ext = ico.ifBlank { name.substringAfterLast('.', "").lowercase(Locale.US) }
        val isVideo = !isDir && (obj.int("iv") == 1 || obj.lng("play_long") > 0L || ext in videoExtensions)
        val isImage = !isDir && !isVideo && (ext in imageExtensions)
        val updateRaw = obj.str("t").ifBlank { obj.str("te") }
        val updatedAt = parse115Timestamp(updateRaw)
        val createdAt = obj.lng("tp")
        val sizeBytes = obj.lng("s").takeIf { it > 0L } ?: obj.lng("file_size")
        val pickCode = obj.str("pc").ifBlank { obj.str("pick_code") }
        val sha1 = obj.str("sha").ifBlank { obj.str("sha1") }
        val thumb = obj.str("u")
            .ifBlank { obj.str("thumb") }
            .ifBlank { obj.str("pic") }
            .ifBlank { obj.str("mu") }

        return CloudItem(
            id = id,
            parentId = parentId,
            name = name,
            isDirectory = isDir,
            sizeBytes = sizeBytes,
            pickCode = pickCode,
            sha1 = sha1,
            thumbUrl = thumb,
            durationSeconds = obj.lng("play_long"),
            videoDefinition = obj.int("vdi"),
            isVideo = isVideo,
            isImage = isImage,
            updatedAtSeconds = updatedAt,
            createdAtSeconds = createdAt
        )
    }

    private fun parse115Timestamp(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.toLongOrNull()?.let { return it }
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            (sdf.parse(raw)?.time ?: 0L) / 1000L
        } catch (_: Exception) {
            0L
        }
    }

    private fun resolveDownUrlUserAgent(configuredUa: String): String {
        val markers = listOf("115Browser", "115disk", "115Desktop", "115wangpan", "UDown")
        return if (markers.any { configuredUa.contains(it, ignoreCase = true) }) {
            configuredUa
        } else {
            Pan115Constants.DEFAULT_USER_AGENT
        }
    }

    private fun buildMergedDownloadHeaders(
        ua: String,
        baseCookie: String,
        setCookies: List<String>
    ): Map<String, String> {
        val cookieParts = mutableListOf<String>()
        if (baseCookie.isNotBlank()) cookieParts += baseCookie
        setCookies.forEach { rawCookie ->
            val pair = rawCookie.substringBefore(';').trim()
            if (pair.isNotBlank()) cookieParts += pair
        }
        return buildMap {
            put("User-Agent", ua)
            if (cookieParts.isNotEmpty()) put("Cookie", cookieParts.joinToString("; "))
            put("Referer", Pan115Constants.REFERER_115)
        }
    }

    private fun basePlayHeaders(cred: Pan115Credential): Map<String, String> = buildMap {
        put("User-Agent", cred.userAgent.ifBlank { Pan115Constants.DEFAULT_USER_AGENT })
        val cookie = cred.toCookieHeader()
        if (cookie.isNotBlank()) put("Cookie", cookie)
        put("Referer", Pan115Constants.REFERER_115)
    }

    private fun currentUserAgent(): String =
        credentialProvider().userAgent.ifBlank { Pan115Constants.DEFAULT_USER_AGENT }

    private fun requireCredential(): Pan115Credential {
        val cred = credentialProvider()
        if (!cred.isValid()) throw Pan115Exception.AuthExpired()
        return cred
    }

    private fun sanitizeHeaderValue(value: String): String =
        value.replace(Regex("[\\r\\n\\u0000-\\u001F\\u007F]"), "").trim()

    private fun authedRequestBuilder(url: String, cred: Pan115Credential): Request.Builder =
        Request.Builder()
            .url(url)
            .header("User-Agent", sanitizeHeaderValue(cred.userAgent.ifBlank { Pan115Constants.DEFAULT_USER_AGENT }))
            .header("Cookie", sanitizeHeaderValue(cred.toCookieHeader()))
            .header("Referer", Pan115Constants.REFERER_115)

    private fun executeJson(request: Request): JsonObject = executeJsonWithCookies(request).first

    private suspend fun executeJsonCancellable(request: Request): JsonObject =
        suspendCancellableCoroutine { cont ->
            val call = okHttpClient.newCall(request)
            cont.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isCancelled) return
                    cont.resumeWithException(
                        Pan115Exception.NetworkError("网络请求失败：${e.message}", e)
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val (parsed, _) = parseJsonResponse(response)
                        if (cont.isActive) {
                            cont.resume(parsed)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) {
                            cont.resumeWithException(t)
                        }
                    }
                }
            })
        }

    private fun executeJsonWithCookies(request: Request): Pair<JsonObject, List<String>> {
        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw Pan115Exception.NetworkError("网络请求失败：${e.message}", e)
        }
        return parseJsonResponse(response)
    }

    private fun parseJsonResponse(response: Response): Pair<JsonObject, List<String>> {
        response.use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            val setCookies = resp.headers("Set-Cookie")
            if (resp.code == 401) {
                throw Pan115Exception.AuthExpired("登录凭证已失效 (HTTP 401)")
            }
            if (resp.code == 403) {
                val parsed403 = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
                if (parsed403 != null) {
                    checkBasicError(parsed403)
                }
                throw Pan115Exception.ApiError(403, "请求被拒绝或触发限流 (HTTP 403)")
            }
            if (!resp.isSuccessful) {
                throw Pan115Exception.NetworkError("服务器返回错误 (HTTP ${resp.code})")
            }
            val parsed = try {
                json.parseToJsonElement(bodyStr).jsonObject
            } catch (e: Exception) {
                throw Pan115Exception.ApiError(-1, "响应解析失败：${bodyStr.take(120)}")
            }
            return parsed to setCookies
        }
    }

    private fun executeTextOrNull(request: Request): String? {
        return try {
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun checkQrError(root: JsonObject) {
        val state = root.int("state", 0)
        if (state == 1) return
        val code = root.int("code", root.int("errno", -1))
        val msg = root.str("message").ifBlank { root.str("error").ifBlank { "二维码登录请求失败($code)" } }
        throw Pan115Exception.ApiError(code, msg)
    }

    private fun checkBasicError(root: JsonObject) {
        if (root.bool("state")) return
        val code = extractErrorCode(root)
        val msg = root.str("error").ifBlank { root.str("msg").ifBlank { root.str("message") } }
        when (code) {
            99, 990001, 40101017 -> throw Pan115Exception.AuthExpired(msg.ifBlank { "登录状态已失效" })
            911 -> throw Pan115Exception.RiskControlRequired(errorCode = code, message = msg.ifBlank { "触发 115 安全验证" })
            else -> throw Pan115Exception.ApiError(code, msg.ifBlank { "115 接口返回错误 ($code)" })
        }
    }

    private fun extractErrorCode(root: JsonObject): Int {
        val candidates = listOf(root.int("errno", 0), root.int("errNo", 0), root.int("code", 0))
        return candidates.firstOrNull { it != 0 } ?: 0
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.lng(key: String, default: Long = 0L): Long {
        val p = this[key] as? JsonPrimitive ?: return default
        return p.longOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toLong() ?: default
    }

    private fun JsonObject.int(key: String, default: Int = 0): Int {
        val p = this[key] as? JsonPrimitive ?: return default
        return p.intOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toInt() ?: default
    }

    private fun JsonObject.bool(key: String): Boolean {
        val p = this[key] as? JsonPrimitive ?: return false
        p.booleanOrNull?.let { return it }
        return p.intOrNull == 1 || p.contentOrNull.equals("true", ignoreCase = true)
    }
}
