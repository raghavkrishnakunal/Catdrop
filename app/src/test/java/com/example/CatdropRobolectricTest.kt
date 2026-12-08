package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaRepository
import com.example.data.local.CatdropDatabase
import com.example.data.local.MediaItemEntity
import com.example.data.local.SettingsRepository
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.UploadStatus
import com.example.ui.CatdropApp
import com.example.ui.CatdropViewModel
import com.example.upload.CatboxUploader
import com.example.upload.CsvExporter
import com.example.upload.FileUploader
import com.example.upload.MediaConverter
import com.example.upload.MediaIngestor
import com.example.upload.RemoteMediaFetcher
import com.example.upload.UploadQueueManager
import com.example.upload.UploadResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatdropRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: CatdropDatabase
    private lateinit var mediaRepository: MediaRepository
    private lateinit var settingsRepository: SettingsRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CatdropDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mediaRepository = MediaRepository(db.mediaItemDao())
        settingsRepository = SettingsRepository(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun catboxResponseParser_onlyAcceptsFilesCatboxPrefix() {
        val ok = CatboxUploader.parseCatboxResponse(
            statusCode = 200,
            isSuccessful = true,
            rawBody = "  https://files.catbox.moe/abc123.png \n"
        )
        assertTrue(ok is UploadResult.Success)
        assertEquals("https://files.catbox.moe/abc123.png", (ok as UploadResult.Success).url)

        val badPlainText = CatboxUploader.parseCatboxResponse(
            statusCode = 200,
            isSuccessful = true,
            rawBody = "Error: invalid userhash"
        )
        assertTrue(badPlainText is UploadResult.Failure)
        assertTrue((badPlainText as UploadResult.Failure).reason.contains("invalid userhash"))

        val tooLarge = CatboxUploader.parseCatboxResponse(
            statusCode = 413,
            isSuccessful = false,
            rawBody = "Request Entity Too Large"
        )
        assertTrue(tooLarge is UploadResult.Failure)
        assertTrue((tooLarge as UploadResult.Failure).reason.contains("200 MB"))
    }

    @Test
    fun mediaConverter_onlyConvertsRequiredFormats() {
        val converter = MediaConverter(context)
        assertTrue(converter.needsConversion(MediaType.IMAGE, "photo.heic", "image/heic"))
        assertTrue(converter.needsConversion(MediaType.IMAGE, "photo.HEIF", "image/heif"))
        assertTrue(converter.needsConversion(MediaType.IMAGE, "scan.tiff", "image/tiff"))
        assertTrue(converter.needsConversion(MediaType.IMAGE, "scan.tif", "image/tiff"))
        assertTrue(converter.needsConversion(MediaType.IMAGE, "raw.bmp", "image/bmp"))
        assertTrue(converter.needsConversion(MediaType.IMAGE, "hero.avif", "image/avif"))

        assertFalse(converter.needsConversion(MediaType.IMAGE, "photo.jpg", "image/jpeg"))
        assertFalse(converter.needsConversion(MediaType.IMAGE, "photo.jpeg", "image/jpeg"))
        assertFalse(converter.needsConversion(MediaType.IMAGE, "logo.png", "image/png"))
        assertFalse(converter.needsConversion(MediaType.IMAGE, "anim.gif", "image/gif"))
        assertFalse(converter.needsConversion(MediaType.IMAGE, "banner.webp", "image/webp"))
        assertFalse(converter.needsConversion(MediaType.VIDEO, "clip.mp4", "video/mp4"))
        assertFalse(converter.needsConversion(MediaType.AUDIO, "track.mp3", "audio/mpeg"))
    }

    @Test
    fun csvExporter_generatesRequiredColumnsAndEscapesQuotes() {
        val items = listOf(
            MediaItem(
                id = "1",
                fileName = "my \"cat\", photo.jpg",
                mimeType = "image/jpeg",
                mediaType = MediaType.IMAGE,
                sizeBytes = 1024L,
                localFilePath = null,
                thumbnailPath = null,
                sourceUri = null,
                remoteUrl = "https://files.catbox.moe/sample.jpg",
                status = UploadStatus.UPLOADED,
                errorMessage = null,
                retryCount = 0,
                createdAt = 1_700_000_000_000L,
                uploadedAt = 1_700_000_000_000L
            )
        )
        val csv = CsvExporter.generateCsv(items)
        val lines = csv.trim().lines()
        assertEquals("file name,URL,type,size,status,date", lines[0])
        assertTrue(lines[1].startsWith("\"my \"\"cat\"\", photo.jpg\",https://files.catbox.moe/sample.jpg,Image,1024,Uploaded,"))
    }

    @Test
    fun navigationAndAllControls_workAcrossScreens() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val fakeUploader = object : FileUploader {
            override suspend fun upload(
                file: File,
                fileName: String,
                mimeType: String,
                userhash: String,
                onProgress: (Float) -> Unit
            ): UploadResult = UploadResult.Success("https://files.catbox.moe/test.png")
        }

        // Seed 2 items (1 uploaded, 1 failed) in Room to test all buttons & filters
        runBlocking {
            mediaRepository.insertAll(
                listOf(
                    MediaItemEntity(
                        id = "uploaded-1",
                        fileName = "sunset_landscape_very_long_file_name_for_truncation_check.png",
                        mimeType = "image/png",
                        mediaType = MediaType.IMAGE.name,
                        sizeBytes = 204800L,
                        localFilePath = null,
                        thumbnailPath = null,
                        sourceUri = null,
                        remoteUrl = "https://files.catbox.moe/sunset1.png",
                        status = UploadStatus.UPLOADED.name,
                        errorMessage = null,
                        createdAt = 1000L,
                        uploadedAt = 2000L
                    ),
                    MediaItemEntity(
                        id = "failed-1",
                        fileName = "voice_memo.mp3",
                        mimeType = "audio/mpeg",
                        mediaType = MediaType.AUDIO.name,
                        sizeBytes = 512000L,
                        localFilePath = null,
                        thumbnailPath = null,
                        sourceUri = null,
                        remoteUrl = null,
                        status = UploadStatus.FAILED.name,
                        errorMessage = "Network error: timeout",
                        createdAt = 1500L
                    )
                )
            )
        }

        val queueManager = UploadQueueManager(
            mediaRepository = mediaRepository,
            settingsRepository = settingsRepository,
            mediaConverter = MediaConverter(context),
            uploader = fakeUploader,
            scope = scope
        )
        val ingestor = MediaIngestor(context)
        val viewModel = CatdropViewModel(
            queueManager = queueManager,
            mediaIngestor = ingestor,
            remoteMediaFetcher = RemoteMediaFetcher(context, ingestor),
            settingsRepository = settingsRepository
        )

        composeTestRule.setContent {
            CatdropApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()

        // 1. Verify Upload screen drop zone, counters, and toolbar buttons
        composeTestRule.onNodeWithTag("upload_drop_zone").assertIsDisplayed()
        composeTestRule.onNodeWithTag("counter_uploaded").assertIsDisplayed()
        composeTestRule.onNodeWithTag("counter_queued").assertIsDisplayed()
        composeTestRule.onNodeWithTag("counter_failed").assertIsDisplayed()
        composeTestRule.onNodeWithTag("counter_total").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_all_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("retry_failed_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("export_csv_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("clear_all_button").assertIsEnabled()

        // 2. Test Clear All dialog copy and cancel button
        composeTestRule.onNodeWithTag("clear_all_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Clear all items?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_dialog_cancel").performClick()
        composeTestRule.waitForIdle()

        // 3. Navigate to All media screen, test search, filters, and multi-select
        composeTestRule.onNodeWithTag("nav_media").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_audio").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_card_failed-1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("filter_all").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toggle_select_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("selection_toolbar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_selected_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("select_all_visible_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("copy_selected_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("done_selection_button").performClick()
        composeTestRule.waitForIdle()

        // 4. Navigate to Settings screen and exercise all controls
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("userhash_input").performTextInput("abc123hash")
        composeTestRule.onNodeWithTag("parallel_5").performClick()
        composeTestRule.onNodeWithTag("retry_count_3").performClick()
        composeTestRule.onNodeWithTag("format_png").performClick()
        composeTestRule.onNodeWithTag("theme_dark").performClick()
        composeTestRule.waitForIdle()

        // 5. Return to Upload and confirm Clear all clears local list
        composeTestRule.onNodeWithTag("nav_upload").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_all_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("clear_dialog_confirm").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("empty_queue_card").assertIsDisplayed()
    }
}
