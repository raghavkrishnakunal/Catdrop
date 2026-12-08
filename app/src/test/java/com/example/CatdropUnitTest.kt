package com.example

import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.QueueCounters
import com.example.data.model.UploadStatus
import com.example.upload.CatboxUploader
import com.example.upload.CsvExporter
import com.example.upload.RemoteMediaFetcher
import com.example.upload.UploadResult
import com.example.upload.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatdropUnitTest {

    @Test
    fun parseCatboxResponse_acceptsOnlyValidCatboxPrefix() {
        val success = CatboxUploader.parseCatboxResponse(
            statusCode = 200,
            isSuccessful = true,
            rawBody = "  https://files.catbox.moe/x9y8z7.png\n"
        )
        assertTrue(success is UploadResult.Success)
        assertEquals("https://files.catbox.moe/x9y8z7.png", (success as UploadResult.Success).url)

        val rejected = CatboxUploader.parseCatboxResponse(
            statusCode = 200,
            isSuccessful = true,
            rawBody = "Invalid userhash provided"
        )
        assertTrue(rejected is UploadResult.Failure)
        assertTrue((rejected as UploadResult.Failure).reason.contains("Invalid userhash"))

        val http413 = CatboxUploader.parseCatboxResponse(
            statusCode = 413,
            isSuccessful = false,
            rawBody = "Payload Too Large"
        )
        assertTrue(http413 is UploadResult.Failure)
        assertTrue((http413 as UploadResult.Failure).reason.contains("200 MB"))
    }

    @Test
    fun mediaTypeDetection_supportsImagesVideosAndAudio() {
        assertEquals(MediaType.IMAGE, MediaType.fromMimeOrName(null, "IMG_1024.HEIC"))
        assertEquals(MediaType.IMAGE, MediaType.fromMimeOrName(null, "scan.tiff"))
        assertEquals(MediaType.IMAGE, MediaType.fromMimeOrName("image/avif", "hero.avif"))
        assertEquals(MediaType.VIDEO, MediaType.fromMimeOrName("video/mp4", "clip.mp4"))
        assertEquals(MediaType.AUDIO, MediaType.fromMimeOrName("audio/mpeg", "voice.mp3"))
        assertNull(MediaType.fromMimeOrName("application/pdf", "document.pdf"))
    }

    @Test
    fun csvExport_includesRequiredHeadersAndEscaping() {
        val item = MediaItem(
            id = "id-1",
            fileName = "holiday, \"2026\".jpg",
            mimeType = "image/jpeg",
            mediaType = MediaType.IMAGE,
            sizeBytes = 4096L,
            localFilePath = null,
            thumbnailPath = null,
            sourceUri = null,
            remoteUrl = "https://files.catbox.moe/abc123.jpg",
            status = UploadStatus.UPLOADED,
            errorMessage = null,
            retryCount = 0,
            createdAt = 1_700_000_000_000L,
            uploadedAt = 1_700_000_000_000L
        )
        val lines = CsvExporter.generateCsv(listOf(item)).trim().lines()
        assertEquals("file name,URL,type,size,status,date", lines[0])
        assertEquals(
            "\"holiday, \"\"2026\"\".jpg\",https://files.catbox.moe/abc123.jpg,Image,4096,Uploaded,2023-11-14T22:13:20Z",
            lines[1]
        )
    }

    @Test
    fun countersAndFileSizeFormatting_areAccurate() {
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1.5 KB", formatFileSize(1536L))
        assertEquals("200.0 MB", formatFileSize(CatboxUploader.MAX_FILE_SIZE_BYTES))

        val counters = QueueCounters(uploaded = 3, queued = 2, failed = 1, active = 1, total = 6)
        assertEquals(0.5f, counters.overallProgress, 0.001f)
    }

    @Test
    fun remoteMediaFetcher_extractsValidHttpUrlsOnly() {
        val raw = """
            https://example.com/photo.heic
            http://cdn.example.org/image.heif
            file:///etc/passwd
            not-a-url
            https://example.com/photo.heic
        """.trimIndent()

        val urls = RemoteMediaFetcher.extractHttpUrls(raw)
        assertEquals(
            listOf("https://example.com/photo.heic", "http://cdn.example.org/image.heif"),
            urls
        )
    }

    @Test
    fun remoteMediaFetcher_detectsHeicHeifAndStandardMagicBytes() {
        val heicHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'h'.code.toByte(), 'e'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte()
        )
        val detectedHeic = RemoteMediaFetcher.detectImageFormatFromHeader(heicHeader, heicHeader.size)
        assertEquals("heic", detectedHeic?.extension)
        assertEquals("image/heic", detectedHeic?.mimeType)

        val heifHeader = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), '1'.code.toByte()
        )
        val detectedHeif = RemoteMediaFetcher.detectImageFormatFromHeader(heifHeader, heifHeader.size)
        assertEquals("heif", detectedHeif?.extension)
        assertEquals("image/heif", detectedHeif?.mimeType)

        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val detectedPng = RemoteMediaFetcher.detectImageFormatFromHeader(pngHeader, pngHeader.size)
        assertEquals("png", detectedPng?.extension)
    }
}
