package com.pan115.player.data.repository

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.pan115.player.data.local.CachedCloudItemEntity
import com.pan115.player.data.local.CachedFolderMetaEntity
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
import com.pan115.player.data.model.Pan115Exception
import com.pan115.player.data.model.PendingQrSession
import com.pan115.player.data.model.QrCodeSession
import com.pan115.player.data.model.QrCodeStatus
import com.pan115.player.data.model.SessionMaintenanceMeta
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
) : BrowserDataSource, LoginDataSource {
    override val cachedCredential: StateFlow<Pan115Credential> = sessionStore.cachedCredential
    val credentialFlow: Flow<Pan115Credential> = sessionStore.credentialFlow
    override val settingsFlow: Flow<UserSettings> = sessionStore.settingsFlow
    override val recentHistoryFlow: Flow<List<PlaybackHistoryEntity>> = database.playbackHistoryDao().observeRecent(60)

    private val sessionKeeper = SessionKeeper(
        store = object : SessionKeeperStore {
            override fun currentCredential(): Pan115Credential = sessionStore.currentCredential()
            override suspend fun loadMaintenanceMeta(): SessionMaintenanceMeta = sessionStore.loadMaintenanceMeta()
            override suspend fun updateMaintenanceMeta(transform: (SessionMaintenanceMeta) -> SessionMaintenanceMeta) {
                sessionStore.updateMaintenanceMeta(transform)
            }
            override suspend fun saveRenewedCredential(credential: Pan115Credential, issuedAtMs: Long) {
                sessionStore.saveCredential(credential, issuedAtMs = issuedAtMs)
            }
        },
        api = object : SessionKeeperApi {
            override suspend fun checkSessionValid(): Boolean = api.checkSessionValid()
            override suspend fun selfRenewCredential(currentCred: Pan115Credential): Pan115Credential =
                api.selfRenewCredential(currentCred)
        }
    )

    suspend fun hydrateSession(): Pan115Credential = sessionStore.hydrate()

    suspend fun maintainSessionIfDue(): SessionKeeper.MaintenanceOutcome = sessionKeeper.maintainIfDue()

    fun currentCredential(): Pan115Credential = sessionStore.currentCredential()

    override suspend fun loadPendingQrSession(): PendingQrSession? = sessionStore.loadPendingQrSession()

    override suspend fun savePendingQrSession(session: PendingQrSession) {
        sessionStore.savePendingQrSession(session)
    }

    override suspend fun updatePendingQrLoginApp(app: LoginApp) {
        sessionStore.updatePendingQrLoginApp(app.apiValue)
    }

    override suspend fun clearPendingQrSession() {
        sessionStore.clearPendingQrSession()
    }

    override suspend fun startQrLogin(): QrCodeSession = api.startQrLogin()

    override suspend fun pollQrStatus(session: QrCodeSession): QrCodeStatus = api.pollQrStatus(session)

    override suspend fun completeQrLogin(session: QrCodeSession, app: LoginApp): Pan115Credential {
        val cred = api.finishQrLogin(session, app)
        val issuedAt = System.currentTimeMillis()
        sessionStore.saveCredential(cred, issuedAtMs = issuedAt)
        sessionStore.clearPendingQrSession()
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

    override suspend fun saveWebViewCredential(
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
        // Validate cookies before committing so stale expired WebView cookies never cause
        // a Browser -> AuthExpired -> Login bounce loop.
        val profile = try {
            api.validateWebViewCredential(cred)
        } catch (e: Pan115Exception.AuthExpired) {
            clearWebViewCookies()
            throw e
        } catch (_: Exception) {
            null
        }
        val finalCred = if (profile != null) {
            cred.copy(
                userName = profile.userName,
                isVip = profile.isVip,
                avatarUrl = profile.avatarUrl
            )
        } else {
            cred
        }
        sessionStore.saveCredential(finalCred, issuedAtMs = System.currentTimeMillis())
        sessionStore.clearPendingQrSession()
        return finalCred
    }

    suspend fun checkSessionValid(): Boolean = api.checkSessionValid()

    override suspend fun logout() {
        sessionStore.clearCredential()
        sessionStore.clearPendingQrSession()
        database.cloudItemDao().clearAll()
        database.folderMetaDao().clearAll()
        database.playbackHistoryDao().clearAll()
        coverCache.clearCache()
        clearWebViewCookies()
    }

    suspend fun clearExpiredSession() {
        sessionStore.clearCredential()
        sessionStore.clearPendingQrSession()
        clearWebViewCookies()
    }

    override fun clearWebViewCookies() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
    }

    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        sessionStore.updateSettings(transform)
    }

    override suspend fun getCachedFolderItems(cid: String): List<CloudItem> {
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

    override suspend fun getCachedFolderSnapshot(cid: String): CachedFolderSnapshot? {
        val items = getCachedFolderItems(cid)
        if (items.isEmpty()) return null
        val meta = database.folderMetaDao().getByCid(cid)
        return if (meta != null) {
            CachedFolderSnapshot(
                items = items,
                totalCount = meta.totalCount.coerceAtLeast(items.size),
                fetchedOffset = meta.fetchedOffset.coerceAtLeast(items.size),
                hasMore = meta.hasMore,
                sortOrder = FileSortOrder.entries.firstOrNull { it.apiValue == meta.sortOrder },
                sortAscending = meta.sortAscending
            )
        } else {
            CachedFolderSnapshot(
                items = items,
                totalCount = items.size,
                fetchedOffset = items.size,
                hasMore = false
            )
        }
    }

    override suspend fun fetchFolderPage(
        cid: String,
        offset: Int,
        limit: Int,
        order: FileSortOrder,
        asc: Boolean
    ): FilePageResult {
        val page = api.listFiles(cid = cid, offset = offset, limit = limit, order = order, asc = asc)
        val now = System.currentTimeMillis()
        if (offset == 0) {
            database.cloudItemDao().deleteByParent(cid)
        }
        database.cloudItemDao().upsertAll(
            page.items.map { CachedCloudItemEntity.fromDomain(it, now) }
        )
        database.folderMetaDao().upsert(
            CachedFolderMetaEntity(
                cid = cid,
                totalCount = page.totalCount,
                fetchedOffset = offset + page.items.size,
                hasMore = page.hasMore,
                sortOrder = order.apiValue,
                sortAscending = asc,
                updatedAtMs = now
            )
        )

        return page.copy(items = enrichWithLocalState(page.items))
    }

    /**
     * Fetches videos recursively across [cid] and all nested subdirectories using 115's native
     * show_dir=0 & type=4 query. Intentionally bypasses Room directory cache so nested results
     * never overwrite or corrupt normal folder structure.
     */
    override suspend fun fetchRecursiveVideoPage(
        cid: String,
        offset: Int,
        limit: Int,
        order: FileSortOrder,
        asc: Boolean
    ): FilePageResult {
        val page = api.listFiles(
            cid = cid,
            offset = offset,
            limit = limit,
            order = order,
            asc = asc,
            showDir = false,
            fileType = 4
        )
        return page.copy(items = enrichWithLocalState(page.items))
    }

    /**
     * Searches files/videos recursively under [cid] via 115's server-side search endpoint.
     * Results stay in memory and do not pollute Room folder caches.
     */
    override suspend fun searchCloudItems(
        cid: String,
        query: String,
        offset: Int,
        limit: Int,
        order: FileSortOrder,
        asc: Boolean,
        videosOnly: Boolean
    ): FilePageResult {
        val page = api.searchFiles(
            cid = cid,
            query = query,
            offset = offset,
            limit = limit,
            order = order,
            asc = asc,
            fileType = if (videosOnly) 4 else null
        )
        return page.copy(items = enrichWithLocalState(page.items))
    }

    override suspend fun refreshItemsLocalState(items: List<CloudItem>): List<CloudItem> =
        enrichWithLocalState(items)

    private suspend fun enrichWithLocalState(items: List<CloudItem>): List<CloudItem> {
        if (items.isEmpty()) return emptyList()
        val historyMap = database.playbackHistoryDao().getAll().associateBy { it.pickCode }
        return items.map { item ->
            if (item.isDirectory) return@map item
            val localCover = coverCache.getCachedCoverFile(item.coverCacheKey)?.absolutePath
            val hist = historyMap[item.pickCode]
            item.copy(
                localCoverPath = localCover,
                lastPlayedPositionMs = hist?.positionMs ?: 0L,
                lastPlayedDurationMs = hist?.durationMs ?: 0L
            )
        }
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

    override fun getLocalCoverPath(cacheKey: String): String? =
        coverCache.getCachedCoverFile(cacheKey)?.absolutePath

    override fun getCachedPreviewFrames(cacheKey: String): List<String> =
        coverCache.getCachedPreviewFrames(cacheKey).map { it.absolutePath }

    override suspend fun resolveCardPreviewStream(pickCode: String): VideoStreamSource? {
        if (pickCode.isBlank()) return null
        return api.fetchCardPreviewStream(pickCode)
    }

    override suspend fun resolveOriginalPreviewStream(pickCode: String): VideoStreamSource? {
        if (pickCode.isBlank()) return null
        return try {
            api.fetchFreshOriginalStream(pickCode)
        } catch (e: com.pan115.player.data.model.Pan115Exception.RiskControlRequired) {
            throw e
        } catch (e: com.pan115.player.data.model.Pan115Exception.AuthExpired) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Extracts up to 5 evenly-spaced preview keyframes over HTTP Range for untranscoded BT videos,
     * streaming cached local file paths via [onFrameReady] as each frame completes so playback
     * starts immediately on frame 1 and subsequent long-presses hit disk in 0ms.
     */
    override suspend fun extractCardPreviewFrames(
        item: CloudItem,
        stream: VideoStreamSource,
        onFrameReady: (List<String>) -> Unit
    ): List<String> = withContext(Dispatchers.IO) {
        val existing = coverCache.getCachedPreviewFrames(item.coverCacheKey).map { it.absolutePath }
        if (existing.size >= 3) {
            onFrameReady(existing)
            return@withContext existing
        }

        val retriever = MediaMetadataRetriever()
        val collected = mutableListOf<String>()
        var savedCoverFromPreview = coverCache.getCachedCoverFile(item.coverCacheKey) != null
        try {
            retriever.setDataSource(stream.url, stream.headers)
            val metaDurationSec = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.div(1000L)
                ?: 0L
            val totalSec = maxOf(item.durationSeconds, metaDurationSec)
            val sampleSeconds = computePreviewSampleSeconds(totalSec)

            for ((idx, sec) in sampleSeconds.withIndex()) {
                currentCoroutineContext().ensureActive()
                val raw = try {
                    retriever.getFrameAtTime(sec * 1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                    null
                } ?: continue

                val scaled = scaleCoverBitmap(raw, 360)
                if (scaled !== raw) raw.recycle()
                try {
                    val savedFile = coverCache.savePreviewFrame(item.coverCacheKey, idx, scaled)
                    if (savedFile != null) {
                        collected += savedFile.absolutePath
                        if (!savedCoverFromPreview && !isDarkFrame(scaled)) {
                            coverCache.saveBitmapCover(item.coverCacheKey, scaled)
                            savedCoverFromPreview = true
                        }
                        onFrameReady(collected.toList())
                    }
                } finally {
                    if (!scaled.isRecycled) scaled.recycle()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        collected.toList()
    }

    private fun computePreviewSampleSeconds(totalSec: Long): List<Long> {
        if (totalSec <= 0L) {
            return listOf(12L, 45L, 120L, 240L, 420L)
        }
        if (totalSec < 20L) {
            return listOf(1L, totalSec / 3L, (totalSec * 2L) / 3L, (totalSec - 1L).coerceAtLeast(1L)).distinct()
        }
        val fractions = listOf(0.12, 0.29, 0.47, 0.65, 0.82)
        return fractions.map { f -> (totalSec * f).toLong().coerceIn(2L, (totalSec - 2L).coerceAtLeast(2L)) }.distinct()
    }

    /**
     * Generates and permanently caches a real local cover for a 115 video strictly by extracting
     * a video keyframe (never downloading 115's placeholder/unusable cloud thumb_url):
     * 1. Checks local cache first (instant offline hit).
     * 2. Uses rate-limited original downurl + MediaMetadataRetriever (HTTP Range keyframe read)
     *    at ~10% into the video (avoiding 00:00 black intros) without downloading the full file.
     */
    override suspend fun generateVideoCover(item: CloudItem): String? {
        getLocalCoverPath(item.coverCacheKey)?.let { return it }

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

    override suspend fun deletePlaybackHistory(pickCode: String) {
        database.playbackHistoryDao().delete(pickCode)
    }

    override suspend fun clearPlaybackHistory() {
        database.playbackHistoryDao().clearAll()
    }

    override fun getCoverCacheStats(): Pair<Int, Long> = coverCache.getCacheStats()

    override fun clearCoverCache() {
        coverCache.clearCache()
    }
}
