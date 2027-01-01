package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.BackgroundRemovalProcessor
import com.example.ai.CutoutBackgroundMode
import com.example.ai.OfflineVisionAnalyzers
import com.example.data.media.ImageEditorProcessor
import com.example.ui.GalleryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackgroundRemovalScreen(
    mediaId: Long,
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val media = remember(mediaId) { viewModel.getMediaItemById(mediaId) }

    if (media == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var alphaMask by remember { mutableStateOf<FloatArray?>(null) }
    var cutoutBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedMode by remember { mutableStateOf(CutoutBackgroundMode.TRANSPARENT) }
    var showOriginal by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val analyzer = remember { OfflineVisionAnalyzers() }
    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
        }
    }

    LaunchedEffect(media.contentUri) {
        isProcessing = true
        errorMessage = null
        try {
            val loaded = ImageEditorProcessor.loadSampledBitmap(
                context = context,
                uri = Uri.parse(media.contentUri),
                maxDim = 1280
            ) ?: throw IllegalStateException("Could not decode image")
            sourceBitmap = loaded
            val mask = withContext(Dispatchers.Default) {
                analyzer.segmentSubject(loaded)
            }
            alphaMask = mask
            if (mask == null) {
                errorMessage = "No subject mask detected. Try a portrait or clearer foreground."
            }
        } catch (err: Throwable) {
            errorMessage = err.message ?: "Segmentation failed"
        } finally {
            isProcessing = false
        }
    }

    LaunchedEffect(sourceBitmap, alphaMask, selectedMode) {
        val src = sourceBitmap ?: return@LaunchedEffect
        val mask = alphaMask ?: return@LaunchedEffect
        isProcessing = true
        val rendered = withContext(Dispatchers.Default) {
            BackgroundRemovalProcessor.compositeSubjectMask(
                source = src,
                mask = mask,
                mode = selectedMode,
                solidColor = BackgroundRemovalProcessor.solidColorForMode(selectedMode)
            )
        }
        cutoutBitmap = rendered
        isProcessing = false
    }

    fun saveCutout() {
        val result = cutoutBitmap ?: return
        if (isSaving) return
        isSaving = true
        scope.launch {
            BackgroundRemovalProcessor.exportCutoutToMediaStore(
                context = context,
                bitmap = result,
                originalDisplayName = media.displayName,
                asTransparentPng = selectedMode == CutoutBackgroundMode.TRANSPARENT
            ).onSuccess {
                viewModel.rescanMedia()
                viewModel.emitMessage("Saved cutout copy (original preserved)")
                isSaving = false
                onBack()
            }.onFailure { err ->
                viewModel.emitMessage("Save failed: ${err.message ?: "Error"}")
                isSaving = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E1110))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("bg_removal_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = "Remove Background",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { showOriginal = !showOriginal },
                enabled = sourceBitmap != null && cutoutBitmap != null,
                modifier = Modifier.testTag("bg_removal_compare_button")
            ) {
                Icon(Icons.Filled.Compare, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showOriginal) "Cutout" else "Original", color = Color.White)
            }
            Button(
                onClick = { saveCutout() },
                enabled = cutoutBitmap != null && !isSaving,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .testTag("bg_removal_save_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSaving) "Saving…" else "Save Copy")
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Checkerboard backdrop for transparent PNG preview
            if (!showOriginal && selectedMode == CutoutBackgroundMode.TRANSPARENT && cutoutBitmap != null) {
                CheckerboardCanvas(modifier = Modifier.fillMaxSize())
            }

            val preview = if (showOriginal) sourceBitmap else cutoutBitmap ?: sourceBitmap
            if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = if (showOriginal) "Original photo" else "Cutout preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isProcessing) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.7f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                        Text("Processing offline…", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            errorMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    Text(
                        msg,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        Surface(
            color = Color(0xFF181D1B),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    "Background (original is always preserved)",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    CutoutBackgroundMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("bg_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = if (selectedMode == CutoutBackgroundMode.TRANSPARENT) {
                        "Exports a transparent PNG into Pictures/Omni Gallery Cutouts/"
                    } else {
                        "Exports a new JPEG copy into Pictures/Omni Gallery Cutouts/"
                    },
                    color = Color.White.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun CheckerboardCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 16.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val light = Color(0xFFCCCCCC)
        val dark = Color(0xFF999999)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}
