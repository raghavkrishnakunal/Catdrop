package com.example.upload

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.os.Build
import com.example.data.model.AppSettings
import com.example.data.model.MediaType
import com.example.data.model.OutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PreparedUploadFile(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val isTemporary: Boolean
)

class MediaConversionException(message: String, cause: Throwable? = null) : Exception(message, cause)

class MediaConverter(private val context: Context) {

    fun needsConversion(mediaType: MediaType, fileName: String, mimeType: String): Boolean {
        if (mediaType != MediaType.IMAGE) return false
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType.lowercase()
        if (ext in PASSTHROUGH_EXTENSIONS || mime in PASSTHROUGH_MIMES) {
            return false
        }
        return ext in CONVERTIBLE_EXTENSIONS || mime in CONVERTIBLE_MIMES
    }

    suspend fun prepareForUpload(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        mediaType: MediaType,
        settings: AppSettings
    ): PreparedUploadFile = withContext(Dispatchers.Default) {
        if (!needsConversion(mediaType, fileName, mimeType)) {
            return@withContext PreparedUploadFile(
                file = sourceFile,
                fileName = fileName,
                mimeType = mimeType,
                isTemporary = false
            )
        }

        val bitmap = decodeImageFile(sourceFile, fileName, mimeType)
            ?: throw MediaConversionException(
                "Could not decode ${fileName.substringAfterLast('.', "image").uppercase()} image for conversion."
            )

        try {
            val usePng = when (settings.outputFormat) {
                OutputFormat.PNG -> true
                OutputFormat.JPG -> false
                OutputFormat.AUTO -> hasTransparency(bitmap)
            }

            val baseName = fileName.substringBeforeLast('.', fileName)
            val targetExt = if (usePng) "png" else "jpg"
            val targetMime = if (usePng) "image/png" else "image/jpeg"
            val targetFileName = "$baseName.$targetExt"

            val tempDir = File(context.cacheDir, "catdrop_converted").apply { mkdirs() }
            val outFile = File(tempDir, "${System.nanoTime()}_$targetFileName")

            val encodeBitmap = if (!usePng && bitmap.hasAlpha()) {
                val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bitmap, 0f, 0f, null)
                flattened
            } else {
                bitmap
            }

            try {
                FileOutputStream(outFile).use { fos ->
                    val compressFormat = if (usePng) {
                        Bitmap.CompressFormat.PNG
                    } else {
                        Bitmap.CompressFormat.JPEG
                    }
                    val quality = if (usePng) 100 else settings.jpgQuality.coerceIn(50, 100)
                    val ok = encodeBitmap.compress(compressFormat, quality, fos)
                    if (!ok) {
                        outFile.delete()
                        throw MediaConversionException("Failed to encode converted $targetExt image.")
                    }
                }
            } finally {
                if (encodeBitmap !== bitmap) {
                    encodeBitmap.recycle()
                }
            }

            PreparedUploadFile(
                file = outFile,
                fileName = targetFileName,
                mimeType = targetMime,
                isTemporary = true
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeImageFile(file: File, fileName: String, mimeType: String): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val factoryBitmap = runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
        if (factoryBitmap != null) return factoryBitmap

        val ext = fileName.substringAfterLast('.', "").lowercase()
        val isTiff = ext == "tif" || ext == "tiff" || mimeType.lowercase().contains("tiff")
        if (isTiff) {
            return runCatching { BaselineTiffDecoder.decode(file) }.getOrNull()
        }
        return null
    }

    companion object {
        private val PASSTHROUGH_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp")
        private val PASSTHROUGH_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/gif", "image/webp")
        private val CONVERTIBLE_EXTENSIONS = setOf("heic", "heif", "tif", "tiff", "bmp", "avif")
        private val CONVERTIBLE_MIMES = setOf(
            "image/heic",
            "image/heif",
            "image/tiff",
            "image/tif",
            "image/bmp",
            "image/x-ms-bmp",
            "image/avif"
        )

        fun hasTransparency(bitmap: Bitmap): Boolean {
            if (!bitmap.hasAlpha()) return false
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return false
            val row = IntArray(width)
            for (y in 0 until height) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1)
                for (x in 0 until width) {
                    if ((row[x] ushr 24) < 255) {
                        return true
                    }
                }
            }
            return false
        }
    }
}

/**
 * Lightweight baseline TIFF decoder (Uncompressed + PackBits, 8-bit Grayscale/RGB/RGBA)
 * used as fallback when platform BitmapFactory/ImageDecoder cannot decode a TIFF variant.
 */
internal object BaselineTiffDecoder {
    fun decode(file: File): Bitmap? {
        val bytes = file.readBytes()
        if (bytes.size < 8) return null

        val byteOrder = when {
            bytes[0] == 'I'.code.toByte() && bytes[1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            bytes[0] == 'M'.code.toByte() && bytes[1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> return null
        }

        val buf = ByteBuffer.wrap(bytes).order(byteOrder)
        val magic = buf.getShort(2).toInt() and 0xFFFF
        if (magic != 42) return null

        val ifdOffset = buf.getInt(4)
        if (ifdOffset < 8 || ifdOffset + 2 > bytes.size) return null

        val entryCount = buf.getShort(ifdOffset).toInt() and 0xFFFF
        var width = 0
        var height = 0
        var compression = 1
        var photometric = 2
        var samplesPerPixel = 3
        var stripOffsets = IntArray(0)
        var stripByteCounts = IntArray(0)

        for (i in 0 until entryCount) {
            val pos = ifdOffset + 2 + i * 12
            if (pos + 12 > bytes.size) break
            val tag = buf.getShort(pos).toInt() and 0xFFFF
            val type = buf.getShort(pos + 2).toInt() and 0xFFFF
            val count = buf.getInt(pos + 4)

            when (tag) {
                256 -> width = readSingleInt(buf, pos + 8, type)
                257 -> height = readSingleInt(buf, pos + 8, type)
                259 -> compression = readSingleInt(buf, pos + 8, type)
                262 -> photometric = readSingleInt(buf, pos + 8, type)
                277 -> samplesPerPixel = readSingleInt(buf, pos + 8, type)
                273 -> stripOffsets = readIntArray(buf, bytes.size, pos + 8, type, count)
                279 -> stripByteCounts = readIntArray(buf, bytes.size, pos + 8, type, count)
            }
        }

        if (width <= 0 || height <= 0 || stripOffsets.isEmpty()) return null
        if (compression != 1 && compression != 32773) return null

        val pixelData = ByteArrayOutputStream(width * height * samplesPerPixel)
        for (idx in stripOffsets.indices) {
            val offset = stripOffsets[idx]
            val count = stripByteCounts.getOrElse(idx) { bytes.size - offset }
            if (offset < 0 || count <= 0 || offset + count > bytes.size) return null
            if (compression == 1) {
                pixelData.write(bytes, offset, count)
            } else {
                decodePackBits(bytes, offset, count, pixelData)
            }
        }

        val raw = pixelData.toByteArray()
        val totalPixels = width * height
        if (raw.size < totalPixels * samplesPerPixel) return null

        val argb = IntArray(totalPixels)
        var cursor = 0
        for (p in 0 until totalPixels) {
            argb[p] = when (samplesPerPixel) {
                1 -> {
                    val v = raw[cursor++].toInt() and 0xFF
                    val g = if (photometric == 0) 255 - v else v
                    Color.rgb(g, g, g)
                }
                3 -> {
                    val r = raw[cursor++].toInt() and 0xFF
                    val g = raw[cursor++].toInt() and 0xFF
                    val b = raw[cursor++].toInt() and 0xFF
                    Color.rgb(r, g, b)
                }
                else -> {
                    val r = raw[cursor++].toInt() and 0xFF
                    val g = raw[cursor++].toInt() and 0xFF
                    val b = raw[cursor++].toInt() and 0xFF
                    val a = raw[cursor++].toInt() and 0xFF
                    cursor += (samplesPerPixel - 4).coerceAtLeast(0)
                    Color.argb(a, r, g, b)
                }
            }
        }
        return Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun readSingleInt(buf: ByteBuffer, valueOffset: Int, type: Int): Int {
        return when (type) {
            3 -> buf.getShort(valueOffset).toInt() and 0xFFFF
            4 -> buf.getInt(valueOffset)
            1 -> buf.get(valueOffset).toInt() and 0xFF
            else -> buf.getInt(valueOffset)
        }
    }

    private fun readIntArray(
        buf: ByteBuffer,
        fileSize: Int,
        valueOffset: Int,
        type: Int,
        count: Int
    ): IntArray {
        if (count <= 0) return IntArray(0)
        val elemSize = when (type) {
            1 -> 1
            3 -> 2
            4 -> 4
            else -> return IntArray(0)
        }
        val totalBytes = count * elemSize
        val start = if (totalBytes <= 4) valueOffset else buf.getInt(valueOffset)
        if (start < 0 || start + totalBytes > fileSize) return IntArray(0)
        return IntArray(count) { i ->
            val p = start + i * elemSize
            when (type) {
                1 -> buf.get(p).toInt() and 0xFF
                3 -> buf.getShort(p).toInt() and 0xFFFF
                4 -> buf.getInt(p)
                else -> 0
            }
        }
    }

    private fun decodePackBits(src: ByteArray, offset: Int, length: Int, out: ByteArrayOutputStream) {
        var i = offset
        val end = offset + length
        while (i < end) {
            val n = src[i++].toInt()
            when {
                n in 0..127 -> {
                    val count = (n + 1).coerceAtMost(end - i)
                    out.write(src, i, count)
                    i += count
                }
                n in -127..-1 -> {
                    if (i >= end) break
                    val b = src[i++].toInt() and 0xFF
                    repeat(1 - n) { out.write(b) }
                }
                else -> Unit // -128 is no-op
            }
        }
    }
}
