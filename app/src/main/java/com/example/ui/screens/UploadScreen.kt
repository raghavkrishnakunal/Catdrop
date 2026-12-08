package com.example.ui.screens

import android.content.ClipData
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.data.model.MediaItem
import com.example.data.model.OutputFormat
import com.example.data.model.QueueCounters
import com.example.data.model.UploadStatus
import com.example.ui.components.CatdropPrimaryButton
import com.example.ui.components.CatdropSecondaryButton
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.StatusPill
import com.example.ui.theme.CatdropRadius
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalCatdropColors
import com.example.ui.theme.TabularNumberStyle
import com.example.upload.formatFileSize

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun UploadScreen(
    items: List<MediaItem>,
    counters: QueueCounters,
    isPaused: Boolean,
    isIngesting: Boolean,
    outputFormat: OutputFormat,
    onOutputFormatChange: (OutputFormat) -> Unit,
    onPickPhotosAndVideos: () -> Unit,
    onPickFiles: () -> Unit,
    onPickHeicFile: () -> Unit,
    onPickFolder: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onConvertLinks: (String) -> Unit,
    onDropUris: (List<Uri>) -> Unit,
    onTogglePauseResume: () -> Unit,
    onRetryFailed: () -> Unit,
    onCopyAll: () -> Unit,
    onExportCsv: () -> Unit,
    onRequestClearAll: () -> Unit,
    onCopyLink: (String) -> Unit,
    onRetryItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onInspectItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("upload_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "drop_zone", contentType = "drop_zone") {
            DropZoneCard(
                isIngesting = isIngesting,
                onPickPhotosAndVideos = onPickPhotosAndVideos,
                onPickFiles = onPickFiles,
                onPickFolder = onPickFolder,
                onPasteFromClipboard = onPasteFromClipboard,
                onDropUris = onDropUris
            )
        }

        item(key = "heic_converter_card", contentType = "heic_converter") {
            HeicConverterCard(
                isIngesting = isIngesting,
                outputFormat = outputFormat,
                onOutputFormatChange = onOutputFormatChange,
                onPickHeicFile = onPickHeicFile,
                onConvertLinks = onConvertLinks
            )
        }

        item(key = "counters", contentType = "counters") {
            CounterStrip(counters = counters)
        }

        if (counters.total > 0) {
            item(key = "progress_and_actions", contentType = "controls") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OverallProgressCard(
                        counters = counters,
                        isPaused = isPaused
                    )
                    QueueActionToolbar(
                        counters = counters,
                        isPaused = isPaused,
                        onTogglePauseResume = onTogglePauseResume,
                        onRetryFailed = onRetryFailed,
                        onCopyAll = onCopyAll,
                        onExportCsv = onExportCsv,
                        onRequestClearAll = onRequestClearAll
                    )
                }
            }
        }

        if (items.isEmpty()) {
            item(key = "empty_queue", contentType = "empty_state") {
                EmptyQueueCard()
            }
        } else {
            item(key = "queue_header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Queue",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${items.size} ${if (items.size == 1) "file" else "files"}",
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(
                items = items,
                key = { it.id },
                contentType = { "queue_row" }
            ) { item ->
                QueueItemRow(
                    item = item,
                    onCopyLink = onCopyLink,
                    onRetry = { onRetryItem(item.id) },
                    onRemove = { onRemoveItem(item.id) },
                    onClick = { onInspectItem(item.id) }
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun DropZoneCard(
    isIngesting: Boolean,
    onPickPhotosAndVideos: () -> Unit,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onDropUris: (List<Uri>) -> Unit
) {
    val ext = LocalCatdropColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    var isDraggingOver by remember { mutableStateOf(false) }

    val dropTarget = remember(onDropUris) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isDraggingOver = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isDraggingOver = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isDraggingOver = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDraggingOver = false
                val clipData: ClipData = event.toAndroidDragEvent().clipData ?: return false
                val uris = buildList {
                    for (i in 0 until clipData.itemCount) {
                        clipData.getItemAt(i)?.uri?.let { add(it) }
                    }
                }
                if (uris.isNotEmpty()) {
                    onDropUris(uris)
                    return true
                }
                return false
            }
        }
    }

    val borderColor = if (isDraggingOver) primaryColor else ext.borderStrong
    val containerBg = if (isDraggingOver) ext.accentTint else ext.surfaceMuted

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CatdropRadius)
            .background(containerBg)
            .dragAndDropTarget(
                shouldStartDragAndDrop = { true },
                target = dropTarget
            )
            .drawBehind {
                val strokeWidth = if (isDraggingOver) 2.dp.toPx() else 1.25.dp.toPx()
                val dashLength = 6.dp.toPx()
                val gapLength = 5.dp.toPx()
                val radius = 10.dp.toPx()
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLength, gapLength), 0f)
                    )
                )
            }
            .clickable(enabled = !isIngesting, onClick = onPickFiles)
            .padding(24.dp)
            .testTag("upload_drop_zone")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CatdropRadius)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, ext.border, CatdropRadius),
                contentAlignment = Alignment.Center
            ) {
                if (isIngesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = primaryColor
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.CloudUpload,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isIngesting) "Preparing files..." else stringResource(R.string.drop_zone_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.drop_zone_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "HEIC, TIFF, BMP, and AVIF convert automatically before upload.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CatdropPrimaryButton(
                    text = stringResource(R.string.action_select_media),
                    icon = Icons.Outlined.PhotoLibrary,
                    enabled = !isIngesting,
                    onClick = onPickPhotosAndVideos,
                    testTag = "select_media_button"
                )
                CatdropSecondaryButton(
                    text = stringResource(R.string.action_select_files),
                    icon = Icons.Outlined.InsertDriveFile,
                    enabled = !isIngesting,
                    onClick = onPickFiles,
                    testTag = "select_files_button"
                )
                CatdropSecondaryButton(
                    text = stringResource(R.string.action_select_folder),
                    icon = Icons.Outlined.FolderOpen,
                    enabled = !isIngesting,
                    onClick = onPickFolder,
                    testTag = "select_folder_button"
                )
                CatdropSecondaryButton(
                    text = stringResource(R.string.action_paste),
                    icon = Icons.Outlined.ContentPaste,
                    enabled = !isIngesting,
                    onClick = onPasteFromClipboard,
                    testTag = "paste_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeicConverterCard(
    isIngesting: Boolean,
    outputFormat: OutputFormat,
    onOutputFormatChange: (OutputFormat) -> Unit,
    onPickHeicFile: () -> Unit,
    onConvertLinks: (String) -> Unit
) {
    val ext = LocalCatdropColors.current
    var linkText by remember { mutableStateOf("") }

    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("heic_converter_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Transform,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "HEIF / HEIC to JPG or PNG link",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = "Upload a HEIF/HEIC file or paste a direct file link to convert it and get a Catbox JPG or PNG link.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Output",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutputFormat.entries.forEach { format ->
                    val selected = format == outputFormat
                    Surface(
                        onClick = { onOutputFormatChange(format) },
                        shape = CatdropRadius,
                        color = if (selected) MaterialTheme.colorScheme.primary else ext.surfaceMuted,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else ext.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("heic_output_${format.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = format.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = linkText,
                onValueChange = { linkText = it },
                singleLine = true,
                enabled = !isIngesting,
                placeholder = {
                    Text(
                        text = "https://example.com/photo.heic",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = "HEIF or HEIC URL",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (linkText.isNotEmpty()) {
                        IconButton(
                            onClick = { linkText = "" },
                            modifier = Modifier.testTag("clear_heic_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear link",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = GeistMonoFontFamily
                ),
                shape = CatdropRadius,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = ext.border,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("heic_link_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CatdropPrimaryButton(
                    text = "Convert link",
                    icon = Icons.Outlined.Link,
                    enabled = !isIngesting && linkText.isNotBlank(),
                    onClick = {
                        val submitted = linkText.trim()
                        if (submitted.isNotEmpty()) {
                            onConvertLinks(submitted)
                            linkText = ""
                        }
                    },
                    testTag = "convert_link_button"
                )
                CatdropSecondaryButton(
                    text = "Pick HEIC / HEIF file",
                    icon = Icons.Outlined.InsertDriveFile,
                    enabled = !isIngesting,
                    onClick = onPickHeicFile,
                    testTag = "pick_heic_file_button"
                )
            }
        }
    }
}

@Composable
private fun CounterStrip(counters: QueueCounters) {
    val ext = LocalCatdropColors.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val useTwoByTwo = maxWidth < 420.dp
        if (useTwoByTwo) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CounterCard(
                        label = "Uploaded",
                        value = counters.uploaded,
                        accentColor = ext.success,
                        modifier = Modifier.weight(1f),
                        testTag = "counter_uploaded"
                    )
                    CounterCard(
                        label = "Queued",
                        value = counters.queued,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        testTag = "counter_queued"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CounterCard(
                        label = "Failed",
                        value = counters.failed,
                        accentColor = if (counters.failed > 0) ext.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        testTag = "counter_failed"
                    )
                    CounterCard(
                        label = "Total",
                        value = counters.total,
                        accentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        testTag = "counter_total"
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CounterCard(
                    label = "Uploaded",
                    value = counters.uploaded,
                    accentColor = ext.success,
                    modifier = Modifier.weight(1f),
                    testTag = "counter_uploaded"
                )
                CounterCard(
                    label = "Queued",
                    value = counters.queued,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    testTag = "counter_queued"
                )
                CounterCard(
                    label = "Failed",
                    value = counters.failed,
                    accentColor = if (counters.failed > 0) ext.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    testTag = "counter_failed"
                )
                CounterCard(
                    label = "Total",
                    value = counters.total,
                    accentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    testTag = "counter_total"
                )
            }
        }
    }
}

@Composable
private fun CounterCard(
    label: String,
    value: Int,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val ext = LocalCatdropColors.current
    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value.toString(),
                style = TabularNumberStyle.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 26.sp
                ),
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OverallProgressCard(
    counters: QueueCounters,
    isPaused: Boolean
) {
    val ext = LocalCatdropColors.current
    val percent = (counters.overallProgress * 100f).toInt()
    val statusText = when {
        isPaused && counters.active > 0 -> "Pausing (${counters.active} finishing)"
        isPaused && counters.queued > 0 -> "Paused"
        counters.active > 0 -> "Uploading (${counters.active} active)"
        counters.queued > 0 -> "Queued"
        counters.failed > 0 && counters.uploaded == 0 -> "Completed with errors"
        counters.failed > 0 -> "Done (${counters.failed} failed)"
        else -> "All uploads complete"
    }

    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overall_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$percent% (${counters.uploaded}/${counters.total})",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { counters.overallProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = ext.surfaceSubtle,
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueActionToolbar(
    counters: QueueCounters,
    isPaused: Boolean,
    onTogglePauseResume: () -> Unit,
    onRetryFailed: () -> Unit,
    onCopyAll: () -> Unit,
    onExportCsv: () -> Unit,
    onRequestClearAll: () -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val canPauseOrResume = counters.queued > 0 || isPaused
        CatdropSecondaryButton(
            text = if (isPaused) stringResource(R.string.action_resume) else stringResource(R.string.action_pause),
            icon = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
            enabled = canPauseOrResume,
            onClick = onTogglePauseResume,
            testTag = "pause_resume_button"
        )
        CatdropSecondaryButton(
            text = if (counters.failed > 0) "Retry failed (${counters.failed})" else stringResource(R.string.action_retry_failed),
            icon = Icons.Outlined.Refresh,
            enabled = counters.failed > 0,
            onClick = onRetryFailed,
            testTag = "retry_failed_button"
        )
        CatdropSecondaryButton(
            text = stringResource(R.string.action_copy_all),
            icon = Icons.Outlined.ContentCopy,
            enabled = counters.uploaded > 0,
            onClick = onCopyAll,
            testTag = "copy_all_button"
        )
        CatdropSecondaryButton(
            text = stringResource(R.string.action_export_csv),
            icon = Icons.Outlined.Download,
            enabled = counters.total > 0,
            onClick = onExportCsv,
            testTag = "export_csv_button"
        )
        CatdropSecondaryButton(
            text = stringResource(R.string.action_clear_all),
            icon = Icons.Outlined.DeleteOutline,
            enabled = counters.total > 0,
            destructive = true,
            onClick = onRequestClearAll,
            testTag = "clear_all_button"
        )
    }
}

@Composable
private fun EmptyQueueCard() {
    val ext = LocalCatdropColors.current
    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_queue_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Your upload queue is empty",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Files added here are saved locally until uploaded to Catbox and resume automatically if you close the app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QueueItemRow(
    item: MediaItem,
    onCopyLink: (String) -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onClick: () -> Unit
) {
    val ext = LocalCatdropColors.current
    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CatdropRadius)
            .clickable(onClick = onClick)
            .testTag("queue_item_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MediaThumbnailBox(
                    item = item,
                    modifier = Modifier.size(48.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${item.mediaType.label} · ${formatFileSize(item.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(status = item.status)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.status == UploadStatus.UPLOADED && !item.remoteUrl.isNullOrBlank()) {
                        IconButton(
                            onClick = { onCopyLink(item.remoteUrl) },
                            modifier = Modifier.testTag("copy_link_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy link for ${item.fileName}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (item.status == UploadStatus.FAILED) {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag("retry_item_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Retry ${item.fileName}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("remove_item_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove ${item.fileName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            when (item.status) {
                UploadStatus.CONVERTING, UploadStatus.UPLOADING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { item.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = ext.surfaceSubtle,
                            strokeCap = StrokeCap.Round
                        )
                        Text(
                            text = if (item.status == UploadStatus.CONVERTING) {
                                "Converting"
                            } else {
                                "${(item.progress * 100f).toInt()}%"
                            },
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                UploadStatus.UPLOADED -> {
                    if (!item.remoteUrl.isNullOrBlank()) {
                        Surface(
                            color = ext.surfaceMuted,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, ext.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onCopyLink(item.remoteUrl) }
                        ) {
                            Text(
                                text = item.remoteUrl,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = GeistMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                UploadStatus.FAILED -> {
                    if (!item.errorMessage.isNullOrBlank()) {
                        Text(
                            text = item.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                UploadStatus.QUEUED -> Unit
            }
        }
    }
}
