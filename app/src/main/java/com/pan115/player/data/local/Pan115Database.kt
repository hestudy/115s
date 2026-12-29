package com.pan115.player.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.pan115.player.data.model.CloudItem
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_cloud_items")
data class CachedCloudItemEntity(
    @PrimaryKey val id: String,
    val parentId: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val pickCode: String,
    val sha1: String,
    val thumbUrl: String,
    val durationSeconds: Long,
    val videoDefinition: Int,
    val isVideo: Boolean,
    val isImage: Boolean,
    val updatedAtSeconds: Long,
    val createdAtSeconds: Long,
    val fetchedAtMs: Long
) {
    fun toDomain(
        localCoverPath: String? = null,
        history: PlaybackHistoryEntity? = null
    ): CloudItem = CloudItem(
        id = id,
        parentId = parentId,
        name = name,
        isDirectory = isDirectory,
        sizeBytes = sizeBytes,
        pickCode = pickCode,
        sha1 = sha1,
        thumbUrl = thumbUrl,
        localCoverPath = localCoverPath,
        durationSeconds = durationSeconds,
        videoDefinition = videoDefinition,
        isVideo = isVideo,
        isImage = isImage,
        updatedAtSeconds = updatedAtSeconds,
        createdAtSeconds = createdAtSeconds,
        lastPlayedPositionMs = history?.positionMs ?: 0L,
        lastPlayedDurationMs = history?.durationMs ?: 0L
    )

    companion object {
        fun fromDomain(item: CloudItem, fetchedAtMs: Long) = CachedCloudItemEntity(
            id = item.id,
            parentId = item.parentId,
            name = item.name,
            isDirectory = item.isDirectory,
            sizeBytes = item.sizeBytes,
            pickCode = item.pickCode,
            sha1 = item.sha1,
            thumbUrl = item.thumbUrl,
            durationSeconds = item.durationSeconds,
            videoDefinition = item.videoDefinition,
            isVideo = item.isVideo,
            isImage = item.isImage,
            updatedAtSeconds = item.updatedAtSeconds,
            createdAtSeconds = item.createdAtSeconds,
            fetchedAtMs = fetchedAtMs
        )
    }
}

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
    @PrimaryKey val pickCode: String,
    val fileId: String,
    val parentId: String,
    val title: String,
    val sizeBytes: Long,
    val sha1: String,
    val positionMs: Long,
    val durationMs: Long,
    val preferredQualityId: String = "",
    val localCoverPath: String = "",
    val lastPlayedAtMs: Long
)

@Dao
interface CloudItemDao {
    @Query("SELECT * FROM cached_cloud_items WHERE parentId = :parentId")
    suspend fun getByParent(parentId: String): List<CachedCloudItemEntity>

    @Query("DELETE FROM cached_cloud_items WHERE parentId = :parentId")
    suspend fun deleteByParent(parentId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedCloudItemEntity>)

    @Query("DELETE FROM cached_cloud_items")
    suspend fun clearAll()
}

@Dao
interface PlaybackHistoryDao {
    @Query("SELECT * FROM playback_history ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history")
    suspend fun getAll(): List<PlaybackHistoryEntity>

    @Query("SELECT * FROM playback_history WHERE pickCode = :pickCode LIMIT 1")
    suspend fun getByPickCode(pickCode: String): PlaybackHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE pickCode = :pickCode")
    suspend fun delete(pickCode: String)

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()
}

@Entity(tableName = "cached_folder_meta")
data class CachedFolderMetaEntity(
    @PrimaryKey val cid: String,
    val totalCount: Int,
    val fetchedOffset: Int,
    val hasMore: Boolean,
    val sortOrder: String,
    val sortAscending: Boolean,
    val updatedAtMs: Long
)

@Dao
interface FolderMetaDao {
    @Query("SELECT * FROM cached_folder_meta WHERE cid = :cid LIMIT 1")
    suspend fun getByCid(cid: String): CachedFolderMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: CachedFolderMetaEntity)

    @Query("DELETE FROM cached_folder_meta WHERE cid = :cid")
    suspend fun deleteByCid(cid: String)

    @Query("DELETE FROM cached_folder_meta")
    suspend fun clearAll()
}

@Database(
    entities = [CachedCloudItemEntity::class, PlaybackHistoryEntity::class, CachedFolderMetaEntity::class],
    version = 2,
    exportSchema = false
)
abstract class Pan115Database : RoomDatabase() {
    abstract fun cloudItemDao(): CloudItemDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun folderMetaDao(): FolderMetaDao

    companion object {
        fun create(context: Context): Pan115Database =
            Room.databaseBuilder(
                context.applicationContext,
                Pan115Database::class.java,
                "pan115_player.db"
            ).fallbackToDestructiveMigration().build()
    }
}
