package com.example.data

import com.example.data.local.MediaItemDao
import com.example.data.local.MediaItemEntity
import com.example.data.model.UploadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class MediaRepository(
    private val dao: MediaItemDao
) {
    val allEntities: Flow<List<MediaItemEntity>> = dao.observeAll()

    suspend fun insertAll(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        dao.insertAll(items)
    }

    suspend fun getById(id: String): MediaItemEntity? = dao.getById(id)

    suspend fun getQueuedItems(): List<MediaItemEntity> = dao.getQueuedItems()

    suspend fun resetInFlightToQueued() = dao.resetInFlightToQueued()

    suspend fun updateStatus(
        id: String,
        status: UploadStatus,
        errorMessage: String? = null,
        retryCount: Int = 0
    ) {
        dao.updateStatus(id, status.name, errorMessage, retryCount)
    }

    suspend fun markUploaded(
        id: String,
        remoteUrl: String,
        uploadedAt: Long,
        sizeBytes: Long,
        fileName: String,
        mimeType: String,
        deleteStagedFile: Boolean = true
    ) {
        val existing = dao.getById(id)
        if (deleteStagedFile && existing?.localFilePath != null) {
            withContext(Dispatchers.IO) {
                runCatching { File(existing.localFilePath).delete() }
            }
        }
        dao.markUploaded(
            id = id,
            remoteUrl = remoteUrl,
            uploadedAt = uploadedAt,
            localFilePath = if (deleteStagedFile) null else existing?.localFilePath,
            sizeBytes = sizeBytes,
            fileName = fileName,
            mimeType = mimeType
        )
    }

    suspend fun retryAllFailed() = dao.retryAllFailed()

    suspend fun retryItem(id: String) = dao.retryItem(id)

    suspend fun deleteItem(id: String) {
        val item = dao.getById(id)
        dao.deleteById(id)
        if (item != null) cleanupFiles(listOf(item))
    }

    suspend fun deleteItems(ids: List<String>) {
        if (ids.isEmpty()) return
        val items = dao.getByIds(ids)
        dao.deleteByIds(ids)
        cleanupFiles(items)
    }

    suspend fun clearAll() {
        val items = dao.getAllSnapshot()
        dao.clearAll()
        cleanupFiles(items)
    }

    private suspend fun cleanupFiles(items: List<MediaItemEntity>) = withContext(Dispatchers.IO) {
        items.forEach { entity ->
            entity.localFilePath?.let { path -> runCatching { File(path).delete() } }
            entity.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
    }
}
