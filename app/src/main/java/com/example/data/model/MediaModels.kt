package com.example.data.model

enum class MediaType(val label: String) {
    IMAGE("Image"),
    VIDEO("Video"),
    AUDIO("Audio");

    companion object {
        fun fromMimeOrName(mimeType: String?, fileName: String): MediaType? {
            val mime = mimeType?.lowercase().orEmpty()
            if (mime.startsWith("image/")) return IMAGE
            if (mime.startsWith("video/")) return VIDEO
            if (mime.startsWith("audio/")) return AUDIO

            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "tif", "tiff", "bmp", "avif" -> IMAGE
                "mp4", "mov", "mkv", "webm", "avi", "m4v", "3gp", "mpeg", "mpg" -> VIDEO
                "mp3", "wav", "flac", "ogg", "m4a", "aac", "opus", "wma" -> AUDIO
                else -> null
            }
        }
    }
}

enum class UploadStatus(val label: String) {
    QUEUED("Queued"),
    CONVERTING("Converting"),
    UPLOADING("Uploading"),
    UPLOADED("Uploaded"),
    FAILED("Failed")
}

enum class OutputFormat(val label: String) {
    AUTO("Auto"),
    JPG("JPG"),
    PNG("PNG")
}

enum class ThemePreference(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

data class AppSettings(
    val userhash: String = "",
    val parallelUploads: Int = 3,
    val autoRetryCount: Int = 2,
    val outputFormat: OutputFormat = OutputFormat.AUTO,
    val jpgQuality: Int = 88,
    val autoStart: Boolean = true,
    val theme: ThemePreference = ThemePreference.LIGHT
)

data class MediaItem(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val localFilePath: String?,
    val thumbnailPath: String?,
    val sourceUri: String?,
    val remoteUrl: String?,
    val status: UploadStatus,
    val errorMessage: String?,
    val retryCount: Int,
    val createdAt: Long,
    val uploadedAt: Long?,
    val progress: Float = 0f
)

data class QueueCounters(
    val uploaded: Int = 0,
    val queued: Int = 0,
    val failed: Int = 0,
    val active: Int = 0,
    val total: Int = 0
) {
    val overallProgress: Float
        get() = if (total == 0) 0f else (uploaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}
