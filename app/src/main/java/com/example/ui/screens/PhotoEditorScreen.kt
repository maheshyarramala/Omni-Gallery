package com.example.ui.screens

import android.graphics.Bitmap
import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.media.CropAspectRatio
import com.example.data.media.DrawStroke
import com.example.data.media.EditorFilter
import com.example.data.media.EditorTransformState
import com.example.data.media.NormalizedCropRect
import com.example.data.media.ImageEditorProcessor
import com.example.ui.GalleryViewModel
import kotlinx.coroutines.launch

private enum class EditorTool(val label: String) {
    TRANSFORM("Transform"),
    ADJUST("Adjust"),
    FILTERS("Filters"),
    DRAW("Draw")
}

private val DrawPalette = listOf(
    Color.White,
    Color.Black,
    Color(0xFFEF4444),
    Color(0xFFF59E0B),
    Color(0xFF10B981),
    Color(0xFF3B82F6),
    Color(0xFFEC4899)
)

@Composable
fun PhotoEditorScreen(
    mediaId: Long,
    viewModel: GalleryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val media = remember(mediaId) { viewModel.getMediaItemById(mediaId) }

    if (media == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showReplaceConfirmation by remember { mutableStateOf(false) }
    var showOriginalPreview by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(EditorTool.TRANSFORM) }
    var editorState by remember { mutableStateOf(EditorTransformState()) }
    val undoHistory = remember { mutableStateListOf<EditorTransformState>() }
    val redoHistory = remember { mutableStateListOf<EditorTransformState>() }
    var sliderStartState by remember { mutableStateOf<EditorTransformState?>(null) }
    fun updateEditorState(next: EditorTransformState) {
        if (next == editorState) return
        undoHistory.add(editorState)
        if (undoHistory.size > 40) undoHistory.removeAt(0)
        redoHistory.clear()
        editorState = next
    }
    fun beginSliderEdit() {
        if (sliderStartState == null) sliderStartState = editorState
    }
    fun previewSliderEdit(next: EditorTransformState) {
        editorState = next
    }
    fun finishSliderEdit() {
        val start = sliderStartState ?: return
        if (start != editorState) {
            undoHistory.add(start)
            if (undoHistory.size > 40) undoHistory.removeAt(0)
            redoHistory.clear()
        }
        sliderStartState = null
    }
    fun undoEdit() {
        if (undoHistory.isNotEmpty()) {
            redoHistory.add(editorState)
            editorState = undoHistory.removeAt(undoHistory.lastIndex)
        }
    }
    fun redoEdit() {
        if (redoHistory.isNotEmpty()) {
            undoHistory.add(editorState)
            editorState = redoHistory.removeAt(redoHistory.lastIndex)
        }
    }
    var brushColor by remember { mutableStateOf(DrawPalette[2]) }
    var brushSizeFraction by remember { mutableStateOf(0.015f) }
    val activeStrokePoints = remember { mutableStateListOf<Offset>() }

    fun saveEdited(replaceOriginal: Boolean) {
        if (isSaving) return
        isSaving = true
        scope.launch {
            ImageEditorProcessor.renderAndSaveEditedCopy(
                context = context,
                sourceUri = Uri.parse(media.contentUri),
                originalDisplayName = media.displayName,
                state = editorState,
                format = settings.editorFormat,
                quality = settings.editorQuality,
                replaceOriginal = replaceOriginal
            ).onSuccess {
                viewModel.rescanMedia()
                viewModel.emitMessage(if (replaceOriginal) "Original photo updated" else "Saved edited copy (original preserved)")
                isSaving = false
                onBack()
            }.onFailure { err ->
                viewModel.emitMessage("Save failed: ${err.message ?: "Error"}")
                isSaving = false
            }
        }
    }

    val replaceOriginalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            saveEdited(replaceOriginal = true)
        } else {
            viewModel.emitMessage("Original photo was not changed")
        }
    }

    fun requestReplaceOriginal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val request = MediaStore.createWriteRequest(
                    context.contentResolver,
                    listOf(Uri.parse(media.contentUri))
                )
                replaceOriginalLauncher.launch(
                    IntentSenderRequest.Builder(request.intentSender).build()
                )
            }.onFailure { error ->
                viewModel.emitMessage("Could not request edit access: ${error.message ?: "Error"}")
            }
        } else {
            saveEdited(replaceOriginal = true)
        }
    }

    val rotatedImageRatio = sourceBitmap?.let { bitmap ->
        val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
        if (editorState.rotationDegrees % 180 == 0) ratio else 1f / ratio
    } ?: 1f

    // Build the same EXIF-corrected rotation/flip transform used by export.
    // The crop overlay is then measured against the already-transformed preview,
    // so its normalized coordinates map directly to the exported bitmap.
    val transformedPreview = remember(
        sourceBitmap,
        editorState.rotationDegrees,
        editorState.flipHorizontal,
        editorState.flipVertical
    ) {
        sourceBitmap?.let { bitmap ->
            val matrix = Matrix().apply {
                postRotate(editorState.rotationDegrees.toFloat())
                postScale(
                    if (editorState.flipHorizontal) -1f else 1f,
                    if (editorState.flipVertical) -1f else 1f
                )
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }

    // Release editor-owned bitmaps when replaced or when the editor leaves composition.
    // The transformed preview can alias the source bitmap for an identity transform.
    DisposableEffect(transformedPreview, sourceBitmap) {
        onDispose {
            transformedPreview?.let { preview ->
                if (preview !== sourceBitmap && !preview.isRecycled) preview.recycle()
            }
        }
    }
    DisposableEffect(sourceBitmap) {
        val ownedSource = sourceBitmap
        onDispose {
            ownedSource?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    LaunchedEffect(media.contentUri) {
        sourceBitmap = ImageEditorProcessor.loadSampledBitmap(context, Uri.parse(media.contentUri), maxDim = 1400)
    }

    val composeColorFilter = remember(
        editorState.brightness, editorState.contrast, editorState.saturation, editorState.exposure, editorState.warmth, editorState.tint, editorState.filter
    ) {
        val androidMatrix = ImageEditorProcessor.buildCombinedColorMatrix(
            brightness = editorState.brightness,
            contrast = editorState.contrast,
            saturation = editorState.saturation,
            filter = editorState.filter,
            exposure = editorState.exposure,
            warmth = editorState.warmth,
            tint = editorState.tint
        )
        ColorFilter.colorMatrix(ColorMatrix(androidMatrix.array))
    }

    if (showReplaceConfirmation) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirmation = false },
            title = { Text("Replace original photo?") },
            text = { Text("This overwrites the selected photo. Save Copy keeps the original unchanged.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReplaceConfirmation = false
                        requestReplaceOriginal()
                    }
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E1110))
    ) {
        // Top App Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel", tint = Color.White)
            }
            Text(
                text = "Edit Photo",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { undoEdit() }, enabled = undoHistory.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo edit", tint = if (undoHistory.isNotEmpty()) Color.White else Color.Gray)
            }
            IconButton(onClick = { redoEdit() }, enabled = redoHistory.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo edit", tint = if (redoHistory.isNotEmpty()) Color.White else Color.Gray)
            }
            IconButton(onClick = { updateEditorState(EditorTransformState()) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reset edits", tint = Color.White)
            }
            TextButton(onClick = { showOriginalPreview = !showOriginalPreview }) {
                Text(if (showOriginalPreview) "After" else "Before", color = Color.White)
            }
            TextButton(
                onClick = { showReplaceConfirmation = true },
                enabled = sourceBitmap != null && !isSaving
            ) {
                Text("Replace")
            }
            Button(
                onClick = { saveEdited(replaceOriginal = false) },
                enabled = sourceBitmap != null && !isSaving,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("editor_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Copy")
                }
            } {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Copy")
                }
            }
        }

        // Canvas Preview Area
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            val bmp = sourceBitmap
            if (bmp == null) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            } else {
                val baseRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                val rotatedRatio = if (editorState.rotationDegrees % 180 == 0) baseRatio else 1f / baseRatio
                val displayRatio = if (showOriginalPreview) baseRatio else rotatedRatio
                // Show the transformed bitmap for the edited preview; the crop overlay
                // and export both use normalized coordinates in this orientation.
                val previewBitmap = if (showOriginalPreview) bmp else (transformedPreview ?: bmp)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .aspectRatio(displayRatio.coerceIn(0.4f, 2.5f))
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black)
                        .pointerInput(activeTool, editorState.cropRect, showOriginalPreview) {
                            if (activeTool != EditorTool.TRANSFORM || showOriginalPreview) return@pointerInput
                            var dragMode = "move"
                            detectDragGestures(
                                onDragStart = { start ->
                                    beginSliderEdit()
                                    val rect = editorState.cropRect
                                    val px = start.x / size.width.coerceAtLeast(1).toFloat()
                                    val py = start.y / size.height.coerceAtLeast(1).toFloat()
                                    val handles = listOf(
                                        "tl" to Offset(rect.left, rect.top),
                                        "tr" to Offset(rect.right, rect.top),
                                        "bl" to Offset(rect.left, rect.bottom),
                                        "br" to Offset(rect.right, rect.bottom),
                                        "top" to Offset((rect.left + rect.right) / 2f, rect.top),
                                        "bottom" to Offset((rect.left + rect.right) / 2f, rect.bottom),
                                        "left" to Offset(rect.left, (rect.top + rect.bottom) / 2f),
                                        "right" to Offset(rect.right, (rect.top + rect.bottom) / 2f)
                                    )
                                    val nearest = handles.minByOrNull { (_, point) ->
                                        val dx = (px - point.x) * size.width
                                        val dy = (py - point.y) * size.height
                                        dx * dx + dy * dy
                                    }
                                    val nearestDistance = nearest?.second?.let { point ->
                                        val dx = (px - point.x) * size.width
                                        val dy = (py - point.y) * size.height
                                        dx * dx + dy * dy
                                    } ?: Float.MAX_VALUE
                                    dragMode = if (nearestDistance <= (48.dp.toPx() * 48.dp.toPx())) {
                                        nearest?.first ?: "move"
                                    } else if (px in rect.left..rect.right && py in rect.top..rect.bottom) {
                                        "move"
                                    } else {
                                        nearest?.first ?: "br"
                                    }
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    val dx = amount.x / size.width.coerceAtLeast(1).toFloat()
                                    val dy = amount.y / size.height.coerceAtLeast(1).toFloat()
                                    val old = editorState.cropRect
                                    val min = 0.04f
                                    val next = when (dragMode) {
                                        "tl" -> old.copy(left = (old.left + dx).coerceIn(0f, old.right - min), top = (old.top + dy).coerceIn(0f, old.bottom - min))
                                        "tr" -> old.copy(right = (old.right + dx).coerceIn(old.left + min, 1f), top = (old.top + dy).coerceIn(0f, old.bottom - min))
                                        "bl" -> old.copy(left = (old.left + dx).coerceIn(0f, old.right - min), bottom = (old.bottom + dy).coerceIn(old.top + min, 1f))
                                        "br" -> old.copy(right = (old.right + dx).coerceIn(old.left + min, 1f), bottom = (old.bottom + dy).coerceIn(old.top + min, 1f))
                                        "top" -> old.copy(top = (old.top + dy).coerceIn(0f, old.bottom - min))
                                        "bottom" -> old.copy(bottom = (old.bottom + dy).coerceIn(old.top + min, 1f))
                                        "left" -> old.copy(left = (old.left + dx).coerceIn(0f, old.right - min))
                                        "right" -> old.copy(right = (old.right + dx).coerceIn(old.left + min, 1f))
                                        else -> {
                                            val width = old.right - old.left
                                            val height = old.bottom - old.top
                                            val left = (old.left + dx).coerceIn(0f, 1f - width)
                                            val top = (old.top + dy).coerceIn(0f, 1f - height)
                                            old.copy(left = left, top = top, right = left + width, bottom = top + height)
                                        }
                                    }
                                    previewSliderEdit(editorState.copy(cropRect = next.clamped()))
                                },
                                onDragEnd = { finishSliderEdit() },
                                onDragCancel = { finishSliderEdit() }
                            )
                        }
                        .pointerInput(activeTool, brushColor, brushSizeFraction, showOriginalPreview) {
                            if (activeTool != EditorTool.DRAW || showOriginalPreview) return@pointerInput
                            detectDragGestures(
                                onDragStart = { start ->
                                    activeStrokePoints.clear()
                                    activeStrokePoints.add(
                                        Offset(
                                            (start.x / size.width).coerceIn(0f, 1f),
                                            (start.y / size.height).coerceIn(0f, 1f)
                                        )
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeStrokePoints.add(
                                        Offset(
                                            (change.position.x / size.width).coerceIn(0f, 1f),
                                            (change.position.y / size.height).coerceIn(0f, 1f)
                                        )
                                    )
                                },
                                onDragEnd = {
                                    if (activeStrokePoints.size >= 2) {
                                        val completed = DrawStroke(
                                            points = activeStrokePoints.toList(),
                                            color = brushColor,
                                            strokeWidthFraction = brushSizeFraction
                                        )
                                        updateEditorState(editorState.copy(strokes = editorState.strokes + completed))
                                    }
                                    activeStrokePoints.clear()
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Photo preview",
                        contentScale = ContentScale.FillBounds,
                        colorFilter = if (showOriginalPreview) null else composeColorFilter,
                        modifier = Modifier.fillMaxSize()
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (!showOriginalPreview) {
                        val minDim = minOf(size.width, size.height)
                        val allStrokes = if (activeStrokePoints.size >= 2) {
                            editorState.strokes + DrawStroke(activeStrokePoints.toList(), brushColor, brushSizeFraction)
                        } else editorState.strokes

                        if (editorState.vignette > 0f) {
                            val vignetteAlpha = (editorState.vignette / 100f * 0.86f).coerceIn(0f, 0.86f)
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = vignetteAlpha)),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = kotlin.math.sqrt(size.width * size.width + size.height * size.height) / 2f
                                )
                            )
                        }

                        if (activeTool == EditorTool.TRANSFORM) {
                            val crop = editorState.cropRect.clamped()
                            val left = crop.left * size.width
                            val top = crop.top * size.height
                            val right = crop.right * size.width
                            val bottom = crop.bottom * size.height
                            val shade = Color.Black.copy(alpha = 0.58f)
                            drawRect(shade, Offset.Zero, Size(size.width, top))
                            drawRect(shade, Offset(0f, bottom), Size(size.width, size.height - bottom))
                            drawRect(shade, Offset(0f, top), Size(left, bottom - top))
                            drawRect(shade, Offset(right, top), Size(size.width - right, bottom - top))
                            drawRect(
                                color = Color.White,
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                style = Stroke(width = 2.dp.toPx())
                            )
                            val thirdW = (right - left) / 3f
                            val thirdH = (bottom - top) / 3f
                            for (i in 1..2) {
                                drawLine(Color.White.copy(alpha = 0.55f), Offset(left + thirdW * i, top), Offset(left + thirdW * i, bottom), strokeWidth = 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.55f), Offset(left, top + thirdH * i), Offset(right, top + thirdH * i), strokeWidth = 1.dp.toPx())
                            }
                            listOf(
                                Offset(left, top), Offset(right, top),
                                Offset(left, bottom), Offset(right, bottom),
                                Offset((left + right) / 2f, top),
                                Offset((left + right) / 2f, bottom),
                                Offset(left, (top + bottom) / 2f),
                                Offset(right, (top + bottom) / 2f)
                            ).forEachIndexed { index, handle ->
                                val radius = if (index < 4) 9.dp.toPx() else 7.dp.toPx()
                                drawCircle(Color.Black.copy(alpha = 0.8f), radius = radius + 2.dp.toPx(), center = handle)
                                drawCircle(Color.White, radius = radius, center = handle)
                            }
                        }

                        allStrokes.forEach { stroke ->
                            if (stroke.points.size >= 2) {
                                val path = Path().apply {
                                    val first = stroke.points.first()
                                    moveTo(first.x * size.width, first.y * size.height)
                                    for (i in 1 until stroke.points.size) {
                                        val p = stroke.points[i]
                                        lineTo(p.x * size.width, p.y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = stroke.color,
                                    style = Stroke(
                                        width = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                        }
                    }
                }
            }
        }

        // Tool Controls Panel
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
                when (activeTool) {
                    EditorTool.TRANSFORM -> {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    updateEditorState(editorState.copy(rotationDegrees = (editorState.rotationDegrees + 90) % 360))
                                },
                                label = { Text("Rotate 90°") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = editorState.flipHorizontal,
                                onClick = { updateEditorState(editorState.copy(flipHorizontal = !editorState.flipHorizontal)) },
                                label = { Text("Flip H") },
                                leadingIcon = { Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = editorState.flipVertical,
                                onClick = { updateEditorState(editorState.copy(flipVertical = !editorState.flipVertical)) },
                                label = { Text("Flip V") }
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            CropAspectRatio.entries.forEach { ratio ->
                                FilterChip(
                                    selected = editorState.cropRatio == ratio,
                                    onClick = {
                                        val rect = cropRectForRatio(ratio.ratio, rotatedImageRatio)
                                        updateEditorState(editorState.copy(cropRatio = ratio, cropRect = rect))
                                    },
                                    label = { Text(ratio.label) }
                                )
                            }
                        }
                        Text("Drag inside the frame to move it; drag a corner to resize.", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Resize", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp))
                            Slider(
                                value = editorState.resizeScale,
                                onValueChange = {
                                    beginSliderEdit()
                                    previewSliderEdit(editorState.copy(resizeScale = it))
                                },
                                onValueChangeFinished = { finishSliderEdit() },
                                valueRange = 0.25f..1f,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${(editorState.resizeScale * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    EditorTool.ADJUST -> {
                        AdjustSlider("Bright", editorState.brightness, -80f..80f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(brightness = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Contrast", editorState.contrast, 0.5f..1.8f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(contrast = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Saturate", editorState.saturation, 0f..2f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(saturation = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Exposure", editorState.exposure, -2f..2f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(exposure = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Warmth", editorState.warmth, -100f..100f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(warmth = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Tint", editorState.tint, -100f..100f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(tint = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Vignette", editorState.vignette, 0f..100f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(vignette = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Blur", editorState.blur, 0f..100f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(blur = it))
                        }, onChangeFinished = { finishSliderEdit() })
                        AdjustSlider("Sharpen", editorState.sharpen, 0f..100f, onChange = {
                            beginSliderEdit()
                            previewSliderEdit(editorState.copy(sharpen = it))
                        }, onChangeFinished = { finishSliderEdit() })
                    }

                    EditorTool.FILTERS -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            EditorFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = editorState.filter == f,
                                    onClick = { updateEditorState(editorState.copy(filter = f)) },
                                    label = { Text(f.label) }
                                )
                            }
                        }
                    }

                    EditorTool.DRAW -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DrawPalette.forEach { color ->
                                    val selected = color == brushColor
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                shape = CircleShape
                                            )
                                            .clickable { brushColor = color }
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        if (editorState.strokes.isNotEmpty()) {
                                            updateEditorState(editorState.copy(strokes = editorState.strokes.dropLast(1)))
                                        }
                                    },
                                    enabled = editorState.strokes.isNotEmpty()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", tint = Color.White)
                                }
                                TextButton(
                                    onClick = { updateEditorState(editorState.copy(strokes = emptyList())) },
                                    enabled = editorState.strokes.isNotEmpty()
                                ) {
                                    Text("Clear")
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Brush", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp))
                            Slider(
                                value = brushSizeFraction,
                                onValueChange = { brushSizeFraction = it },
                                valueRange = 0.005f..0.045f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Bottom Tool Switcher
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(
                        EditorTool.TRANSFORM to Icons.Filled.Crop,
                        EditorTool.ADJUST to Icons.Filled.Tune,
                        EditorTool.FILTERS to Icons.Filled.FilterVintage,
                        EditorTool.DRAW to Icons.Filled.Brush
                    ).forEach { (tool, icon) ->
                        val active = activeTool == tool
                        val tint = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activeTool = tool }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("editor_tab_${tool.name.lowercase()}")
                        ) {
                            Icon(imageVector = icon, contentDescription = tool.label, tint = tint, modifier = Modifier.size(22.dp))
                            Text(
                                text = tool.label,
                                color = tint,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun cropRectForRatio(targetRatio: Float?, imageRatio: Float): NormalizedCropRect {
    if (targetRatio == null || imageRatio <= 0f) return NormalizedCropRect()
    return if (imageRatio > targetRatio) {
        val width = (targetRatio / imageRatio).coerceIn(0.04f, 1f)
        val left = (1f - width) / 2f
        NormalizedCropRect(left, 0f, left + width, 1f)
    } else {
        val height = (imageRatio / targetRatio).coerceIn(0.04f, 1f)
        val top = (1f - height) / 2f
        NormalizedCropRect(0f, top, 1f, top + height)
    }
}

@Composable
private fun AdjustSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onChangeFinished: () -> Unit = {}
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
        Slider(value = value, onValueChange = onChange, onValueChangeFinished = onChangeFinished, valueRange = range, modifier = Modifier.weight(1f))
    }
}
