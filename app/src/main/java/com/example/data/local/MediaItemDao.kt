package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_items ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE status = 'QUEUED' ORDER BY createdAt ASC")
    suspend fun getQueuedItems(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MediaItemEntity>

    @Query("SELECT * FROM media_items")
    suspend fun getAllSnapshot(): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MediaItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MediaItemEntity>)

    @Query(
        "UPDATE media_items SET status = 'QUEUED', errorMessage = NULL " +
            "WHERE status IN ('UPLOADING', 'CONVERTING')"
    )
    suspend fun resetInFlightToQueued()

    @Query(
        "UPDATE media_items SET status = :status, errorMessage = :errorMessage, retryCount = :retryCount " +
            "WHERE id = :id"
    )
    suspend fun updateStatus(id: String, status: String, errorMessage: String?, retryCount: Int)

    @Query(
        "UPDATE media_items SET status = 'UPLOADED', remoteUrl = :remoteUrl, uploadedAt = :uploadedAt, " +
            "localFilePath = :localFilePath, sizeBytes = :sizeBytes, fileName = :fileName, " +
            "mimeType = :mimeType, errorMessage = NULL WHERE id = :id"
    )
    suspend fun markUploaded(
        id: String,
        remoteUrl: String,
        uploadedAt: Long,
        localFilePath: String?,
        sizeBytes: Long,
        fileName: String,
        mimeType: String
    )

    @Query(
        "UPDATE media_items SET status = 'QUEUED', errorMessage = NULL, retryCount = 0 " +
            "WHERE status = 'FAILED'"
    )
    suspend fun retryAllFailed()

    @Query(
        "UPDATE media_items SET status = 'QUEUED', errorMessage = NULL, retryCount = 0 " +
            "WHERE id = :id AND status = 'FAILED'"
    )
    suspend fun retryItem(id: String)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM media_items")
    suspend fun clearAll()
}
