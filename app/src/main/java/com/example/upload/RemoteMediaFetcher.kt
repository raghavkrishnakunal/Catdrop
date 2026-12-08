package com.example.upload

import android.content.Context
import com.example.data.local.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.UploadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DetectedImageFormat(
    val extension: String,
    val mimeType: String
)

class RemoteMediaFetcher(
    private val context: Context,
    private val mediaIngestor: MediaIngestor,
    private val client: OkHttpClient = defaultClient()
) {

    private val stagingDir: File
        get() = File(context.filesDir, "catdrop_staging").apply { mkdirs() }

    suspend fun fetchUrls(urls: List<String>): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val baseTimestamp = System.currentTimeMillis()
        urls.mapIndexed { index, rawUrl ->
            fetchSingleUrl(rawUrl.trim(), createdAt = baseTimestamp + index)
        }
    }

    private fun fetchSingleUrl(rawUrl: String, createdAt: Long): MediaItemEntity {
        val id = UUID.randomUUID().toString()
        val parsedUrl = rawUrl.toHttpUrlOrNull()
        val fallbackName = deriveFileNameFromUrl(rawUrl)

        if (parsedUrl == null || (parsedUrl.scheme != "http" && parsedUrl.scheme != "https")) {
            return failedEntity(
                id = id,
                fileName = fallbackName,
                sourceUrl = rawUrl,
                reason = "Invalid URL. Enter a valid http:// or https:// image link.",
                createdAt = createdAt
            )
        }

        val request = Request.Builder()
            .url(parsedUrl)
            .get()
            .header("User-Agent", "Catdrop-Android/1.0")
            .build()

        val tempFile = File(stagingDir, "${id}_download.tmp")
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return failedEntity(
                        id = id,
                        fileName = fallbackName,
                        sourceUrl = rawUrl,
                        reason = "Could not download link (HTTP ${response.code}).",
                        createdAt = createdAt
                    )
                }

                val contentLength = response.body?.contentLength() ?: -1L
                if (contentLength > CatboxUploader.MAX_FILE_SIZE_BYTES) {
                    return failedEntity(
                        id = id,
                        fileName = fallbackName,
                        sourceUrl = rawUrl,
                        reason = "Remote file exceeds the 200 MB limit (${formatFileSize(contentLength)}).",
                        createdAt = createdAt
                    )
                }

                val body = response.body ?: return failedEntity(
                    id = id,
                    fileName = fallbackName,
                    sourceUrl = rawUrl,
                    reason = "Remote server returned an empty response.",
                    createdAt = createdAt
                )

                var totalBytes = 0L
                val headerBytes = ByteArray(32)
                var headerRead = 0

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (headerRead < headerBytes.size) {
                                val toCopy = minOf(read, headerBytes.size - headerRead)
                                System.arraycopy(buffer, 0, headerBytes, headerRead, toCopy)
                                headerRead += toCopy
                            }
                            totalBytes += read
                            if (totalBytes > CatboxUploader.MAX_FILE_SIZE_BYTES) {
                                throw RemoteFileTooLargeException(totalBytes)
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                if (totalBytes <= 0L) {
                    tempFile.delete()
                    return failedEntity(
                        id = id,
                        fileName = fallbackName,
                        sourceUrl = rawUrl,
                        reason = "Downloaded file is empty (0 bytes).",
                        createdAt = createdAt
                    )
                }

                val contentTypeHeader = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                val dispositionName = extractFileNameFromContentDisposition(response.header("Content-Disposition"))
                val detected = detectImageFormatFromHeader(headerBytes, headerRead)

                val candidateName = dispositionName
                    ?.takeIf { it.isNotBlank() }
                    ?: fallbackName

                val resolvedMime = when {
                    detected != null -> detected.mimeType
                    !contentTypeHeader.isNullOrBlank() && contentTypeHeader != "application/octet-stream" -> contentTypeHeader
                    else -> guessMimeFromName(candidateName) ?: "application/octet-stream"
                }

                val finalName = normalizeFileNameWithFormat(candidateName, detected)
                val mediaType = MediaType.fromMimeOrName(resolvedMime, finalName)
                if (mediaType == null) {
                    tempFile.delete()
                    return failedEntity(
                        id = id,
                        fileName = finalName,
                        sourceUrl = rawUrl,
                        reason = "Link did not point to a supported image, video, or audio file ($resolvedMime).",
                        createdAt = createdAt
                    )
                }

                val safeName = finalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val stagedFile = File(stagingDir, "${id}_$safeName")
                if (!tempFile.renameTo(stagedFile)) {
                    tempFile.copyTo(stagedFile, overwrite = true)
                    tempFile.delete()
                }

                val thumbPath = mediaIngestor.generateThumbnailForStagedFile(
                    id = id,
                    stagedFile = stagedFile,
                    mediaType = mediaType,
                    fileName = finalName,
                    mimeType = resolvedMime
                )

                return MediaItemEntity(
                    id = id,
                    fileName = finalName,
                    mimeType = resolvedMime,
                    mediaType = mediaType.name,
                    sizeBytes = totalBytes,
                    localFilePath = stagedFile.absolutePath,
                    thumbnailPath = thumbPath,
                    sourceUri = rawUrl,
                    remoteUrl = null,
                    status = UploadStatus.QUEUED.name,
                    errorMessage = null,
                    retryCount = 0,
                    createdAt = createdAt
                )
            }
        } catch (e: RemoteFileTooLargeException) {
            tempFile.delete()
            return failedEntity(
                id = id,
                fileName = fallbackName,
                sourceUrl = rawUrl,
                reason = "Remote file exceeds the 200 MB limit (${formatFileSize(e.bytes)}).",
                createdAt = createdAt
            )
        } catch (e: IOException) {
            tempFile.delete()
            return failedEntity(
                id = id,
                fileName = fallbackName,
                sourceUrl = rawUrl,
                reason = "Network error downloading link: ${e.message ?: "connection failed"}",
                createdAt = createdAt
            )
        } catch (e: Exception) {
            tempFile.delete()
            return failedEntity(
                id = id,
                fileName = fallbackName,
                sourceUrl = rawUrl,
                reason = "Failed to fetch link: ${e.message ?: "unexpected error"}",
                createdAt = createdAt
            )
        }
    }

    private fun failedEntity(
        id: String,
        fileName: String,
        sourceUrl: String,
        reason: String,
        createdAt: Long
    ): MediaItemEntity = MediaItemEntity(
        id = id,
        fileName = fileName,
        mimeType = "image/heic",
        mediaType = MediaType.IMAGE.name,
        sizeBytes = 0L,
        localFilePath = null,
        thumbnailPath = null,
        sourceUri = sourceUrl,
        remoteUrl = null,
        status = UploadStatus.FAILED.name,
        errorMessage = reason,
        retryCount = 0,
        createdAt = createdAt
    )

    private class RemoteFileTooLargeException(val bytes: Long) : Exception()

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.MINUTES)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        fun extractHttpUrls(rawInput: String): List<String> {
            return rawInput
                .split(Regex("[\\s,]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .filter { token ->
                    val parsed = token.toHttpUrlOrNull()
                    parsed != null && (parsed.scheme == "http" || parsed.scheme == "https")
                }
                .distinct()
        }

        fun detectImageFormatFromHeader(bytes: ByteArray, length: Int): DetectedImageFormat? {
            if (length < 4) return null

            // PNG: 89 50 4E 47
            if (length >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) {
                return DetectedImageFormat("png", "image/png")
            }

            // JPEG: FF D8 FF
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
                return DetectedImageFormat("jpg", "image/jpeg")
            }

            // GIF: GIF87a / GIF89a
            if (length >= 6 &&
                bytes[0] == 'G'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == '8'.code.toByte()
            ) {
                return DetectedImageFormat("gif", "image/gif")
            }

            // BMP: BM
            if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) {
                return DetectedImageFormat("bmp", "image/bmp")
            }

            // TIFF: II*\0 or MM\0*
            if ((bytes[0] == 'I'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                    bytes[2] == 42.toByte() && bytes[3] == 0.toByte()) ||
                (bytes[0] == 'M'.code.toByte() && bytes[1] == 'M'.code.toByte() &&
                    bytes[2] == 0.toByte() && bytes[3] == 42.toByte())
            ) {
                return DetectedImageFormat("tiff", "image/tiff")
            }

            // WEBP: RIFF....WEBP
            if (length >= 12 &&
                bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) {
                return DetectedImageFormat("webp", "image/webp")
            }

            // ISOBMFF (HEIC / HEIF / AVIF): ....ftyp<brand>
            if (length >= 12 &&
                bytes[4] == 'f'.code.toByte() &&
                bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() &&
                bytes[7] == 'p'.code.toByte()
            ) {
                val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase()
                val headerAscii = String(bytes, 8, (length - 8).coerceAtMost(24), Charsets.US_ASCII).lowercase()
                return when {
                    brand in setOf("heic", "heix", "hevc", "hevx") ||
                        headerAscii.contains("heic") || headerAscii.contains("heix") ->
                        DetectedImageFormat("heic", "image/heic")
                    brand in setOf("mif1", "msf1", "heif") || headerAscii.contains("mif1") ->
                        DetectedImageFormat("heif", "image/heif")
                    brand in setOf("avif", "avis") || headerAscii.contains("avif") ->
                        DetectedImageFormat("avif", "image/avif")
                    else -> null
                }
            }

            return null
        }

        private fun deriveFileNameFromUrl(rawUrl: String): String {
            val parsed = rawUrl.toHttpUrlOrNull()
            val segment = parsed?.pathSegments
                ?.lastOrNull { it.isNotBlank() }
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                ?.takeIf { it.isNotBlank() }
            return segment ?: "remote_${UUID.randomUUID().toString().take(8)}.heic"
        }

        private fun extractFileNameFromContentDisposition(header: String?): String? {
            if (header.isNullOrBlank()) return null
            val match = Regex("filename\\*?=(?:UTF-8''|\"?)([^\";\\r\\n]+)\"?", RegexOption.IGNORE_CASE)
                .find(header)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
            return match?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        }

        private fun normalizeFileNameWithFormat(name: String, detected: DetectedImageFormat?): String {
            if (detected == null) return name
            val ext = name.substringAfterLast('.', "").lowercase()
            val hasExt = name.contains('.') && ext.length in 2..5
            return when {
                !hasExt -> "$name.${detected.extension}"
                detected.extension in setOf("heic", "heif", "avif", "tiff", "bmp") &&
                    ext !in setOf("heic", "heif", "avif", "tif", "tiff", "bmp") ->
                    "${name.substringBeforeLast('.')}.${detected.extension}"
                else -> name
            }
        }

        private fun guessMimeFromName(fileName: String): String? {
            return when (fileName.substringAfterLast('.', "").lowercase()) {
                "heic" -> "image/heic"
                "heif" -> "image/heif"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "tif", "tiff" -> "image/tiff"
                "bmp" -> "image/bmp"
                "avif" -> "image/avif"
                "mp4" -> "video/mp4"
                "mp3" -> "audio/mpeg"
                else -> null
            }
        }
    }
}
