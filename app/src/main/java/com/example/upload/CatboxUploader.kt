package com.example.upload

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class UploadResult {
    data class Success(val url: String) : UploadResult()
    data class Failure(val reason: String, val isRetryable: Boolean = true) : UploadResult()
}

interface FileUploader {
    suspend fun upload(
        file: File,
        fileName: String,
        mimeType: String,
        userhash: String,
        onProgress: (Float) -> Unit
    ): UploadResult
}

class CatboxUploader(
    private val client: OkHttpClient = defaultClient()
) : FileUploader {

    override suspend fun upload(
        file: File,
        fileName: String,
        mimeType: String,
        userhash: String,
        onProgress: (Float) -> Unit
    ): UploadResult = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext UploadResult.Failure(
                reason = "Local file is no longer available.",
                isRetryable = false
            )
        }
        val length = file.length()
        if (length <= 0L) {
            return@withContext UploadResult.Failure(
                reason = "File is empty (0 bytes).",
                isRetryable = false
            )
        }
        if (length > MAX_FILE_SIZE_BYTES) {
            return@withContext UploadResult.Failure(
                reason = "File exceeds the 200 MB Catbox limit (${formatFileSize(length)}).",
                isRetryable = false
            )
        }

        val contentType = mimeType.ifBlank { "application/octet-stream" }.toMediaTypeOrNull()
        val multipartBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("reqtype", "fileupload")

        val trimmedHash = userhash.trim()
        if (trimmedHash.isNotEmpty()) {
            multipartBuilder.addFormDataPart("userhash", trimmedHash)
        }

        multipartBuilder.addFormDataPart(
            "fileToUpload",
            fileName,
            ProgressFileRequestBody(file, contentType, onProgress)
        )

        val request = Request.Builder()
            .url(CATBOX_API_URL)
            .post(multipartBuilder.build())
            .header("User-Agent", "Catdrop-Android/1.0")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()?.trim().orEmpty()
                parseCatboxResponse(response.code, response.isSuccessful, rawBody)
            }
        } catch (e: IOException) {
            UploadResult.Failure(
                reason = "Network error: ${e.message ?: "Unable to reach Catbox"}",
                isRetryable = true
            )
        } catch (e: Exception) {
            UploadResult.Failure(
                reason = "Upload error: ${e.message ?: "Unexpected failure"}",
                isRetryable = false
            )
        }
    }

    companion object {
        const val MAX_FILE_SIZE_BYTES: Long = 200L * 1024L * 1024L
        const val CATBOX_API_URL: String = "https://catbox.moe/user/api.php"
        const val CATBOX_SUCCESS_PREFIX: String = "https://files.catbox.moe/"

        fun parseCatboxResponse(
            statusCode: Int,
            isSuccessful: Boolean,
            rawBody: String
        ): UploadResult {
            val trimmed = rawBody.trim()
            if (statusCode == 413) {
                return UploadResult.Failure(
                    reason = "Server rejected file as too large (HTTP 413). Maximum is 200 MB.",
                    isRetryable = false
                )
            }
            if (isSuccessful && trimmed.startsWith(CATBOX_SUCCESS_PREFIX)) {
                return UploadResult.Success(trimmed)
            }
            val serverMessage = trimmed.take(240).ifBlank { "Empty response from Catbox" }
            val reason = if (!isSuccessful) {
                "Catbox returned HTTP $statusCode: $serverMessage"
            } else {
                "Catbox rejected upload: $serverMessage"
            }
            val retryable = statusCode >= 500 || statusCode == 429 || statusCode == 408
            return UploadResult.Failure(reason = reason, isRetryable = retryable)
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.MINUTES)
            .readTimeout(2, TimeUnit.MINUTES)
            .retryOnConnectionFailure(true)
            .build()
    }
}

private class ProgressFileRequestBody(
    private val file: File,
    private val contentType: MediaType?,
    private val onProgress: (Float) -> Unit
) : RequestBody() {

    override fun contentType(): MediaType? = contentType

    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val total = contentLength().coerceAtLeast(1L)
        var uploaded = 0L
        var lastReportedPercent = -1
        file.source().use { source ->
            val buffer = okio.Buffer()
            while (true) {
                val read = source.read(buffer, CHUNK_SIZE)
                if (read == -1L) break
                sink.write(buffer, read)
                uploaded += read
                val fraction = (uploaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val percent = (fraction * 100f).toInt()
                if (percent != lastReportedPercent) {
                    lastReportedPercent = percent
                    onProgress(fraction)
                }
            }
        }
        onProgress(1f)
    }

    companion object {
        private const val CHUNK_SIZE = 16L * 1024L
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(java.util.Locale.US, "%.2f GB", gb)
}
