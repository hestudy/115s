package com.pan115.player.data.repository

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pan115.player.data.local.CachedCloudItemEntity
import com.pan115.player.data.local.CoverCacheManager
import com.pan115.player.data.local.Pan115Database
import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.local.SessionStore
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FilePageResult
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.LoginApp
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.model.QrCodeStatus
import com.pan115.player.data.model.UserSettings
import com.pan115.player.data.model.VideoPlayInfo
import com.pan115.player.data.model.VideoStreamSource
import com.pan115.player.data.remote.Pan115ApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class Pan115Repository(
    private val api: Pan115ApiClient,
    private val sessionStore: SessionStore,
    private val database: Pan115Database,
    private val coverCache: CoverCacheManager
) {
    val cachedCredential: StateFlow<Pan115Credential> = sessionStore.cachedCredential
    val credentialFlow: Flow<Pan115Credential> = sessionStore.credentialFlow
    val settingsFlow: Flow<UserSettings> = sessionStore.settingsFlow
    val recentHistoryFlow: Flow<List<PlaybackHistoryEntity>> = database.playbackHistoryDao().observeRecent(60)

    suspend fun hydrateSession(): Pan115Credential = sessionStore.hydrate()

    fun currentCredential(): Pan115Credential = sessionStore.currentCredential()

    suspend fun startQrLogin(): QrCodeSession = api.startQrLogin()

    suspend fun pollQrStatus(session: QrCodeSession): QrCodeStatus = api.pollQrStatus(session)

    suspend fun completeQrLogin(session: QrCodeSession, app: LoginApp): Pan115Credential {
        val cred = api.finishQrLogin(session, app)
        sessionStore.saveCredential(cred)
        // Best-effort refresh user profile
        runCatching { api.fetchUserProfile() }.getOrNull()?.let { profile ->
            val updated = cred.copy(
                userName = profile.userName.ifBlank { cred.userName },
                isVip = profile.isVip || cred.isVip,
                avatarUrl = profile.avatarUrl.ifBlank { cred.avatarUrl }
            )
            sessionStore.saveCredential(updated)
            return updated
        }
        return cred
    }

    suspend fun saveWebViewCredential(
        uid: String,
        cid: String,
        seid: String,
        kid: String,
        userAgent: String
    ): Pan115Credential {
        val cred = Pan115Credential(
            uid = uid,
            cid = cid,
            seid = seid,
            kid = kid,
            userAgent = userAgent.ifBlank { Pan115Constants.DEFAULT_USER_AGENT },
            loginApp = LoginApp.WEB.apiValue
        )
        sessionStore.saveCredential(cred)
        val profile = runCatching { api.fetchUserProfile() }.getOrNull()
        val finalCred = if (profile != null) {
            cred.copy(
                userName = profile.userName,
                isVip = profile.isVip,
                avatarUrl = profile.avatarUrl
            )
        } else {
            cred
        }
        sessionStore.saveCredential(finalCred)
        return finalCred
    }

    suspend fun checkSessionValid(): Boolean = api.checkSessionValid()

    suspend fun logout() {
        sessionStore.clearCredential()
        database.cloudItemDao().clearAll()
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        sessionStore.updateSettings(transform)
    }

    suspend fun getCachedFolderItems(cid: String): List<CloudItem> {
        val entities = database.cloudItemDao().getByParent(cid)
        if (entities.isEmpty()) return emptyList()
        val historyMap = database.playbackHistoryDao().getAll().associateBy { it.pickCode }
        return entities.map { entity ->
            val key = entity.sha1.ifBlank { entity.pickCode.ifBlank { entity.id } }
            val localCover = coverCache.getCachedCoverFile(key)?.absolutePath
            entity.toDomain(
                localCoverPath = localCover,
                history = historyMap[entity.pickCode]
            )
        }
    }

    suspend fun fetchFolderPage(
        cid: String,
        offset: Int = 0,
        limit: Int = 100,
        order: FileSortOrder = FileSortOrder.USER_PTIME,
        asc: Boolean = false
    ): FilePageResult {
        val page = api.listFiles(cid = cid, offset = offset, limit = limit, order = order, asc = asc)
        val now = System.currentTimeMillis()
        if (offset == 0) {
            database.cloudItemDao().deleteByParent(cid)
        }
        database.cloudItemDao().upsertAll(
            page.items.map { CachedCloudItemEntity.fromDomain(it, now) }
        )

        val historyMap = database.playbackHistoryDao().getAll().associateBy { it.pickCode }
        val enriched = page.items.map { item ->
            val localCover = coverCache.getCachedCoverFile(item.coverCacheKey)?.absolutePath
            val hist = historyMap[item.pickCode]
            item.copy(
                localCoverPath = localCover,
                lastPlayedPositionMs = hist?.positionMs ?: 0L,
                lastPlayedDurationMs = hist?.durationMs ?: 0L
            )
        }
        return page.copy(items = enriched)
    }

    /**
     * Permanently caches a video's thumbnail URL on local disk keyed by sha1/pickcode.
     */
    suspend fun cacheCoverFromUrl(cacheKey: String, url: String): String? {
        if (url.isBlank()) return null
        val cred = currentCredential()
        val headers = buildMap {
            put("User-Agent", cred.userAgent.ifBlank { Pan115Constants.DEFAULT_USER_AGENT })
            val cookie = cred.toCookieHeader()
            if (cookie.isNotBlank()) put("Cookie", cookie)
            put("Referer", Pan115Constants.REFERER_115)
        }
        return coverCache.downloadAndCache(cacheKey, url, headers)?.absolutePath
    }

    /**
     * Saves a captured frame bitmap as the permanent local cover for a video that lacked cloud thumbnails.
     */
    suspend fun saveCapturedCover(cacheKey: String, bitmap: Bitmap): String? {
        return coverCache.saveBitmapCover(cacheKey, bitmap)?.absolutePath
    }

    fun getLocalCoverPath(cacheKey: String): String? =
        coverCache.getCachedCoverFile(cacheKey)?.absolutePath

    /**
     * Generates and permanently caches a real cover for a 115 video that lacks cloud thumbnails:
     * 1. Checks local cache first (instant offline hit).
     * 2. Tries remote thumbUrl if provided.
     * 3. Uses rate-limited original downurl + MediaMetadataRetriever (HTTP Range keyframe read)
     *    at ~10% into the video (avoiding 00:00 black intros) without downloading the full file.
     */
    suspend fun generateVideoCover(item: CloudItem): String? {
        getLocalCoverPath(item.coverCacheKey)?.let { return it }

        if (item.thumbUrl.isNotBlank()) {
            cacheCoverFromUrl(item.coverCacheKey, item.thumbUrl)?.let { return it }
        }

        if (item.pickCode.isBlank()) return null

        val originalStream = try {
            api.fetchFreshOriginalStream(item.pickCode)
        } catch (e: com.pan115.player.data.model.Pan115Exception.RiskControlRequired) {
            throw e
        } catch (e: com.pan115.player.data.model.Pan115Exception.AuthExpired) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null

        return withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(originalStream.url, originalStream.headers)
                val targetSec = when {
                    item.durationSeconds >= 600L -> (item.durationSeconds / 10L).coerceIn(30L, 180L)
                    item.durationSeconds >= 30L -> item.durationSeconds / 5L
                    else -> 5L
                }
                val candidateTimesUs = listOf(targetSec * 1_000_000L, (targetSec + 30L) * 1_000_000L, 5_000_000L)
                var chosen: Bitmap? = null
                for (timeUs in candidateTimesUs) {
                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        if (!isDarkFrame(frame)) {
                            chosen = frame
                            break
                        } else if (chosen == null) {
                            chosen = frame
                        } else {
                            frame.recycle()
                        }
                    }
                }
                val finalFrame = chosen ?: return@withContext null
                val scaled = scaleCoverBitmap(finalFrame, 480)
                if (scaled !== finalFrame) finalFrame.recycle()
                val savedPath = coverCache.saveBitmapCover(item.coverCacheKey, scaled)?.absolutePath
                scaled.recycle()
                savedPath
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun isDarkFrame(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return true
        var bright = 0
        for (xi in 1..5) {
            for (yi in 1..5) {
                val px = bitmap.getPixel((w * xi) / 6, (h * yi) / 6)
                val luma = (((px shr 16) and 0xff) * 299 + ((px shr 8) and 0xff) * 587 + (px and 0xff) * 114) / 1000
                if (luma > 24) bright++
            }
        }
        return bright < 4
    }

    private fun scaleCoverBitmap(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val height = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, height, true)
    }

    suspend fun getVideoPlayInfo(
        pickCode: String,
        fallbackTitle: String = "",
        fallbackThumb: String = "",
        fallbackDurationSec: Long = 0L
    ): VideoPlayInfo = api.getVideoPlayInfo(pickCode, fallbackTitle, fallbackThumb, fallbackDurationSec)

    suspend fun refreshOriginalStream(pickCode: String): VideoStreamSource =
        api.fetchFreshOriginalStream(pickCode)

    suspend fun getPlaybackHistory(pickCode: String): PlaybackHistoryEntity? =
        database.playbackHistoryDao().getByPickCode(pickCode)

    suspend fun savePlaybackProgress(
        pickCode: String,
        fileId: String,
        parentId: String,
        title: String,
        sizeBytes: Long,
        sha1: String,
        positionMs: Long,
        durationMs: Long,
        preferredQualityId: String = "",
        localCoverPath: String = ""
    ) {
        val existing = database.playbackHistoryDao().getByPickCode(pickCode)
        val entry = PlaybackHistoryEntity(
            pickCode = pickCode,
            fileId = fileId.ifBlank { existing?.fileId.orEmpty() },
            parentId = parentId.ifBlank { existing?.parentId.orEmpty() },
            title = title.ifBlank { existing?.title.orEmpty() },
            sizeBytes = if (sizeBytes > 0L) sizeBytes else existing?.sizeBytes ?: 0L,
            sha1 = sha1.ifBlank { existing?.sha1.orEmpty() },
            positionMs = positionMs,
            durationMs = if (durationMs > 0L) durationMs else existing?.durationMs ?: 0L,
            preferredQualityId = preferredQualityId.ifBlank { existing?.preferredQualityId.orEmpty() },
            localCoverPath = localCoverPath.ifBlank { existing?.localCoverPath.orEmpty() },
            lastPlayedAtMs = System.currentTimeMillis()
        )
        database.playbackHistoryDao().upsert(entry)
    }

    suspend fun deletePlaybackHistory(pickCode: String) {
        database.playbackHistoryDao().delete(pickCode)
    }

    fun getCoverCacheStats(): Pair<Int, Long> = coverCache.getCacheStats()

    fun clearCoverCache() {
        coverCache.clearCache()
    }
}
