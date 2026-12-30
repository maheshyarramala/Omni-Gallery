package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.graphics.Color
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
    var activeTool by remember { mutableStateOf(EditorTool.TRANSFORM) }
    var editorState by remember { mutableStateOf(EditorTransformState()) }
    var brushColor by remember { mutableStateOf(DrawPalette[2]) }
    var brushSizeFraction by remember { mutableStateOf(0.015f) }
    val activeStrokePoints = remember { mutableStateListOf<Offset>() }

    LaunchedEffect(media.contentUri) {
        sourceBitmap = ImageEditorProcessor.loadSampledBitmap(context, Uri.parse(media.contentUri), maxDim = 1400)
    }

    val composeColorFilter = remember(
        editorState.brightness, editorState.contrast, editorState.saturation, editorState.filter
    ) {
        val androidMatrix = ImageEditorProcessor.buildCombinedColorMatrix(
            brightness = editorState.brightness,
            contrast = editorState.contrast,
            saturation = editorState.saturation,
            filter = editorState.filter
        )
        ColorFilter.colorMatrix(ColorMatrix(androidMatrix.array))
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
            IconButton(onClick = { editorState = EditorTransformState() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reset edits", tint = Color.White)
            }
            Button(
                onClick = {
                    if (isSaving) return@Button
                    isSaving = true
                    scope.launch {
                        ImageEditorProcessor.renderAndSaveEditedCopy(
                            context = context,
                            sourceUri = Uri.parse(media.contentUri),
                            originalDisplayName = media.displayName,
                            state = editorState,
                            format = settings.editorFormat,
                            quality = settings.editorQuality
                        ).onSuccess {
                            viewModel.rescanMedia()
                            viewModel.emitMessage("Saved edited copy (original preserved)")
                            isSaving = false
                            onBack()
                        }.onFailure { err ->
                            viewModel.emitMessage("Save failed: ${err.message ?: "Error"}")
                            isSaving = false
                        }
                    }
                },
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
                val displayRatio = editorState.cropRatio.ratio ?: rotatedRatio

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .aspectRatio(displayRatio.coerceIn(0.4f, 2.5f))
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black)
                        .pointerInput(activeTool, brushColor, brushSizeFraction) {
                            if (activeTool != EditorTool.DRAW) return@pointerInput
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
                                        editorState = editorState.copy(strokes = editorState.strokes + completed)
                                    }
                                    activeStrokePoints.clear()
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Photo preview",
                        contentScale = ContentScale.Crop,
                        colorFilter = composeColorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = editorState.rotationDegrees.toFloat()
                                scaleX = if (editorState.flipHorizontal) -1f else 1f
                                scaleY = if (editorState.flipVertical) -1f else 1f
                            }
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val minDim = minOf(size.width, size.height)
                        val allStrokes = if (activeStrokePoints.size >= 2) {
                            editorState.strokes + DrawStroke(activeStrokePoints.toList(), brushColor, brushSizeFraction)
                        } else editorState.strokes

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
                                    editorState = editorState.copy(rotationDegrees = (editorState.rotationDegrees + 90) % 360)
                                },
                                label = { Text("Rotate 90°") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = editorState.flipHorizontal,
                                onClick = { editorState = editorState.copy(flipHorizontal = !editorState.flipHorizontal) },
                                label = { Text("Flip H") },
                                leadingIcon = { Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = editorState.flipVertical,
                                onClick = { editorState = editorState.copy(flipVertical = !editorState.flipVertical) },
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
                                    onClick = { editorState = editorState.copy(cropRatio = ratio) },
                                    label = { Text(ratio.label) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Resize", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp))
                            Slider(
                                value = editorState.resizeScale,
                                onValueChange = { editorState = editorState.copy(resizeScale = it) },
                                valueRange = 0.25f..1f,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${(editorState.resizeScale * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    EditorTool.ADJUST -> {
                        AdjustSlider("Bright", editorState.brightness, -80f..80f) {
                            editorState = editorState.copy(brightness = it)
                        }
                        AdjustSlider("Contrast", editorState.contrast, 0.5f..1.8f) {
                            editorState = editorState.copy(contrast = it)
                        }
                        AdjustSlider("Saturate", editorState.saturation, 0f..2f) {
                            editorState = editorState.copy(saturation = it)
                        }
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
                                    onClick = { editorState = editorState.copy(filter = f) },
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
                                            editorState = editorState.copy(strokes = editorState.strokes.dropLast(1))
                                        }
                                    },
                                    enabled = editorState.strokes.isNotEmpty()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", tint = Color.White)
                                }
                                TextButton(
                                    onClick = { editorState = editorState.copy(strokes = emptyList()) },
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

@Composable
private fun AdjustSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
    }
}
