package com.example.upload

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.local.MediaItemEntity
import com.example.data.model.MediaType
import com.example.data.model.UploadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class IngestResult(
    val entities: List<MediaItemEntity>,
    val skippedUnsupported: Int = 0
)

class MediaIngestor(private val context: Context) {

    private val stagingDir: File
        get() = File(context.filesDir, "catdrop_staging").apply { mkdirs() }

    private val thumbDir: File
        get() = File(context.filesDir, "catdrop_thumbs").apply { mkdirs() }

    suspend fun ingestUris(uris: List<Uri>): IngestResult = withContext(Dispatchers.IO) {
        val entities = mutableListOf<MediaItemEntity>()
        var skipped = 0
        val baseTimestamp = System.currentTimeMillis()
        uris.forEachIndexed { index, uri ->
            val entity = ingestSingleUri(uri, createdAt = baseTimestamp + index)
            if (entity != null) {
                entities.add(entity)
            } else {
                skipped++
            }
        }
        IngestResult(entities = entities, skippedUnsupported = skipped)
    }

    suspend fun ingestFolderTree(treeUri: Uri): IngestResult = withContext(Dispatchers.IO) {
        val discoveredUris = mutableListOf<Uri>()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        collectFolderUrisRecursive(treeUri, rootDocId, discoveredUris)
        ingestUris(discoveredUris)
    }

    private fun collectFolderUrisRecursive(
        treeUri: Uri,
        parentDocId: String,
        results: MutableList<Uri>
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        collectFolderUrisRecursive(treeUri, docId, results)
                    } else if (MediaType.fromMimeOrName(mime, name) != null) {
                        results.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
        }
    }

    private fun ingestSingleUri(uri: Uri, createdAt: Long): MediaItemEntity? {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)
        val meta = queryMeta(uri)
        val fallbackExt = rawMime?.substringAfter('/', "")?.substringBefore(';')?.takeIf { it.isNotBlank() }
        val fileName = meta.displayName
            ?.takeIf { it.isNotBlank() }
            ?: "media_${UUID.randomUUID().toString().take(8)}${fallbackExt?.let { ".$it" }.orEmpty()}"

        val mediaType = MediaType.fromMimeOrName(rawMime, fileName) ?: return null
        val resolvedMime = rawMime ?: guessMimeFromExtension(fileName, mediaType)
        val id = UUID.randomUUID().toString()

        if (meta.sizeBytes > CatboxUploader.MAX_FILE_SIZE_BYTES) {
            return MediaItemEntity(
                id = id,
                fileName = fileName,
                mimeType = resolvedMime,
                mediaType = mediaType.name,
                sizeBytes = meta.sizeBytes,
                localFilePath = null,
                thumbnailPath = null,
                sourceUri = uri.toString(),
                remoteUrl = null,
                status = UploadStatus.FAILED.name,
                errorMessage = "File exceeds the 200 MB maximum limit (${formatFileSize(meta.sizeBytes)}).",
                retryCount = 0,
                createdAt = createdAt
            )
        }

        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val stagedFile = File(stagingDir, "${id}_$safeName")
        val copiedBytes = try {
            copyUriWithLimit(uri, stagedFile, CatboxUploader.MAX_FILE_SIZE_BYTES)
        } catch (e: FileTooLargeException) {
            stagedFile.delete()
            return MediaItemEntity(
                id = id,
                fileName = fileName,
                mimeType = resolvedMime,
                mediaType = mediaType.name,
                sizeBytes = e.measuredBytes,
                localFilePath = null,
                thumbnailPath = null,
                sourceUri = uri.toString(),
                remoteUrl = null,
                status = UploadStatus.FAILED.name,
                errorMessage = "File exceeds the 200 MB maximum limit.",
                retryCount = 0,
                createdAt = createdAt
            )
        } catch (e: Exception) {
            stagedFile.delete()
            return MediaItemEntity(
                id = id,
                fileName = fileName,
                mimeType = resolvedMime,
                mediaType = mediaType.name,
                sizeBytes = meta.sizeBytes.coerceAtLeast(0L),
                localFilePath = null,
                thumbnailPath = null,
                sourceUri = uri.toString(),
                remoteUrl = null,
                status = UploadStatus.FAILED.name,
                errorMessage = "Unable to read file: ${e.message ?: "permission denied"}",
                retryCount = 0,
                createdAt = createdAt
            )
        }

        val header = ByteArray(32)
        val headerRead = runCatching {
            stagedFile.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        val detectedFormat = if (headerRead > 0) {
            RemoteMediaFetcher.detectImageFormatFromHeader(header, headerRead)
        } else {
            null
        }
        val finalMime = detectedFormat?.mimeType ?: resolvedMime
        val finalFileName = if (detectedFormat != null && !fileName.contains('.')) {
            "$fileName.${detectedFormat.extension}"
        } else {
            fileName
        }

        val thumbPath = generateThumbnailForStagedFile(id, stagedFile, mediaType, finalFileName, finalMime)

        return MediaItemEntity(
            id = id,
            fileName = finalFileName,
            mimeType = finalMime,
            mediaType = mediaType.name,
            sizeBytes = copiedBytes,
            localFilePath = stagedFile.absolutePath,
            thumbnailPath = thumbPath,
            sourceUri = uri.toString(),
            remoteUrl = null,
            status = UploadStatus.QUEUED.name,
            errorMessage = null,
            retryCount = 0,
            createdAt = createdAt
        )
    }

    private fun copyUriWithLimit(uri: Uri, target: File, maxBytes: Long): Long {
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n == -1) break
                    total += n
                    if (total > maxBytes) {
                        throw FileTooLargeException(total)
                    }
                    output.write(buf, 0, n)
                }
            }
        } ?: error("Cannot open input stream")
        return total
    }

    internal fun generateThumbnailForStagedFile(
        id: String,
        stagedFile: File,
        mediaType: MediaType,
        fileName: String,
        mimeType: String
    ): String? {
        if (mediaType == MediaType.AUDIO) return null
        val bitmap: Bitmap = when (mediaType) {
            MediaType.IMAGE -> decodeScaledImage(stagedFile, fileName, mimeType)
            MediaType.VIDEO -> runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(stagedFile.absolutePath)
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            }.getOrNull()
            MediaType.AUDIO -> null
        } ?: return null

        val outFile = File(thumbDir, "$id.jpg")
        return try {
            val scaled = scaleDownBitmap(bitmap, MAX_THUMB_DIM)
            try {
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                }
                outFile.absolutePath
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        } catch (_: Exception) {
            outFile.delete()
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeScaledImage(file: File, fileName: String, mimeType: String): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > MAX_THUMB_DIM) {
                        val scale = MAX_THUMB_DIM.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while ((bounds.outWidth / sample) > MAX_THUMB_DIM * 2 || (bounds.outHeight / sample) > MAX_THUMB_DIM * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.let { return it }
        }

        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == "tif" || ext == "tiff" || mimeType.lowercase().contains("tiff")) {
            return runCatching { BaselineTiffDecoder.decode(file) }.getOrNull()
        }
        return null
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private data class UriMeta(val displayName: String?, val sizeBytes: Long)

    private fun queryMeta(uri: Uri): UriMeta {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        if (name == null) {
            name = uri.lastPathSegment?.substringAfterLast('/')
        }
        return UriMeta(name, size)
    }

    private fun guessMimeFromExtension(fileName: String, mediaType: MediaType): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "tif", "tiff" -> "image/tiff"
            "bmp" -> "image/bmp"
            "avif" -> "image/avif"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "m4a" -> "audio/mp4"
            else -> when (mediaType) {
                MediaType.IMAGE -> "image/*"
                MediaType.VIDEO -> "video/*"
                MediaType.AUDIO -> "audio/*"
            }
        }
    }

    private class FileTooLargeException(val measuredBytes: Long) : Exception()

    companion object {
        private const val MAX_THUMB_DIM = 360
    }
}
