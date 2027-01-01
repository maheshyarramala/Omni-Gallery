package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiModelsCatalog
import com.example.data.db.AiModelEntity
import com.example.ui.AiViewModel
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatFileSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHubScreen(
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenCleaner: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val settings by aiViewModel.aiSettings.collectAsStateWithLifecycle()
    val status by aiViewModel.workStatus.collectAsStateWithLifecycle()
    val publicCount by aiViewModel.publicMediaCount.collectAsStateWithLifecycle()
    val ocrIndexed by aiViewModel.ocrIndexedCount.collectAsStateWithLifecycle()
    val ocrMatches by aiViewModel.ocrMatchCount.collectAsStateWithLifecycle()
    val labelsIndexed by aiViewModel.labelsIndexedCount.collectAsStateWithLifecycle()
    val embeddingsIndexed by aiViewModel.embeddingsIndexedCount.collectAsStateWithLifecycle()
    val facesIndexed by aiViewModel.facesIndexedCount.collectAsStateWithLifecycle()
    val cleanerIndexed by aiViewModel.cleanerIndexedCount.collectAsStateWithLifecycle()
    val labelSummaries by aiViewModel.labelSummaries.collectAsStateWithLifecycle()
    val personGroups by aiViewModel.personGroups.collectAsStateWithLifecycle()
    val installedModels by aiViewModel.installedModels.collectAsStateWithLifecycle()
    val modelsBytes by aiViewModel.modelsStorageBytes.collectAsStateWithLifecycle()
    val availableBytes by aiViewModel.availableStorageBytes.collectAsStateWithLifecycle()
    val verifyingModelId by aiViewModel.isVerifyingModelId.collectAsStateWithLifecycle()

    var pendingImportModelId by remember { mutableStateOf<String?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showClearFacesDialog by remember { mutableStateOf(false) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val modelId = pendingImportModelId
        pendingImportModelId = null
        if (uri != null && modelId != null) {
            aiViewModel.importModel(modelId, uri)
        }
    }

    val modelsById = remember(installedModels) { installedModels.associateBy { it.modelId } }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Offline AI Studio", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("ai_hub_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("ai_hub_list")
        ) {
            // Privacy Banner
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "100% On-Device & Private",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Zero internet permission, zero cloud uploads, zero accounts. Private Vault items are always excluded from AI indexing and cleaning. Face vectors are encrypted with Android Keystore AES-256-GCM.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Indexing Status & Controls
            item {
                AiSectionCard(title = "Background Indexing", icon = Icons.Filled.AutoAwesome) {
                    Text(
                        text = status.currentTask,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (status.isRunning && status.total > 0) {
                        LinearProgressIndicator(
                            progress = { (status.processed.toFloat() / status.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${status.processed} / ${status.total} items",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (status.isRunning) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (settings.lastAiScanTimestamp > 0L) {
                        Text(
                            text = "Last scan: ${formatDateTime(settings.lastAiScanTimestamp)} • ${settings.lastAiStatusMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Progress Stats
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AiStatPill("Indexed", "$labelsIndexed/$publicCount", Modifier.weight(1f))
                        AiStatPill("OCR Docs", "$ocrMatches", Modifier.weight(1f))
                        AiStatPill("Labels", "${labelSummaries.size}", Modifier.weight(1f))
                        AiStatPill("People", "${personGroups.size}", Modifier.weight(1f))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { aiViewModel.runImmediateScan(forceAll = false) },
                            enabled = !status.isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_scan_now_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan Now", maxLines = 1)
                        }
                        if (status.isPaused) {
                            FilledTonalButton(
                                onClick = { aiViewModel.resumeIndexing() },
                                modifier = Modifier.testTag("ai_resume_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Resume")
                            }
                        } else if (status.isRunning) {
                            FilledTonalButton(
                                onClick = { aiViewModel.pauseIndexing() },
                                modifier = Modifier.testTag("ai_pause_button")
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pause")
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { aiViewModel.startBackgroundIndexing(forceAll = true) },
                                modifier = Modifier.testTag("ai_rescan_all_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Rescan")
                            }
                        }
                    }
                    if (status.isRunning || status.isPaused) {
                        OutlinedButton(
                            onClick = { aiViewModel.cancelIndexing() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel Job")
                        }
                    }

                    AiToggleRow(
                        title = "Battery-aware background work",
                        subtitle = "Run scheduled indexing only when battery is not low",
                        checked = settings.requireChargingOrGoodBattery,
                        onCheckedChange = { aiViewModel.setBatteryAware(it) }
                    )
                }
            }

            // Quick Feature Shortcuts
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = onOpenPeople,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("ai_open_people_button")
                    ) {
                        Icon(Icons.Filled.Face, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("People (${personGroups.size})", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenCleaner,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("ai_open_cleaner_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cleaner", maxLines = 1)
                    }
                }
            }

            // Feature Toggles
            item {
                AiSectionCard(title = "AI Features", icon = Icons.Outlined.TextFields) {
                    AiToggleRow(
                        title = "Smart Photo Search",
                        subtitle = "Natural-language queries & visual descriptors ($embeddingsIndexed indexed)",
                        checked = settings.smartSearchEnabled,
                        onCheckedChange = { aiViewModel.setSmartSearchEnabled(it) }
                    )
                    AiToggleRow(
                        title = "OCR Text Recognition",
                        subtitle = "Detect & search text inside photos and receipts ($ocrIndexed indexed)",
                        checked = settings.ocrEnabled,
                        onCheckedChange = { aiViewModel.setOcrEnabled(it) }
                    )
                    AiToggleRow(
                        title = "Object Detection & Labels",
                        subtitle = "Offline scene & object labeling ($labelsIndexed indexed)",
                        checked = settings.objectDetectionEnabled,
                        onCheckedChange = { aiViewModel.setObjectDetectionEnabled(it) }
                    )
                    AiToggleRow(
                        title = "Auto-apply high-confidence tags",
                        subtitle = "Adds AI labels (≥72%) to Tags without overwriting manual tags or dismissed labels",
                        checked = settings.autoApplyObjectTags,
                        onCheckedChange = { aiViewModel.setAutoApplyObjectTags(it) }
                    )
                    AiToggleRow(
                        title = "People Recognition (Opt-in)",
                        subtitle = "Face detection & encrypted local grouping ($facesIndexed indexed)",
                        checked = settings.faceRecognitionOptIn,
                        onCheckedChange = { aiViewModel.setFaceRecognitionOptIn(it) }
                    )
                    AiToggleRow(
                        title = "AI Gallery Cleaner",
                        subtitle = "Duplicates, similar shots, blur & large file analysis ($cleanerIndexed indexed)",
                        checked = settings.cleanerEnabled,
                        onCheckedChange = { aiViewModel.setCleanerEnabled(it) }
                    )
                }
            }

            // Optional ONNX Model Manager
            item {
                AiSectionCard(title = "Optional ONNX Model Packs", icon = Icons.Outlined.Memory) {
                    Text(
                        text = "Built-in offline engines work immediately with zero downloads. Optionally import SHA-256 verified .onnx model packs from device storage.\nInstalled: ${formatFileSize(modelsBytes)} • Free: ${formatFileSize(availableBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    AiModelsCatalog.entries.forEachIndexed { idx, spec ->
                        val record = modelsById[spec.modelId]
                        val isInstalled = record?.status == AiModelEntity.STATUS_INSTALLED
                        val isCorrupted = record?.status == AiModelEntity.STATUS_CORRUPTED
                        val isBusy = verifyingModelId == spec.modelId

                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${spec.featureLabel} • ~${formatFileSize(spec.approxSizeBytes)} • ${spec.codeLicense}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else if (isInstalled) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = "Installed", tint = MaterialTheme.colorScheme.primary)
                                } else if (isCorrupted) {
                                    Icon(Icons.Filled.Warning, contentDescription = "Corrupted", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            Text(
                                text = "Weights: ${spec.weightLicense}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (record != null) {
                                Text(
                                    text = "Status: ${record.status} • Size: ${formatFileSize(record.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCorrupted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        pendingImportModelId = spec.modelId
                                        modelPickerLauncher.launch(arrayOf("*/*"))
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("model_import_${spec.modelId}")
                                ) {
                                    Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (record == null) "Import .onnx" else "Replace")
                                }
                                if (record != null) {
                                    OutlinedButton(
                                        onClick = { aiViewModel.verifyModel(spec.modelId) },
                                        enabled = !isBusy
                                    ) {
                                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Verify")
                                    }
                                    IconButton(
                                        onClick = { aiViewModel.deleteModel(spec.modelId) },
                                        enabled = !isBusy
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete model",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                        if (idx < AiModelsCatalog.entries.lastIndex) {
                            HorizontalDivider()
                        }
                    }
                }
            }

            // Data Management / Clear AI Data
            item {
                AiSectionCard(title = "AI Data & Privacy Controls", icon = Icons.Filled.DeleteOutline) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { aiViewModel.clearOcrData() },
                            modifier = Modifier.weight(1f)
                        ) { Text("Clear OCR", maxLines = 1) }
                        OutlinedButton(
                            onClick = { showClearFacesDialog = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("Clear Faces", maxLines = 1) }
                    }
                    Button(
                        onClick = { showClearAllDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_clear_all_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All AI Generated Data")
                    }
                    Text(
                        "Clearing AI data never deletes your photos, videos, albums, favorites, or manual tags.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showClearFacesDialog) {
        AlertDialog(
            onDismissRequest = { showClearFacesDialog = false },
            title = { Text("Clear all face data?") },
            text = { Text("This deletes all encrypted face descriptors and people albums on this device. Your photos remain untouched.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearFacesDialog = false
                    aiViewModel.clearAllFaceData()
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearFacesDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear all AI data?") },
            text = { Text("This removes OCR text, AI object labels, visual embeddings, encrypted face groups, and cleaner metrics. Your photos and manual tags are never deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearAllDialog = false
                    aiViewModel.clearAllAiData()
                }) { Text("Clear All", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AiSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

@Composable
private fun AiToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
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
private fun AiStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
