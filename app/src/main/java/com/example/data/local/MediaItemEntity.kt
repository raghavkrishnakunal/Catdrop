package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.UploadStatus

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val mimeType: String,
    val mediaType: String,
    val sizeBytes: Long,
    val localFilePath: String?,
    val thumbnailPath: String?,
    val sourceUri: String?,
    val remoteUrl: String?,
    val status: String,
    val errorMessage: String?,
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val uploadedAt: Long? = null
) {
    fun toDomain(progress: Float = 0f): MediaItem {
        val parsedType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.IMAGE)
        val parsedStatus = runCatching { UploadStatus.valueOf(status) }.getOrDefault(UploadStatus.QUEUED)
        return MediaItem(
            id = id,
            fileName = fileName,
            mimeType = mimeType,
            mediaType = parsedType,
            sizeBytes = sizeBytes,
            localFilePath = localFilePath,
            thumbnailPath = thumbnailPath,
            sourceUri = sourceUri,
            remoteUrl = remoteUrl,
            status = parsedStatus,
            errorMessage = errorMessage,
            retryCount = retryCount,
            createdAt = createdAt,
            uploadedAt = uploadedAt,
            progress = when (parsedStatus) {
                UploadStatus.UPLOADED -> 1f
                UploadStatus.UPLOADING, UploadStatus.CONVERTING -> progress
                else -> 0f
            }
        )
    }
}
