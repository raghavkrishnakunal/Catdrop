package com.example.upload

import com.example.data.model.MediaItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CsvExporter {

    private const val HEADER = "file name,URL,type,size,status,date"

    fun generateCsv(items: List<MediaItem>): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append(HEADER).append("\r\n")
        for (item in items) {
            val timestamp = item.uploadedAt ?: item.createdAt
            val row = listOf(
                item.fileName,
                item.remoteUrl.orEmpty(),
                item.mediaType.label,
                item.sizeBytes.toString(),
                item.status.label,
                formatter.format(Date(timestamp))
            ).joinToString(",") { escapeCsv(it) }
            sb.append(row).append("\r\n")
        }
        return sb.toString()
    }

    fun suggestedFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
        return "catdrop-export-${formatter.format(Date(nowMillis))}.csv"
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
