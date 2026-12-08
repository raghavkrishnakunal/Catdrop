package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.OutputFormat
import com.example.data.model.ThemePreference
import com.example.ui.components.SectionDivider
import com.example.ui.theme.CatdropRadius
import com.example.ui.theme.GeistMonoFontFamily
import com.example.ui.theme.LocalCatdropColors
import com.example.ui.theme.TabularNumberStyle
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUserhashChange: (String) -> Unit,
    onParallelUploadsChange: (Int) -> Unit,
    onAutoRetryCountChange: (Int) -> Unit,
    onOutputFormatChange: (OutputFormat) -> Unit,
    onJpgQualityChange: (Int) -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalCatdropColors.current
    var userhashDraft by remember { mutableStateOf(settings.userhash) }
    var showHash by remember { mutableStateOf(false) }

    LaunchedEffect(settings.userhash) {
        if (settings.userhash != userhashDraft) {
            userhashDraft = settings.userhash
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "catbox_account") {
            SettingsCard(title = "Catbox account") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Userhash (optional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = userhashDraft,
                        onValueChange = {
                            userhashDraft = it
                            onUserhashChange(it)
                        },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Anonymous upload when blank",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textMuted
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = GeistMonoFontFamily
                        ),
                        visualTransformation = if (showHash) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showHash = !showHash },
                                modifier = Modifier.testTag("toggle_userhash_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showHash) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showHash) "Hide userhash" else "Show userhash",
                                    modifier = Modifier.size(18.dp)
                                )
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
                            .testTag("userhash_input")
                    )
                    Text(
                        text = "Sent only when non-empty. Stored locally on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "queue_settings") {
            SettingsCard(title = "Upload queue") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Parallel uploads",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${settings.parallelUploads}",
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        SegmentedOptionRow(
                            options = listOf(1, 2, 3, 4, 5),
                            selected = settings.parallelUploads,
                            labelFor = { it.toString() },
                            testTagPrefix = "parallel_",
                            onSelect = onParallelUploadsChange
                        )
                    }

                    SectionDivider(modifier = Modifier.fillMaxWidth())

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto-retry count",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${settings.autoRetryCount}",
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        SegmentedOptionRow(
                            options = listOf(0, 1, 2, 3, 4, 5),
                            selected = settings.autoRetryCount,
                            labelFor = { it.toString() },
                            testTagPrefix = "retry_count_",
                            onSelect = onAutoRetryCountChange
                        )
                    }

                    SectionDivider(modifier = Modifier.fillMaxWidth())

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Auto-start uploads",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Start uploading immediately when files are added.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoStart,
                            onCheckedChange = onAutoStartChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("auto_start_switch")
                        )
                    }
                }
            }
        }

        item(key = "conversion_settings") {
            SettingsCard(title = "Image conversion") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = "HEIC, HEIF, TIFF, BMP, and AVIF files are converted before upload. JPG, PNG, GIF, and WEBP are uploaded unchanged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Output format",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SegmentedOptionRow(
                            options = OutputFormat.entries,
                            selected = settings.outputFormat,
                            labelFor = { it.label },
                            testTagPrefix = "format_",
                            onSelect = onOutputFormatChange
                        )
                        Text(
                            text = when (settings.outputFormat) {
                                OutputFormat.AUTO -> "Auto keeps PNG when transparency is detected, otherwise JPG."
                                OutputFormat.JPG -> "Always converts eligible formats to JPG."
                                OutputFormat.PNG -> "Always converts eligible formats to lossless PNG."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SectionDivider(modifier = Modifier.fillMaxWidth())

                    val jpgEnabled = settings.outputFormat != OutputFormat.PNG
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "JPG quality",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (jpgEnabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    ext.textMuted
                                }
                            )
                            Text(
                                text = "${settings.jpgQuality}%",
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                color = if (jpgEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    ext.textMuted
                                }
                            )
                        }
                        Slider(
                            value = settings.jpgQuality.toFloat(),
                            onValueChange = { onJpgQualityChange(it.roundToInt()) },
                            valueRange = 50f..100f,
                            enabled = jpgEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = ext.surfaceSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("jpg_quality_slider")
                        )
                    }
                }
            }
        }

        item(key = "appearance_settings") {
            SettingsCard(title = "Appearance") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SegmentedOptionRow(
                        options = ThemePreference.entries,
                        selected = settings.theme,
                        labelFor = { it.label },
                        testTagPrefix = "theme_",
                        onSelect = onThemeChange
                    )
                }
            }
        }

        item(key = "settings_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val ext = LocalCatdropColors.current
    Surface(
        shape = CatdropRadius,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
private fun <T> SegmentedOptionRow(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    testTagPrefix: String,
    onSelect: (T) -> Unit
) {
    val ext = LocalCatdropColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Surface(
                onClick = { onSelect(option) },
                shape = CatdropRadius,
                color = if (isSelected) MaterialTheme.colorScheme.primary else ext.surfaceMuted,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else ext.border
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("$testTagPrefix${labelFor(option).lowercase()}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = labelFor(option),
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
