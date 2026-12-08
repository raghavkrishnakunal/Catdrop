package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MediaItem
import com.example.data.model.UploadStatus
import com.example.ui.MediaScreenState
import com.example.ui.MediaTypeFilter
import com.example.ui.components.CatdropPrimaryButton
import com.example.ui.components.CatdropSecondaryButton
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.StatusPill
import com.example.ui.theme.CatdropRadius
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalCatdropColors
import com.example.ui.theme.TabularNumberStyle
import com.example.upload.formatFileSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AllMediaScreen(
    items: List<MediaItem>,
    totalItemCount: Int,
    mediaState: MediaScreenState,
    onSearchQueryChange: (String) -> Unit,
    onTypeFilterChange: (MediaTypeFilter) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onToggleItemSelected: (String) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onCopySelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCopyLink: (String) -> Unit,
    onInspectItem: (String) -> Unit,
    onGoToUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCatdropColors.current
    val selectedUploadedCount = items.count {
        it.id in mediaState.selectedIds && it.status == UploadStatus.UPLOADED && !it.remoteUrl.isNullOrBlank()
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 152.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("all_media_grid"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "search_and_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = mediaState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Search by file name or URL",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textMuted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search media",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (mediaState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.testTag("clear_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = CatdropRadius,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = ext.border,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MediaTypeFilter.entries.forEach { filter ->
                        val selected = mediaState.typeFilter == filter
                        FilterPillButton(
                            label = filter.label,
                            selected = selected,
                            onClick = { onTypeFilterChange(filter) },
                            testTag = "filter_${filter.name.lowercase()}"
                        )
                    }

                    FilterPillButton(
                        label = if (mediaState.isSelectionMode) "Cancel select" else "Select",
                        selected = mediaState.isSelectionMode,
                        onClick = onToggleSelectionMode,
                        enabled = items.isNotEmpty() || mediaState.isSelectionMode,
                        testTag = "toggle_select_mode_button"
                    )
                }

                if (mediaState.isSelectionMode) {
                    Surface(
                        shape = CatdropRadius,
                        color = ext.accentTint,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("selection_toolbar")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${mediaState.selectedIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "$selectedUploadedCount with links",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CatdropSecondaryButton(
                                    text = "Select all",
                                    icon = Icons.Outlined.SelectAll,
                                    enabled = items.isNotEmpty(),
                                    onClick = onSelectAllVisible,
                                    testTag = "select_all_visible_button"
                                )
                                CatdropPrimaryButton(
                                    text = stringResource(R.string.action_copy_selected),
                                    icon = Icons.Outlined.ContentCopy,
                                    enabled = selectedUploadedCount > 0,
                                    onClick = onCopySelected,
                                    testTag = "copy_selected_button"
                                )
                                CatdropSecondaryButton(
                                    text = "Remove",
                                    icon = Icons.Outlined.DeleteOutline,
                                    destructive = true,
                                    enabled = mediaState.selectedIds.isNotEmpty(),
                                    onClick = onDeleteSelected,
                                    testTag = "delete_selected_button"
                                )
                                CatdropSecondaryButton(
                                    text = "Done",
                                    onClick = onClearSelection,
                                    testTag = "done_selection_button"
                                )
                            }
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "empty_media") {
                Surface(
                    shape = CatdropRadius,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_media_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (totalItemCount == 0) "No media yet" else "No matching files",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (totalItemCount == 0) {
                                "Add images, videos, or audio from the Upload tab to see them here."
                            } else {
                                "Try a different search query or clear the type filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (totalItemCount == 0) {
                            CatdropPrimaryButton(
                                text = "Go to Upload",
                                onClick = onGoToUpload,
                                testTag = "empty_media_go_upload"
                            )
                        } else {
                            CatdropSecondaryButton(
                                text = "Reset filters",
                                onClick = {
                                    onSearchQueryChange("")
                                    onTypeFilterChange(MediaTypeFilter.ALL)
                                },
                                testTag = "reset_filters_button"
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = items,
                key = { it.id },
                contentType = { "media_grid_card" }
            ) { item ->
                val isSelected = item.id in mediaState.selectedIds
                MediaGridCard(
                    item = item,
                    isSelectionMode = mediaState.isSelectionMode,
                    isSelected = isSelected,
                    onClick = {
                        if (mediaState.isSelectionMode) {
                            onToggleItemSelected(item.id)
                        } else {
                            onInspectItem(item.id)
                        }
                    },
                    onLongClick = { onToggleItemSelected(item.id) },
                    onCopyLink = onCopyLink
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }, key = "grid_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FilterPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    testTag: String
) {
    val ext = LocalCatdropColors.current
    val bg = when {
        !enabled -> ext.surfaceMuted
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        !enabled -> ext.textMuted
        selected -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else ext.border

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CatdropRadius,
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridCard(
    item: MediaItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopyLink: (String) -> Unit
) {
    val ext = LocalCatdropColors.current
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else ext.border
    val borderWidth = if (isSelected) 2.dp else 1.dp

    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(borderWidth, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CatdropRadius)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("media_card_${item.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                MediaThumbnailBox(
                    item = item,
                    modifier = Modifier.fillMaxWidth()
                )

                StatusPill(
                    status = item.status,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )

                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                            .border(1.dp, borderColor, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                if (!isSelectionMode && item.status == UploadStatus.UPLOADED && !item.remoteUrl.isNullOrBlank()) {
                    IconButton(
                        onClick = { onCopyLink(item.remoteUrl) },
                        modifier = Modifier.testTag("grid_copy_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy link for ${item.fileName}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaDetailSheet(
    item: MediaItem,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val ext = LocalCatdropColors.current
    val dateFormatter = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US)
    val dateText = dateFormatter.format(Date(item.uploadedAt ?: item.createdAt))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MediaThumbnailBox(
                    item = item,
                    modifier = Modifier.size(64.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(status = item.status)
                        Text(
                            text = "${item.mediaType.label} · ${formatFileSize(item.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        color = ext.textMuted
                    )
                }
            }

            if (!item.remoteUrl.isNullOrBlank()) {
                Surface(
                    shape = CatdropRadius,
                    color = ext.surfaceMuted,
                    border = BorderStroke(1.dp, ext.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.remoteUrl,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = GeistMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (item.status == UploadStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = CatdropRadius,
                    color = ext.errorBg,
                    border = BorderStroke(1.dp, ext.error.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!item.remoteUrl.isNullOrBlank()) {
                    CatdropPrimaryButton(
                        text = "Copy link",
                        icon = Icons.Outlined.ContentCopy,
                        onClick = { onCopyLink(item.remoteUrl) },
                        testTag = "sheet_copy_link_button"
                    )
                    CatdropSecondaryButton(
                        text = "Open",
                        icon = Icons.Outlined.OpenInNew,
                        onClick = { onOpenLink(item.remoteUrl) },
                        testTag = "sheet_open_link_button"
                    )
                }
                if (item.status == UploadStatus.FAILED) {
                    CatdropPrimaryButton(
                        text = "Retry upload",
                        icon = Icons.Outlined.Refresh,
                        onClick = {
                            onRetry(item.id)
                            onDismiss()
                        },
                        testTag = "sheet_retry_button"
                    )
                }
                CatdropSecondaryButton(
                    text = "Remove",
                    icon = Icons.Outlined.DeleteOutline,
                    destructive = true,
                    onClick = {
                        onRemove(item.id)
                        onDismiss()
                    },
                    testTag = "sheet_remove_button"
                )
            }
        }
    }
}
