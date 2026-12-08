package com.example

import android.app.Application
import com.example.data.MediaRepository
import com.example.data.local.CatdropDatabase
import com.example.data.local.SettingsRepository
import com.example.upload.CatboxUploader
import com.example.upload.MediaConverter
import com.example.upload.MediaIngestor
import com.example.upload.UploadQueueManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CatdropApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: CatdropDatabase
        private set

    lateinit var mediaRepository: MediaRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var mediaIngestor: MediaIngestor
        private set

    lateinit var remoteMediaFetcher: com.example.upload.RemoteMediaFetcher
        private set

    lateinit var mediaConverter: MediaConverter
        private set

    lateinit var queueManager: UploadQueueManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = CatdropDatabase.getInstance(this)
        mediaRepository = MediaRepository(database.mediaItemDao())
        settingsRepository = SettingsRepository(this)
        mediaIngestor = MediaIngestor(this)
        remoteMediaFetcher = com.example.upload.RemoteMediaFetcher(this, mediaIngestor)
        mediaConverter = MediaConverter(this)
        queueManager = UploadQueueManager(
            mediaRepository = mediaRepository,
            settingsRepository = settingsRepository,
            mediaConverter = mediaConverter,
            uploader = CatboxUploader(),
            scope = applicationScope
        )
    }
}
