package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsRepository
import com.example.data.model.AppSettings
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.OutputFormat
import com.example.data.model.QueueCounters
import com.example.data.model.ThemePreference
import com.example.data.model.UploadStatus
import com.example.upload.CsvExporter
import com.example.upload.MediaIngestor
import com.example.upload.RemoteMediaFetcher
import com.example.upload.UploadQueueManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CatdropTab(val label: String) {
    UPLOAD("Upload"),
    MEDIA("All media"),
    SETTINGS("Settings")
}

enum class MediaTypeFilter(val label: String) {
    ALL("All"),
    IMAGE("Images"),
    VIDEO("Videos"),
    AUDIO("Audio")
}

data class MediaScreenState(
    val searchQuery: String = "",
    val typeFilter: MediaTypeFilter = MediaTypeFilter.ALL,
    val selectedIds: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false
)

class CatdropViewModel(
    private val queueManager: UploadQueueManager,
    private val mediaIngestor: MediaIngestor,
    private val remoteMediaFetcher: RemoteMediaFetcher,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _currentTab = MutableStateFlow(CatdropTab.UPLOAD)
    val currentTab: StateFlow<CatdropTab> = _currentTab.asStateFlow()

    private val _isIngesting = MutableStateFlow(false)
    val isIngesting: StateFlow<Boolean> = _isIngesting.asStateFlow()

    private val _mediaState = MutableStateFlow(MediaScreenState())
    val mediaState: StateFlow<MediaScreenState> = _mediaState.asStateFlow()

    private val _showClearAllDialog = MutableStateFlow(false)
    val showClearAllDialog: StateFlow<Boolean> = _showClearAllDialog.asStateFlow()

    private val _inspectedItemId = MutableStateFlow<String?>(null)
    val inspectedItemId: StateFlow<String?> = _inspectedItemId.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val items: StateFlow<List<MediaItem>> = queueManager.items
    val counters: StateFlow<QueueCounters> = queueManager.counters
    val isPaused: StateFlow<Boolean> = queueManager.isPaused
    val settings: StateFlow<AppSettings> = queueManager.settings

    val filteredMediaItems: StateFlow<List<MediaItem>> = combine(
        items,
        _mediaState
    ) { allItems, state ->
        val query = state.searchQuery.trim().lowercase()
        allItems.filter { item ->
            val matchesType = when (state.typeFilter) {
                MediaTypeFilter.ALL -> true
                MediaTypeFilter.IMAGE -> item.mediaType == MediaType.IMAGE
                MediaTypeFilter.VIDEO -> item.mediaType == MediaType.VIDEO
                MediaTypeFilter.AUDIO -> item.mediaType == MediaType.AUDIO
            }
            val matchesQuery = query.isEmpty() ||
                item.fileName.lowercase().contains(query) ||
                item.remoteUrl.orEmpty().lowercase().contains(query)
            matchesType && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val inspectedItem: StateFlow<MediaItem?> = combine(
        items,
        _inspectedItemId
    ) { list, id ->
        if (id == null) null else list.firstOrNull { it.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    fun selectTab(tab: CatdropTab) {
        _currentTab.value = tab
    }

    fun ingestUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isIngesting.value = true
            try {
                val result = mediaIngestor.ingestUris(uris)
                if (result.entities.isNotEmpty()) {
                    queueManager.enqueue(result.entities)
                    val msg = buildString {
                        append("Added ${result.entities.size} ")
                        append(if (result.entities.size == 1) "file" else "files")
                        if (result.skippedUnsupported > 0) {
                            append(" (${result.skippedUnsupported} unsupported skipped)")
                        }
                    }
                    _snackbarEvents.tryEmit(msg)
                } else {
                    _snackbarEvents.tryEmit("No supported image, video, or audio files found.")
                }
            } finally {
                _isIngesting.value = false
            }
        }
    }

    fun ingestFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isIngesting.value = true
            try {
                val result = mediaIngestor.ingestFolderTree(treeUri)
                if (result.entities.isNotEmpty()) {
                    queueManager.enqueue(result.entities)
                    _snackbarEvents.tryEmit(
                        "Added ${result.entities.size} ${if (result.entities.size == 1) "file" else "files"} from folder."
                    )
                } else {
                    _snackbarEvents.tryEmit("No supported media files found in folder.")
                }
            } finally {
                _isIngesting.value = false
            }
        }
    }

    fun ingestUrls(rawInput: String) {
        val urls = RemoteMediaFetcher.extractHttpUrls(rawInput)
        if (urls.isEmpty()) {
            _snackbarEvents.tryEmit("Enter a valid http:// or https:// HEIF/HEIC link.")
            return
        }
        viewModelScope.launch {
            _isIngesting.value = true
            try {
                val entities = remoteMediaFetcher.fetchUrls(urls)
                if (entities.isNotEmpty()) {
                    queueManager.enqueue(entities)
                    val okCount = entities.count { it.status == UploadStatus.QUEUED.name }
                    val failCount = entities.size - okCount
                    val msg = when {
                        okCount > 0 && failCount == 0 ->
                            "Queued $okCount ${if (okCount == 1) "link" else "links"} for conversion and upload."
                        okCount > 0 ->
                            "Queued $okCount ${if (okCount == 1) "link" else "links"} ($failCount failed to download)."
                        else ->
                            "Could not download ${if (failCount == 1) "link" else "links"}. Check the queue for details."
                    }
                    _snackbarEvents.tryEmit(msg)
                }
            } finally {
                _isIngesting.value = false
            }
        }
    }

    fun togglePauseResume() {
        if (isPaused.value) {
            queueManager.resume()
            _snackbarEvents.tryEmit("Queue resumed.")
        } else {
            queueManager.pause()
            _snackbarEvents.tryEmit("Queue paused. Active uploads will finish.")
        }
    }

    fun retryFailed() {
        val failedCount = counters.value.failed
        if (failedCount == 0) return
        queueManager.retryFailed()
        _snackbarEvents.tryEmit("Retrying $failedCount failed ${if (failedCount == 1) "item" else "items"}.")
    }

    fun retrySingle(id: String) {
        queueManager.retryItem(id)
    }

    fun removeItem(id: String) {
        queueManager.deleteItem(id)
        _mediaState.update { it.copy(selectedIds = it.selectedIds - id) }
        if (_inspectedItemId.value == id) {
            _inspectedItemId.value = null
        }
    }

    fun requestClearAll() {
        _showClearAllDialog.value = true
    }

    fun dismissClearAll() {
        _showClearAllDialog.value = false
    }

    fun confirmClearAll() {
        _showClearAllDialog.value = false
        queueManager.clearAll()
        _mediaState.update { it.copy(selectedIds = emptySet(), isSelectionMode = false) }
        _inspectedItemId.value = null
        _snackbarEvents.tryEmit("Cleared local list.")
    }

    fun getAllUploadedLinksText(): String? {
        val urls = items.value
            .filter { it.status == UploadStatus.UPLOADED && !it.remoteUrl.isNullOrBlank() }
            .mapNotNull { it.remoteUrl }
        return if (urls.isEmpty()) null else urls.joinToString("\n")
    }

    fun getSelectedUploadedLinksText(): String? {
        val selected = _mediaState.value.selectedIds
        val urls = items.value
            .filter { it.id in selected && it.status == UploadStatus.UPLOADED && !it.remoteUrl.isNullOrBlank() }
            .mapNotNull { it.remoteUrl }
        return if (urls.isEmpty()) null else urls.joinToString("\n")
    }

    fun generateCsvContent(): String = CsvExporter.generateCsv(items.value)

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    // All media filters & multi-select
    fun updateSearchQuery(query: String) {
        _mediaState.update { it.copy(searchQuery = query) }
    }

    fun updateTypeFilter(filter: MediaTypeFilter) {
        _mediaState.update { it.copy(typeFilter = filter) }
    }

    fun toggleSelectionMode() {
        _mediaState.update { state ->
            if (state.isSelectionMode) {
                state.copy(isSelectionMode = false, selectedIds = emptySet())
            } else {
                state.copy(isSelectionMode = true)
            }
        }
    }

    fun toggleItemSelected(id: String) {
        _mediaState.update { state ->
            val updated = if (id in state.selectedIds) {
                state.selectedIds - id
            } else {
                state.selectedIds + id
            }
            state.copy(
                selectedIds = updated,
                isSelectionMode = updated.isNotEmpty() || state.isSelectionMode
            )
        }
    }

    fun selectAllVisible() {
        val visibleIds = filteredMediaItems.value.map { it.id }.toSet()
        _mediaState.update { it.copy(isSelectionMode = true, selectedIds = visibleIds) }
    }

    fun clearSelection() {
        _mediaState.update { it.copy(isSelectionMode = false, selectedIds = emptySet()) }
    }

    fun deleteSelected() {
        val ids = _mediaState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        queueManager.deleteItems(ids)
        clearSelection()
        _snackbarEvents.tryEmit("Removed ${ids.size} ${if (ids.size == 1) "item" else "items"} from list.")
    }

    fun inspectItem(id: String?) {
        _inspectedItemId.value = id
    }

    // Settings updates
    fun updateUserhash(value: String) {
        viewModelScope.launch { settingsRepository.setUserhash(value) }
    }

    fun updateParallelUploads(count: Int) {
        viewModelScope.launch {
            settingsRepository.setParallelUploads(count)
            queueManager.notifyParallelLimitChanged()
        }
    }

    fun updateAutoRetryCount(count: Int) {
        viewModelScope.launch { settingsRepository.setAutoRetryCount(count) }
    }

    fun updateOutputFormat(format: OutputFormat) {
        viewModelScope.launch { settingsRepository.setOutputFormat(format) }
    }

    fun updateJpgQuality(quality: Int) {
        viewModelScope.launch { settingsRepository.setJpgQuality(quality) }
    }

    fun updateAutoStart(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoStart(enabled) }
    }

    fun updateTheme(theme: ThemePreference) {
        viewModelScope.launch { settingsRepository.setTheme(theme) }
    }

    class Factory(
        private val queueManager: UploadQueueManager,
        private val mediaIngestor: MediaIngestor,
        private val remoteMediaFetcher: RemoteMediaFetcher,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CatdropViewModel(queueManager, mediaIngestor, remoteMediaFetcher, settingsRepository) as T
        }
    }
}
