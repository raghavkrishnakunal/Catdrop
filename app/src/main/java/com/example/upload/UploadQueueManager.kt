package com.example.upload

import com.example.data.MediaRepository
import com.example.data.local.MediaItemEntity
import com.example.data.local.SettingsRepository
import com.example.data.model.AppSettings
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.QueueCounters
import com.example.data.model.UploadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class UploadQueueManager(
    private val mediaRepository: MediaRepository,
    private val settingsRepository: SettingsRepository,
    private val mediaConverter: MediaConverter,
    private val uploader: FileUploader,
    private val scope: CoroutineScope
) {
    private val scheduleMutex = Mutex()
    private val activeJobIds = mutableSetOf<String>()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _progressMap = MutableStateFlow<Map<String, Float>>(emptyMap())

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    val items: StateFlow<List<MediaItem>> = combine(
        mediaRepository.allEntities,
        _progressMap
    ) { entities, progressMap ->
        entities.map { entity ->
            entity.toDomain(progress = progressMap[entity.id] ?: 0f)
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val counters: StateFlow<QueueCounters> = items.map { list ->
        var uploaded = 0
        var queued = 0
        var failed = 0
        var active = 0
        for (item in list) {
            when (item.status) {
                UploadStatus.UPLOADED -> uploaded++
                UploadStatus.QUEUED -> queued++
                UploadStatus.CONVERTING, UploadStatus.UPLOADING -> active++
                UploadStatus.FAILED -> failed++
            }
        }
        QueueCounters(
            uploaded = uploaded,
            queued = queued + active,
            failed = failed,
            active = active,
            total = list.size
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = QueueCounters()
    )

    init {
        scope.launch(Dispatchers.IO) {
            mediaRepository.resetInFlightToQueued()
            val initialSettings = settingsRepository.settingsFlow.first()
            val hasQueued = mediaRepository.getQueuedItems().isNotEmpty()
            if (hasQueued && !initialSettings.autoStart) {
                _isPaused.value = true
            } else if (hasQueued) {
                schedulePending()
            }
        }
    }

    suspend fun enqueue(entities: List<MediaItemEntity>) {
        if (entities.isEmpty()) return
        mediaRepository.insertAll(entities)
        val currentSettings = settings.value
        if (currentSettings.autoStart && !_isPaused.value) {
            schedulePending()
        } else if (!currentSettings.autoStart && activeJobIds.isEmpty()) {
            _isPaused.value = true
        }
    }

    /**
     * Pauses scheduling of new queued items while allowing all currently
     * running uploads to finish cleanly.
     */
    fun pause() {
        _isPaused.value = true
    }

    fun resume() {
        _isPaused.value = false
        scope.launch(Dispatchers.IO) {
            schedulePending()
        }
    }

    fun retryFailed() {
        scope.launch(Dispatchers.IO) {
            mediaRepository.retryAllFailed()
            _isPaused.value = false
            schedulePending()
        }
    }

    fun retryItem(id: String) {
        scope.launch(Dispatchers.IO) {
            mediaRepository.retryItem(id)
            _isPaused.value = false
            schedulePending()
        }
    }

    fun deleteItem(id: String) {
        scope.launch(Dispatchers.IO) {
            mediaRepository.deleteItem(id)
            clearProgress(id)
        }
    }

    fun deleteItems(ids: List<String>) {
        scope.launch(Dispatchers.IO) {
            mediaRepository.deleteItems(ids)
            ids.forEach { clearProgress(it) }
        }
    }

    fun clearAll() {
        scope.launch(Dispatchers.IO) {
            mediaRepository.clearAll()
            _progressMap.value = emptyMap()
        }
    }

    fun notifyParallelLimitChanged() {
        if (!_isPaused.value) {
            scope.launch(Dispatchers.IO) {
                schedulePending()
            }
        }
    }

    private suspend fun schedulePending() {
        if (_isPaused.value) return
        val toLaunch = mutableListOf<MediaItemEntity>()
        scheduleMutex.withLock {
            if (_isPaused.value) return
            val maxParallel = settings.value.parallelUploads.coerceIn(1, 5)
            val availableSlots = maxParallel - activeJobIds.size
            if (availableSlots <= 0) return

            val queued = mediaRepository.getQueuedItems()
                .filter { it.id !in activeJobIds }
                .take(availableSlots)

            queued.forEach { entity ->
                activeJobIds.add(entity.id)
                toLaunch.add(entity)
            }
        }

        toLaunch.forEach { entity ->
            scope.launch(Dispatchers.IO) {
                try {
                    processEntity(entity)
                } finally {
                    scheduleMutex.withLock {
                        activeJobIds.remove(entity.id)
                    }
                    clearProgress(entity.id)
                    if (!_isPaused.value) {
                        schedulePending()
                    }
                }
            }
        }
    }

    private suspend fun processEntity(entity: MediaItemEntity) {
        val fresh = mediaRepository.getById(entity.id) ?: return
        val localPath = fresh.localFilePath
        if (localPath.isNullOrBlank()) {
            mediaRepository.updateStatus(
                id = fresh.id,
                status = UploadStatus.FAILED,
                errorMessage = "Staged file missing. Please re-add this file.",
                retryCount = fresh.retryCount
            )
            return
        }

        val sourceFile = File(localPath)
        if (!sourceFile.exists()) {
            mediaRepository.updateStatus(
                id = fresh.id,
                status = UploadStatus.FAILED,
                errorMessage = "Staged file was removed from device storage.",
                retryCount = fresh.retryCount
            )
            return
        }

        val currentSettings = settings.value
        val mediaType = runCatching { MediaType.valueOf(fresh.mediaType) }.getOrDefault(MediaType.IMAGE)

        val prepared = try {
            if (mediaConverter.needsConversion(mediaType, fresh.fileName, fresh.mimeType)) {
                mediaRepository.updateStatus(
                    id = fresh.id,
                    status = UploadStatus.CONVERTING,
                    errorMessage = null,
                    retryCount = fresh.retryCount
                )
                setProgress(fresh.id, 0.05f)
            }
            mediaConverter.prepareForUpload(
                sourceFile = sourceFile,
                fileName = fresh.fileName,
                mimeType = fresh.mimeType,
                mediaType = mediaType,
                settings = currentSettings
            )
        } catch (e: Exception) {
            mediaRepository.updateStatus(
                id = fresh.id,
                status = UploadStatus.FAILED,
                errorMessage = e.message ?: "Image conversion failed.",
                retryCount = fresh.retryCount
            )
            return
        }

        try {
            val maxRetries = currentSettings.autoRetryCount.coerceIn(0, 5)
            var attempt = 0
            while (true) {
                mediaRepository.updateStatus(
                    id = fresh.id,
                    status = UploadStatus.UPLOADING,
                    errorMessage = null,
                    retryCount = attempt
                )
                setProgress(fresh.id, 0.02f)

                val result = uploader.upload(
                    file = prepared.file,
                    fileName = prepared.fileName,
                    mimeType = prepared.mimeType,
                    userhash = currentSettings.userhash,
                    onProgress = { fraction -> setProgress(fresh.id, fraction) }
                )

                when (result) {
                    is UploadResult.Success -> {
                        mediaRepository.markUploaded(
                            id = fresh.id,
                            remoteUrl = result.url,
                            uploadedAt = System.currentTimeMillis(),
                            sizeBytes = prepared.file.length(),
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType
                        )
                        return
                    }
                    is UploadResult.Failure -> {
                        if (result.isRetryable && attempt < maxRetries) {
                            attempt++
                            delay(1500L * attempt)
                        } else {
                            mediaRepository.updateStatus(
                                id = fresh.id,
                                status = UploadStatus.FAILED,
                                errorMessage = result.reason,
                                retryCount = attempt
                            )
                            return
                        }
                    }
                }
            }
        } finally {
            if (prepared.isTemporary) {
                runCatching { prepared.file.delete() }
            }
        }
    }

    private fun setProgress(id: String, value: Float) {
        _progressMap.update { current ->
            current + (id to value.coerceIn(0f, 1f))
        }
    }

    private fun clearProgress(id: String) {
        _progressMap.update { current ->
            if (id in current) current - id else current
        }
    }
}
