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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.BackgroundRemovalProcessor
import com.example.ai.CutoutBackgroundMode
import com.example.ai.OfflineVisionAnalyzers
import com.example.data.media.ImageEditorProcessor
import com.example.ui.AiViewModel
import com.example.ui.GalleryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class SegmentationEngineMode(val label: String) {
    PERSON_MLKIT("Person (ML Kit)"),
    GENERAL_U2NET("Object (U²-NetP ONNX)")
}

@Composable
fun BackgroundRemovalScreen(
    mediaId: Long,
    viewModel: GalleryViewModel,
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val media = remember(mediaId) { viewModel.getMediaItemById(mediaId) }
    val u2NetReady by aiViewModel.u2NetReady.collectAsStateWithLifecycle()

    if (media == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var engineMode by remember { mutableStateOf(SegmentationEngineMode.PERSON_MLKIT) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rawAlphaMask by remember { mutableStateOf<FloatArray?>(null) }
    var cutoutBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedMode by remember { mutableStateOf(CutoutBackgroundMode.TRANSPARENT) }
    var edgeThreshold by remember { mutableFloatStateOf(0.50f) }
    var edgeSoftness by remember { mutableFloatStateOf(0.25f) }
    var erodeDilateRadius by remember { mutableIntStateOf(0) }
    var showRefinement by remember { mutableStateOf(false) }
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
        } catch (err: Throwable) {
            errorMessage = err.message ?: "Failed to load image"
            isProcessing = false
        }
    }

    LaunchedEffect(sourceBitmap, engineMode, u2NetReady) {
        val loaded = sourceBitmap ?: return@LaunchedEffect
        isProcessing = true
        errorMessage = null
        try {
            val mask: FloatArray? = when (engineMode) {
                SegmentationEngineMode.PERSON_MLKIT -> {
                    withContext(Dispatchers.Default) { analyzer.segmentSubject(loaded) }
                }
                SegmentationEngineMode.GENERAL_U2NET -> {
                    if (!u2NetReady) {
                        errorMessage = "U²-NetP ONNX is not installed/validated. Import & validate it in Offline AI Studio to enable general object cutouts."
                        null
                    } else {
                        aiViewModel.segmentObjectWithU2Net(loaded)
                            .onFailure { errorMessage = it.message ?: "U²-NetP segmentation failed" }
                            .getOrNull()
                    }
                }
            }
            rawAlphaMask = mask
            if (mask == null && errorMessage == null) {
                errorMessage = "No subject mask detected. Try a portrait or switch to U²-NetP for objects."
            }
        } catch (err: Throwable) {
            errorMessage = err.message ?: "Segmentation failed"
            rawAlphaMask = null
        } finally {
            isProcessing = false
        }
    }

    LaunchedEffect(sourceBitmap, rawAlphaMask, selectedMode, edgeThreshold, edgeSoftness, erodeDilateRadius) {
        val src = sourceBitmap ?: return@LaunchedEffect
        val mask = rawAlphaMask ?: run {
            cutoutBitmap = null
            return@LaunchedEffect
        }
        isProcessing = true
        val rendered = withContext(Dispatchers.Default) {
            val refined = BackgroundRemovalProcessor.refineMask(
                mask = mask,
                width = src.width,
                height = src.height,
                threshold = edgeThreshold,
                softness = edgeSoftness,
                erodeDilateRadius = erodeDilateRadius
            )
            BackgroundRemovalProcessor.compositeSubjectMask(
                source = src,
                mask = refined,
                mode = selectedMode,
                solidColor = BackgroundRemovalProcessor.solidColorForMode(selectedMode),
                softEdgeLow = 0.02f,
                softEdgeHigh = 0.98f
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
                Text(if (isSaving) "Saving…" else "Save")
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                // Segmentation Engine Selector
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    SegmentationEngineMode.entries.forEach { em ->
                        FilterChip(
                            selected = engineMode == em,
                            onClick = { engineMode = em },
                            label = {
                                val suffix = if (em == SegmentationEngineMode.GENERAL_U2NET && !u2NetReady) " (Import)" else ""
                                Text("${em.label}$suffix")
                            },
                            modifier = Modifier.testTag("bg_engine_${em.name.lowercase()}")
                        )
                    }
                    TextButton(
                        onClick = { showRefinement = !showRefinement },
                        modifier = Modifier.testTag("bg_refine_toggle")
                    ) {
                        Text(if (showRefinement) "Hide Edges" else "Refine Edges", color = Color.White)
                    }
                }

                if (showRefinement) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Threshold: ${(edgeThreshold * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(105.dp))
                            Slider(value = edgeThreshold, onValueChange = { edgeThreshold = it }, valueRange = 0.1f..0.9f, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Feather: ${(edgeSoftness * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(105.dp))
                            Slider(value = edgeSoftness, onValueChange = { edgeSoftness = it }, valueRange = 0f..0.8f, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("Edge Shift: ${if (erodeDilateRadius > 0) "+" else ""}$erodeDilateRadius", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(105.dp))
                            Slider(
                                value = erodeDilateRadius.toFloat(),
                                onValueChange = { erodeDilateRadius = it.roundToInt() },
                                valueRange = -3f..3f,
                                steps = 5,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = {
                                edgeThreshold = 0.50f
                                edgeSoftness = 0.25f
                                erodeDilateRadius = 0
                            }) {
                                Text("Reset Edges", color = Color.White.copy(alpha = 0.8f))
                            }
                        }
                    }
                }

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
                        "Exports a transparent PNG into Pictures/Omni Gallery Cutouts/ (original preserved)"
                    } else {
                        "Exports a new JPEG copy into Pictures/Omni Gallery Cutouts/ (original preserved)"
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
