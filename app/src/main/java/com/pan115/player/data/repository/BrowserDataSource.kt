package com.pan115.player.data.repository

import com.pan115.player.data.local.PlaybackHistoryEntity
import com.pan115.player.data.model.CloudItem
import com.pan115.player.data.model.FilePageResult
import com.pan115.player.data.model.FileSortOrder
import com.pan115.player.data.model.Pan115Credential
import com.pan115.player.data.model.UserSettings
import com.pan115.player.data.model.VideoStreamSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction over Pan115Repository used by BrowserViewModel so directory browsing,
 * recursive video listing, server search, and throttled local frame cover extraction
 * can be thoroughly unit-tested without Android framework dependencies.
 */
data class CachedFolderSnapshot(
    val items: List<CloudItem>,
    val totalCount: Int,
    val fetchedOffset: Int,
    val hasMore: Boolean,
    val sortOrder: FileSortOrder? = null,
    val sortAscending: Boolean? = null
)

interface BrowserDataSource {
    val cachedCredential: StateFlow<Pan115Credential>
    val settingsFlow: Flow<UserSettings>
    val recentHistoryFlow: Flow<List<PlaybackHistoryEntity>>

    suspend fun getCachedFolderItems(cid: String): List<CloudItem>

    suspend fun getCachedFolderSnapshot(cid: String): CachedFolderSnapshot? {
        val items = getCachedFolderItems(cid)
        if (items.isEmpty()) return null
        return CachedFolderSnapshot(
            items = items,
            totalCount = items.size,
            fetchedOffset = items.size,
            hasMore = false
        )
    }

    suspend fun fetchFolderPage(
        cid: String,
        offset: Int = 0,
        limit: Int = 100,
        order: FileSortOrder = FileSortOrder.USER_PTIME,
        asc: Boolean = false
    ): FilePageResult

    suspend fun fetchRecursiveVideoPage(
        cid: String,
        offset: Int = 0,
        limit: Int = 100,
        order: FileSortOrder = FileSortOrder.USER_PTIME,
        asc: Boolean = false
    ): FilePageResult

    suspend fun searchCloudItems(
        cid: String,
        query: String,
        offset: Int = 0,
        limit: Int = 100,
        order: FileSortOrder = FileSortOrder.USER_PTIME,
        asc: Boolean = false,
        videosOnly: Boolean = false
    ): FilePageResult

    suspend fun generateVideoCover(item: CloudItem): String?

    fun getLocalCoverPath(cacheKey: String): String?

    fun getCachedPreviewFrames(cacheKey: String): List<String> = emptyList()

    suspend fun resolveCardPreviewStream(pickCode: String): VideoStreamSource? = null

    suspend fun resolveOriginalPreviewStream(pickCode: String): VideoStreamSource? = null

    suspend fun extractCardPreviewFrames(
        item: CloudItem,
        stream: VideoStreamSource,
        onFrameReady: (List<String>) -> Unit = {}
    ): List<String> = emptyList()

    suspend fun refreshItemsLocalState(items: List<CloudItem>): List<CloudItem> =
        items.map { item ->
            if (item.isDirectory) item
            else item.copy(localCoverPath = getLocalCoverPath(item.coverCacheKey))
        }

    fun getCoverCacheStats(): Pair<Int, Long>

    fun clearCoverCache()

    suspend fun deletePlaybackHistory(pickCode: String)

    suspend fun clearPlaybackHistory() = Unit

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings)

    suspend fun logout()
}
