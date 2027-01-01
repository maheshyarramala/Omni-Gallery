package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.LockMethod
import com.example.data.prefs.MediaSortOrder
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ThumbnailSize
import com.example.security.AppLockManager
import com.example.ui.GalleryViewModel
import com.example.ui.components.formatDateTime
import com.example.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: GalleryViewModel,
    onOpenRecycleBin: () -> Unit,
    onOpenPrivateVault: () -> Unit,
    onOpenHiddenFolders: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenAiHub: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenCleaner: () -> Unit,
    onSetupLock: (LockMethod) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recycleItems by viewModel.recycleBinItems.collectAsStateWithLifecycle()
    val privateItems by viewModel.privateVaultItems.collectAsStateWithLifecycle()
    val tags by viewModel.tagsWithCounts.collectAsStateWithLifecycle()

    var showAboutDialog by remember { mutableStateOf(false) }
    var showLockChoiceDialog by remember { mutableStateOf(false) }
    val bioAvailable = remember { AppLockManager.isBiometricAvailable(context) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_list")
        ) {
            // Appearance
            item {
                SettingsSection("Appearance", Icons.Outlined.Palette) {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            ) {
                                Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1)
                            }
                        }
                    }

                    SettingsToggleRow(
                        title = "Dynamic colors (Material You)",
                        subtitle = "Match wallpaper palette on Android 12+",
                        checked = settings.dynamicColors,
                        onCheckedChange = { viewModel.setDynamicColors(it) }
                    )

                    if (!settings.dynamicColors) {
                        Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            AccentPreset.entries.forEach { preset ->
                                val c = parseHexColor(preset.primaryHex)
                                val active = settings.accentPreset == preset
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (active) 2.5.dp else 0.dp,
                                            color = if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setAccentPreset(preset) }
                                ) {
                                    if (active) Icon(Icons.Filled.Check, contentDescription = preset.displayName, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Grid & Sorting
            item {
                SettingsSection("Gallery Layout & Sorting", Icons.Outlined.GridView) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Grid columns: ${settings.gridColumns}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    }
                    Slider(
                        value = settings.gridColumns.toFloat(),
                        onValueChange = { viewModel.setGridColumns(it.toInt()) },
                        valueRange = 2f..6f,
                        steps = 3
                    )

                    Text("Thumbnail size", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThumbnailSize.entries.forEach { size ->
                            FilterChip(
                                selected = settings.thumbnailSize == size,
                                onClick = { viewModel.setThumbnailSize(size) },
                                label = { Text(size.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Text("Default sorting", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        MediaSortOrder.entries.forEach { order ->
                            FilterChip(
                                selected = settings.sortOrder == order,
                                onClick = { viewModel.setSortOrder(order) },
                                label = {
                                    Text(
                                        when (order) {
                                            MediaSortOrder.NEWEST -> "Newest"
                                            MediaSortOrder.OLDEST -> "Oldest"
                                            MediaSortOrder.NAME_ASC -> "Name A–Z"
                                            MediaSortOrder.NAME_DESC -> "Name Z–A"
                                            MediaSortOrder.SIZE_DESC -> "Largest"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "Group photos by date",
                        subtitle = "Show Today, Yesterday, and date headers",
                        checked = settings.groupByDate,
                        onCheckedChange = { viewModel.setGroupByDate(it) }
                    )
                    SettingsToggleRow(
                        title = "Show videos in main grid",
                        subtitle = "Display video items alongside photos",
                        checked = settings.showVideosInMainGrid,
                        onCheckedChange = { viewModel.setShowVideosInMainGrid(it) }
                    )
                }
            }

            // Privacy & Security
            item {
                SettingsSection("Privacy & Security", Icons.Outlined.Security) {
                    SettingsNavRow(
                        icon = Icons.Outlined.Lock,
                        title = "App Lock",
                        subtitle = if (settings.appLockEnabled) {
                            "Enabled (${settings.lockMethod.name})"
                        } else "Disabled — tap to configure PIN or Pattern",
                        onClick = { showLockChoiceDialog = true }
                    )
                    if (settings.appLockEnabled && bioAvailable) {
                        SettingsToggleRow(
                            title = "Biometric unlock",
                            subtitle = "Use fingerprint or face to unlock",
                            checked = settings.biometricEnabled,
                            onCheckedChange = { viewModel.setBiometricEnabled(it) }
                        )
                    }
                    SettingsNavRow(
                        icon = Icons.Outlined.Fingerprint,
                        title = "Private Vault",
                        subtitle = "${privateItems.size} locked photo${if (privateItems.size == 1) "" else "s"} / video${if (privateItems.size == 1) "" else "s"}",
                        onClick = onOpenPrivateVault,
                        testTag = "settings_private_vault_row"
                    )
                    SettingsNavRow(
                        icon = Icons.Outlined.FolderOff,
                        title = "Hidden & excluded folders",
                        subtitle = "Manage folder visibility in gallery",
                        onClick = onOpenHiddenFolders,
                        testTag = "settings_hidden_folders_row"
                    )
                    SettingsToggleRow(
                        title = "Remove EXIF before sharing by default",
                        subtitle = "Protects GPS location & camera metadata",
                        checked = settings.stripExifOnShare,
                        onCheckedChange = { viewModel.setStripExifOnShare(it) }
                    )
                }
            }

            // Offline AI & Smart Tools
            item {
                SettingsSection("Offline AI & Smart Tools", Icons.Outlined.AutoAwesome) {
                    SettingsNavRow(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "Offline AI Studio",
                        subtitle = "Smart search, OCR, auto labels, indexing & ONNX models",
                        onClick = onOpenAiHub,
                        testTag = "settings_ai_hub_row"
                    )
                    SettingsNavRow(
                        icon = Icons.Outlined.Face,
                        title = "People & Face Grouping",
                        subtitle = "Opt-in on-device albums with encrypted descriptors",
                        onClick = onOpenPeople,
                        testTag = "settings_people_row"
                    )
                    SettingsNavRow(
                        icon = Icons.Outlined.CleaningServices,
                        title = "AI Gallery Cleaner",
                        subtitle = "Duplicates, similar shots, blur & large file cleanup",
                        onClick = onOpenCleaner,
                        testTag = "settings_cleaner_row"
                    )
                }
            }

            // Recycle Bin & Tags & Editor
            item {
                SettingsSection("Tools & Library", Icons.Outlined.PhotoFilter) {
                    SettingsNavRow(
                        icon = Icons.Outlined.DeleteSweep,
                        title = "Recycle Bin",
                        subtitle = "${recycleItems.size} recently deleted item${if (recycleItems.size == 1) "" else "s"}",
                        onClick = onOpenRecycleBin,
                        testTag = "settings_recycle_bin_row"
                    )
                    SettingsToggleRow(
                        title = "Enable Recycle Bin",
                        subtitle = "Keep deleted items for 30 days before permanent removal",
                        checked = settings.recycleBinEnabled,
                        onCheckedChange = { viewModel.setRecycleBinEnabled(it) }
                    )
                    SettingsNavRow(
                        icon = Icons.Outlined.Label,
                        title = "Smart Tag Management",
                        subtitle = "${tags.size} custom tag${if (tags.size == 1) "" else "s"} stored offline",
                        onClick = onOpenTags
                    )
                    SettingsToggleRow(
                        title = "Smart tag suggestions",
                        subtitle = "Suggest recently used tags when tagging photos",
                        checked = settings.smartTagSuggestions,
                        onCheckedChange = { viewModel.setSmartTagSuggestions(it) }
                    )
                    Text("Editor save format", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("JPEG", "PNG", "WEBP").forEach { fmt ->
                            FilterChip(
                                selected = settings.editorFormat == fmt,
                                onClick = { viewModel.setEditorFormat(fmt) },
                                label = { Text(fmt) }
                            )
                        }
                    }
                    Text("Editor export quality: ${settings.editorQuality}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.editorQuality.toFloat(),
                        onValueChange = { viewModel.setEditorQuality(it.toInt()) },
                        valueRange = 60f..100f
                    )
                    SettingsNavRow(
                        icon = Icons.Outlined.Refresh,
                        title = "Rescan device media",
                        subtitle = if (settings.lastScanTimestamp > 0) "Last scan: ${formatDateTime(settings.lastScanTimestamp)}" else "Refresh MediaStore index",
                        onClick = {
                            viewModel.rescanMedia()
                            viewModel.emitMessage("Rescanning device media…")
                        }
                    )
                }
            }

            // About
            item {
                SettingsSection("About", Icons.Outlined.Info) {
                    SettingsNavRow(
                        icon = Icons.Outlined.Info,
                        title = "Omni Gallery v1.0",
                        subtitle = "Offline-first • Zero ads • Zero cloud • Smart Photo Tags",
                        onClick = { showAboutDialog = true }
                    )
                }
            }
        }
    }

    if (showLockChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showLockChoiceDialog = false },
            title = { Text("App & Vault Lock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose how to protect your app and Private Vault:")
                    Button(
                        onClick = {
                            showLockChoiceDialog = false
                            onSetupLock(LockMethod.PIN)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Set PIN Lock") }
                    Button(
                        onClick = {
                            showLockChoiceDialog = false
                            onSetupLock(LockMethod.PATTERN)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Set Pattern Lock") }
                    if (settings.appLockEnabled) {
                        TextButton(
                            onClick = {
                                showLockChoiceDialog = false
                                viewModel.configureLock(LockMethod.NONE, "", false)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Disable App Lock", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showLockChoiceDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Omni Gallery") },
            text = {
                Text(
                    "Version 1.0\n\nA fast, offline-first Android photo & video gallery inspired by Fossify Gallery, featuring Smart Multi-Tag organization, instant AND/OR tag search, built-in photo editing, Media3 video playback, EXIF inspection & stripping, Recycle Bin, and PIN/Pattern/Biometric Private Vault.\n\n100% of your media and tags stay on your device."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
