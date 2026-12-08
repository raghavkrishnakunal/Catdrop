package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.QueueCounters
import com.example.ui.components.CatdropPrimaryButton
import com.example.ui.components.SectionDivider
import com.example.ui.screens.AllMediaScreen
import com.example.ui.screens.MediaDetailSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.CatdropRadius
import com.example.ui.theme.CatdropTheme
import com.example.ui.theme.LocalCatdropColors
import com.example.ui.theme.TabularNumberStyle
import com.example.upload.CsvExporter

@Composable
fun CatdropApp(
    viewModel: CatdropViewModel
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val filteredMedia by viewModel.filteredMediaItems.collectAsStateWithLifecycle()
    val counters by viewModel.counters.collectAsStateWithLifecycle()
    val isPaused by viewModel.isPaused.collectAsStateWithLifecycle()
    val isIngesting by viewModel.isIngesting.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val showClearDialog by viewModel.showClearAllDialog.collectAsStateWithLifecycle()
    val inspectedItem by viewModel.inspectedItem.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.ingestUris(uris)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.ingestUris(uris)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.ingestFolder(treeUri)
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { targetUri ->
        if (targetUri != null) {
            val csv = viewModel.generateCsvContent()
            val ok = runCatching {
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            viewModel.notifyMessage(if (ok) "Exported CSV." else "Could not save CSV file.")
        }
    }

    fun copyToClipboard(text: String, successMsg: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Catdrop links", text))
        viewModel.notifyMessage(successMsg)
    }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            viewModel.notifyMessage("Clipboard has no media or link to paste.")
            return
        }
        val uris = buildList {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { add(it) }
            }
        }
        if (uris.isNotEmpty()) {
            viewModel.ingestUris(uris)
            return
        }
        val textContent = buildString {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.coerceToText(context)?.toString()?.let {
                    if (it.isNotBlank()) append(it).append('\n')
                }
            }
        }.trim()
        if (textContent.contains("http://", ignoreCase = true) ||
            textContent.contains("https://", ignoreCase = true)
        ) {
            viewModel.ingestUrls(textContent)
        } else {
            viewModel.notifyMessage("Copy an image, video, audio file, or direct HEIF/HEIC link to paste.")
        }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.notifyMessage("No browser available to open link.")
        }
    }

    BackHandler(enabled = mediaState.isSelectionMode || currentTab != CatdropTab.UPLOAD) {
        when {
            mediaState.isSelectionMode -> viewModel.clearSelection()
            currentTab != CatdropTab.UPLOAD -> viewModel.selectTab(CatdropTab.UPLOAD)
        }
    }

    CatdropTheme(themePreference = settings.theme) {
        val ext = LocalCatdropColors.current

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isWideScreen = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = CatdropRadius,
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        )
                    }
                },
                bottomBar = {
                    if (!isWideScreen) {
                        CatdropBottomBar(
                            currentTab = currentTab,
                            counters = counters,
                            onSelectTab = viewModel::selectTab
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        CatdropSidebar(
                            currentTab = currentTab,
                            counters = counters,
                            isPaused = isPaused,
                            onSelectTab = viewModel::selectTab
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 960.dp)
                        ) {
                            CatdropHeader(
                                currentTab = currentTab,
                                counters = counters,
                                isPaused = isPaused,
                                showBrand = !isWideScreen
                            )
                            SectionDivider(modifier = Modifier.fillMaxWidth())

                            Box(modifier = Modifier.weight(1f)) {
                                when (currentTab) {
                                    CatdropTab.UPLOAD -> UploadScreen(
                                        items = items,
                                        counters = counters,
                                        isPaused = isPaused,
                                        isIngesting = isIngesting,
                                        outputFormat = settings.outputFormat,
                                        onOutputFormatChange = viewModel::updateOutputFormat,
                                        onPickPhotosAndVideos = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        },
                                        onPickFiles = {
                                            documentPickerLauncher.launch(arrayOf("image/*", "video/*", "audio/*"))
                                        },
                                        onPickHeicFile = {
                                            documentPickerLauncher.launch(
                                                arrayOf("image/heic", "image/heif", "image/*")
                                            )
                                        },
                                        onPickFolder = { folderPickerLauncher.launch(null) },
                                        onPasteFromClipboard = ::pasteFromClipboard,
                                        onConvertLinks = viewModel::ingestUrls,
                                        onDropUris = viewModel::ingestUris,
                                        onTogglePauseResume = viewModel::togglePauseResume,
                                        onRetryFailed = viewModel::retryFailed,
                                        onCopyAll = {
                                            val links = viewModel.getAllUploadedLinksText()
                                            if (links != null) {
                                                copyToClipboard(links, "Copied ${counters.uploaded} links.")
                                            }
                                        },
                                        onExportCsv = {
                                            csvExportLauncher.launch(CsvExporter.suggestedFileName())
                                        },
                                        onRequestClearAll = viewModel::requestClearAll,
                                        onCopyLink = { url -> copyToClipboard(url, "Link copied.") },
                                        onRetryItem = viewModel::retrySingle,
                                        onRemoveItem = viewModel::removeItem,
                                        onInspectItem = viewModel::inspectItem
                                    )
                                    CatdropTab.MEDIA -> AllMediaScreen(
                                        items = filteredMedia,
                                        totalItemCount = items.size,
                                        mediaState = mediaState,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onTypeFilterChange = viewModel::updateTypeFilter,
                                        onToggleSelectionMode = viewModel::toggleSelectionMode,
                                        onToggleItemSelected = viewModel::toggleItemSelected,
                                        onSelectAllVisible = viewModel::selectAllVisible,
                                        onClearSelection = viewModel::clearSelection,
                                        onCopySelected = {
                                            val links = viewModel.getSelectedUploadedLinksText()
                                            if (links != null) {
                                                val count = links.lines().size
                                                copyToClipboard(links, "Copied $count selected ${if (count == 1) "link" else "links"}.")
                                            }
                                        },
                                        onDeleteSelected = viewModel::deleteSelected,
                                        onCopyLink = { url -> copyToClipboard(url, "Link copied.") },
                                        onInspectItem = viewModel::inspectItem,
                                        onGoToUpload = { viewModel.selectTab(CatdropTab.UPLOAD) }
                                    )
                                    CatdropTab.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        onUserhashChange = viewModel::updateUserhash,
                                        onParallelUploadsChange = viewModel::updateParallelUploads,
                                        onAutoRetryCountChange = viewModel::updateAutoRetryCount,
                                        onOutputFormatChange = viewModel::updateOutputFormat,
                                        onJpgQualityChange = viewModel::updateJpgQuality,
                                        onAutoStartChange = viewModel::updateAutoStart,
                                        onThemeChange = viewModel::updateTheme
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showClearDialog) {
            AlertDialog(
                onDismissRequest = viewModel::dismissClearAll,
                shape = CatdropRadius,
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = stringResource(R.string.clear_dialog_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.clear_dialog_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = viewModel::dismissClearAll,
                        modifier = Modifier.testTag("clear_dialog_cancel")
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                },
                confirmButton = {
                    CatdropPrimaryButton(
                        text = stringResource(R.string.clear_dialog_confirm),
                        onClick = viewModel::confirmClearAll,
                        testTag = "clear_dialog_confirm"
                    )
                }
            )
        }

        val detail = inspectedItem
        if (detail != null) {
            MediaDetailSheet(
                item = detail,
                onDismiss = { viewModel.inspectItem(null) },
                onCopyLink = { url -> copyToClipboard(url, "Link copied.") },
                onOpenLink = ::openExternalUrl,
                onRetry = viewModel::retrySingle,
                onRemove = viewModel::removeItem
            )
        }
    }
}

@Composable
private fun CatdropHeader(
    currentTab: CatdropTab,
    counters: QueueCounters,
    isPaused: Boolean,
    showBrand: Boolean
) {
    val ext = LocalCatdropColors.current
    val progressBadgeText = buildProgressSummary(counters, isPaused)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (showBrand) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudUpload,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = if (showBrand) "Catdrop · ${currentTab.label}" else currentTab.label,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (progressBadgeText != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isPaused) ext.neutralBg else ext.accentTint,
                border = BorderStroke(1.dp, if (isPaused) ext.border else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.testTag("header_progress_badge")
            ) {
                Text(
                    text = progressBadgeText,
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                    color = if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CatdropSidebar(
    currentTab: CatdropTab,
    counters: QueueCounters,
    isPaused: Boolean,
    onSelectTab: (CatdropTab) -> Unit
) {
    val ext = LocalCatdropColors.current
    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(204.dp)
                .fillMaxHeight()
                .background(ext.surfaceMuted)
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudUpload,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "Catdrop",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            CatdropTab.entries.forEach { tab ->
                val selected = tab == currentTab
                SidebarNavItem(
                    tab = tab,
                    selected = selected,
                    badgeCount = when (tab) {
                        CatdropTab.UPLOAD -> counters.queued
                        CatdropTab.MEDIA -> counters.total
                        CatdropTab.SETTINGS -> 0
                    },
                    onClick = { onSelectTab(tab) }
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            val summary = buildProgressSummary(counters, isPaused)
            if (summary != null) {
                Surface(
                    shape = CatdropRadius,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(ext.border)
        )
    }
}

@Composable
private fun SidebarNavItem(
    tab: CatdropTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val ext = LocalCatdropColors.current
    val bg = if (selected) ext.accentTint else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CatdropRadius)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("nav_${tab.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = tabIcon(tab),
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (badgeCount > 0) {
            Text(
                text = badgeCount.toString(),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = fg
            )
        }
    }
}

@Composable
private fun CatdropBottomBar(
    currentTab: CatdropTab,
    counters: QueueCounters,
    onSelectTab: (CatdropTab) -> Unit
) {
    val ext = LocalCatdropColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SectionDivider(modifier = Modifier.fillMaxWidth())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CatdropTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val bg = if (selected) ext.accentTint else Color.Transparent
                    val badgeCount = when (tab) {
                        CatdropTab.UPLOAD -> counters.queued
                        CatdropTab.MEDIA -> counters.total
                        CatdropTab.SETTINGS -> 0
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(CatdropRadius)
                            .background(bg)
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 6.dp)
                            .testTag("nav_${tab.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = tabIcon(tab),
                                contentDescription = tab.label,
                                tint = fg,
                                modifier = Modifier.size(18.dp)
                            )
                            if (badgeCount > 0) {
                                Text(
                                    text = badgeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                    color = fg
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: CatdropTab): ImageVector = when (tab) {
    CatdropTab.UPLOAD -> Icons.Outlined.CloudUpload
    CatdropTab.MEDIA -> Icons.Outlined.GridView
    CatdropTab.SETTINGS -> Icons.Outlined.Settings
}

private fun buildProgressSummary(counters: QueueCounters, isPaused: Boolean): String? {
    if (counters.total == 0) return null
    val percent = (counters.overallProgress * 100f).toInt()
    return when {
        isPaused && counters.queued > 0 -> "Paused · ${counters.uploaded}/${counters.total}"
        counters.active > 0 || counters.queued > 0 -> "$percent% · ${counters.uploaded}/${counters.total}"
        else -> null
    }
}
