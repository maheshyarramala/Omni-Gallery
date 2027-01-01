package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Deblur
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.media.CropAspectRatio
import com.example.data.media.DrawStroke
import com.example.data.media.EditorFilter
import com.example.data.media.EditorTransformState
import com.example.data.media.ImageEditorProcessor
import com.example.data.media.NormalizedCropRect
import com.example.ui.GalleryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val EditorCanvasBg = Color(0xFF09090C)
private val EditorPanelBg = Color(0xFF121218)
private val EditorChipBg = Color(0xFF1D1D26)
private val EditorDivider = Color(0x1AFFFFFF)

private enum class EditorTool(val label: String, val icon: ImageVector) {
    TRANSFORM("Crop", Icons.Filled.Crop),
    ADJUST("Adjust", Icons.Filled.Tune),
    FILTERS("Filters", Icons.Filled.FilterVintage),
    DRAW("Draw", Icons.Filled.Brush)
}

private enum class AdjustParam(
    val label: String,
    val icon: ImageVector,
    val range: ClosedFloatingPointRange<Float>,
    val defaultValue: Float
) {
    BRIGHTNESS("Bright", Icons.Filled.Brightness6, -80f..80f, 0f),
    CONTRAST("Contrast", Icons.Filled.Contrast, 0.5f..1.8f, 1f),
    SATURATION("Saturate", Icons.Filled.InvertColors, 0f..2f, 1f),
    EXPOSURE("Exposure", Icons.Filled.Exposure, -2f..2f, 0f),
    WARMTH("Warmth", Icons.Filled.Thermostat, -100f..100f, 0f),
    TINT("Tint", Icons.Filled.Colorize, -100f..100f, 0f),
    VIGNETTE("Vignette", Icons.Filled.Vignette, 0f..100f, 0f),
    BLUR("Blur", Icons.Filled.BlurOn, 0f..100f, 0f),
    SHARPEN("Sharpen", Icons.Filled.Deblur, 0f..100f, 0f);

    fun read(state: EditorTransformState): Float = when (this) {
        BRIGHTNESS -> state.brightness
        CONTRAST -> state.contrast
        SATURATION -> state.saturation
        EXPOSURE -> state.exposure
        WARMTH -> state.warmth
        TINT -> state.tint
        VIGNETTE -> state.vignette
        BLUR -> state.blur
        SHARPEN -> state.sharpen
    }

    fun write(state: EditorTransformState, value: Float): EditorTransformState = when (this) {
        BRIGHTNESS -> state.copy(brightness = value)
        CONTRAST -> state.copy(contrast = value)
        SATURATION -> state.copy(saturation = value)
        EXPOSURE -> state.copy(exposure = value)
        WARMTH -> state.copy(warmth = value)
        TINT -> state.copy(tint = value)
        VIGNETTE -> state.copy(vignette = value)
        BLUR -> state.copy(blur = value)
        SHARPEN -> state.copy(sharpen = value)
    }

    fun isModified(state: EditorTransformState): Boolean = abs(read(state) - defaultValue) > 0.01f

    fun formatValue(value: Float): String = when (this) {
        BRIGHTNESS, WARMTH, TINT -> {
            val r = value.roundToInt()
            if (r > 0) "+$r" else "$r"
        }
        CONTRAST, SATURATION -> String.format(java.util.Locale.US, "%.2fx", value)
        EXPOSURE -> String.format(java.util.Locale.US, "%+.1f", value)
        VIGNETTE, BLUR, SHARPEN -> "${value.roundToInt()}"
    }
}

private val DrawPalette = listOf(
    Color.White,
    Color(0xFF18181B),
    Color(0xFFEF4444),
    Color(0xFFF59E0B),
    Color(0xFF10B981),
    Color(0xFF4F6BFF),
    Color(0xFFA855F7),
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
    var filterThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var transformedPreview by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showReplaceConfirmation by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    var showOriginalPreview by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(EditorTool.TRANSFORM) }
    var activeAdjust by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }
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

    var brushColor by remember { mutableStateOf(DrawPalette[5]) }
    var brushSizeFraction by remember { mutableStateOf(0.014f) }
    val activeStrokePoints = remember { mutableStateListOf<Offset>() }
    val reusableStrokePath = remember { Path() }

    fun requestExit() {
        when {
            showReplaceConfirmation -> showReplaceConfirmation = false
            showDiscardConfirmation -> showDiscardConfirmation = false
            isSaving -> viewModel.emitMessage("Saving in progress…")
            hasUnsavedEdits(editorState) -> showDiscardConfirmation = true
            else -> onBack()
        }
    }

    BackHandler { requestExit() }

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
                viewModel.emitMessage(
                    if (replaceOriginal) "Original photo updated" else "Saved edited copy"
                )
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

    val currentEditorState by rememberUpdatedState(editorState)
    val currentRotatedImageRatio by rememberUpdatedState(rotatedImageRatio)
    val currentBrushColor by rememberUpdatedState(brushColor)
    val currentBrushSize by rememberUpdatedState(brushSizeFraction)

    LaunchedEffect(media.contentUri) {
        val loaded = ImageEditorProcessor.loadSampledBitmap(
            context,
            Uri.parse(media.contentUri),
            maxDim = 1400
        )
        sourceBitmap = loaded
        if (loaded != null) {
            filterThumbBitmap = withContext(Dispatchers.Default) {
                val maxSide = 144
                val scale = maxSide.toFloat() / maxOf(loaded.width, loaded.height).coerceAtLeast(1)
                val tw = (loaded.width * scale).roundToInt().coerceAtLeast(1)
                val th = (loaded.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(loaded, tw, th, true)
            }
        }
    }

    LaunchedEffect(
        sourceBitmap,
        editorState.rotationDegrees,
        editorState.flipHorizontal,
        editorState.flipVertical
    ) {
        val bitmap = sourceBitmap
        if (bitmap == null) {
            transformedPreview = null
            return@LaunchedEffect
        }
        val rot = editorState.rotationDegrees
        val flipH = editorState.flipHorizontal
        val flipV = editorState.flipVertical
        transformedPreview = if (rot == 0 && !flipH && !flipV) {
            bitmap
        } else {
            withContext(Dispatchers.Default) {
                val matrix = Matrix().apply {
                    postRotate(rot.toFloat())
                    postScale(
                        if (flipH) -1f else 1f,
                        if (flipV) -1f else 1f
                    )
                }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        }
    }

    val composeColorFilter = remember(
        editorState.brightness,
        editorState.contrast,
        editorState.saturation,
        editorState.exposure,
        editorState.warmth,
        editorState.tint,
        editorState.filter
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

    val filterThumbColorFilters = remember {
        EditorFilter.entries.associateWith { filter ->
            val m = ImageEditorProcessor.buildCombinedColorMatrix(
                brightness = 0f,
                contrast = 1f,
                saturation = 1f,
                filter = filter
            )
            ColorFilter.colorMatrix(ColorMatrix(m.array))
        }
    }

    if (showReplaceConfirmation) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirmation = false },
            title = { Text("Replace original photo?") },
            text = { Text("This overwrites the original file. Save creates a new copy instead.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReplaceConfirmation = false
                        requestReplaceOriginal()
                    }
                ) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text("Discard edits?") },
            text = { Text("You have unsaved changes. Leave without saving?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirmation = false
                        onBack()
                    },
                    modifier = Modifier.testTag("editor_discard_confirm")
                ) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardConfirmation = false },
                    modifier = Modifier.testTag("editor_discard_cancel")
                ) { Text("Keep Editing") }
            }
        )
    }

    val rawPrimary = MaterialTheme.colorScheme.primary
    val accent = remember(rawPrimary) {
        if (rawPrimary.luminance() < 0.42f) lerp(rawPrimary, Color.White, 0.36f) else rawPrimary
    }
    val onAccent = remember(accent) {
        if (accent.luminance() > 0.50f) Color(0xFF0A0D1F) else Color.White
    }
    val hasEdits = hasUnsavedEdits(editorState)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EditorCanvasBg)
    ) {
        // Sleek Single-Row Darkroom Top Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            IconButton(
                onClick = { requestExit() },
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close editor", tint = Color.White)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = { undoEdit() }, enabled = undoHistory.isNotEmpty()) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = if (undoHistory.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.28f)
                    )
                }
                IconButton(onClick = { redoEdit() }, enabled = redoHistory.isNotEmpty()) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Redo",
                        tint = if (redoHistory.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.28f)
                    )
                }
                IconButton(
                    onClick = { showOriginalPreview = !showOriginalPreview },
                    enabled = hasEdits
                ) {
                    Icon(
                        Icons.Outlined.Compare,
                        contentDescription = if (showOriginalPreview) "Show edited" else "Compare original",
                        tint = when {
                            !hasEdits -> Color.White.copy(alpha = 0.28f)
                            showOriginalPreview -> accent
                            else -> Color.White
                        }
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    enabled = sourceBitmap != null && !isSaving
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "More editor options",
                        tint = Color.White
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Reset all edits") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                        enabled = hasEdits,
                        onClick = {
                            showOverflowMenu = false
                            updateEditorState(EditorTransformState())
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Replace original") },
                        leadingIcon = { Icon(Icons.Outlined.SaveAs, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            showReplaceConfirmation = true
                        }
                    )
                }
            }

            Button(
                onClick = { saveEdited(replaceOriginal = false) },
                enabled = sourceBitmap != null && !isSaving,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = onAccent,
                    disabledContainerColor = accent.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .testTag("editor_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = onAccent
                    )
                } else {
                    Text(
                        text = "Save",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Spacious Preview Canvas
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val bmp = sourceBitmap
            if (bmp == null) {
                CircularProgressIndicator(color = accent)
            } else {
                val baseRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                val rotatedRatio = if (editorState.rotationDegrees % 180 == 0) baseRatio else 1f / baseRatio
                val displayRatio = if (showOriginalPreview) baseRatio else rotatedRatio
                val previewBitmap = if (showOriginalPreview) bmp else (transformedPreview ?: bmp)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .aspectRatio(displayRatio.coerceIn(0.2f, 5f))
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                        .then(
                            if (activeTool == EditorTool.TRANSFORM && !showOriginalPreview) {
                                Modifier.systemGestureExclusion()
                            } else {
                                Modifier
                            }
                        )
                        .pointerInput(activeTool, showOriginalPreview) {
                            if (activeTool != EditorTool.TRANSFORM || showOriginalPreview) return@pointerInput
                            var dragMode = "move"
                            detectDragGestures(
                                onDragStart = { start ->
                                    beginSliderEdit()
                                    val rect = currentEditorState.cropRect
                                    val w = size.width.coerceAtLeast(1).toFloat()
                                    val h = size.height.coerceAtLeast(1).toFloat()
                                    val px = start.x / w
                                    val py = start.y / h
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
                                        val dx = (px - point.x) * w
                                        val dy = (py - point.y) * h
                                        dx * dx + dy * dy
                                    }
                                    val nearestDistance = nearest?.second?.let { point ->
                                        val dx = (px - point.x) * w
                                        val dy = (py - point.y) * h
                                        dx * dx + dy * dy
                                    } ?: Float.MAX_VALUE
                                    val handleRadiusPx = 48.dp.toPx()
                                    dragMode = if (nearestDistance <= handleRadiusPx * handleRadiusPx) {
                                        nearest?.first ?: "move"
                                    } else if (px in rect.left..rect.right && py in rect.top..rect.bottom) {
                                        "move"
                                    } else {
                                        nearest?.first ?: "br"
                                    }
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    val state = currentEditorState
                                    val dx = amount.x / size.width.coerceAtLeast(1).toFloat()
                                    val dy = amount.y / size.height.coerceAtLeast(1).toFloat()
                                    val (nextRect, clearPresetRatio) = updateCropRectForDrag(
                                        old = state.cropRect,
                                        dragMode = dragMode,
                                        dx = dx,
                                        dy = dy,
                                        targetRatio = state.cropRatio.ratio,
                                        imageRatio = currentRotatedImageRatio
                                    )
                                    previewSliderEdit(
                                        state.copy(
                                            cropRect = nextRect,
                                            cropRatio = if (clearPresetRatio) CropAspectRatio.FREE else state.cropRatio
                                        )
                                    )
                                },
                                onDragEnd = { finishSliderEdit() },
                                onDragCancel = { finishSliderEdit() }
                            )
                        }
                        .pointerInput(activeTool, showOriginalPreview) {
                            if (activeTool != EditorTool.DRAW || showOriginalPreview) return@pointerInput
                            detectDragGestures(
                                onDragStart = { start ->
                                    activeStrokePoints.clear()
                                    activeStrokePoints.add(
                                        Offset(
                                            (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeStrokePoints.add(
                                        Offset(
                                            (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                            (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        )
                                    )
                                },
                                onDragEnd = {
                                    if (activeStrokePoints.size >= 2) {
                                        val completed = DrawStroke(
                                            points = activeStrokePoints.toList(),
                                            color = currentBrushColor,
                                            strokeWidthFraction = currentBrushSize
                                        )
                                        val state = currentEditorState
                                        updateEditorState(state.copy(strokes = state.strokes + completed))
                                    }
                                    activeStrokePoints.clear()
                                },
                                onDragCancel = { activeStrokePoints.clear() }
                            )
                        }
                ) {
                    val liveBlurDp = if (
                        !showOriginalPreview &&
                        editorState.blur > 0f &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ) {
                        (editorState.blur / 100f * 16f).dp
                    } else {
                        0.dp
                    }
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Photo preview",
                        contentScale = ContentScale.FillBounds,
                        colorFilter = if (showOriginalPreview) null else composeColorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (liveBlurDp > 0.dp) Modifier.blur(liveBlurDp) else Modifier)
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (!showOriginalPreview) {
                            val minDim = minOf(size.width, size.height)
                            val allStrokes = if (activeStrokePoints.size >= 2) {
                                editorState.strokes + DrawStroke(
                                    activeStrokePoints.toList(),
                                    brushColor,
                                    brushSizeFraction
                                )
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

                            val crop = editorState.cropRect.clamped()
                            val hasCustomCrop = crop.left > 0.002f || crop.top > 0.002f || crop.right < 0.998f || crop.bottom < 0.998f
                            if (activeTool == EditorTool.TRANSFORM || hasCustomCrop) {
                                val left = crop.left * size.width
                                val top = crop.top * size.height
                                val right = crop.right * size.width
                                val bottom = crop.bottom * size.height
                                val shade = Color.Black.copy(alpha = if (activeTool == EditorTool.TRANSFORM) 0.56f else 0.72f)
                                drawRect(shade, Offset.Zero, Size(size.width, top))
                                drawRect(shade, Offset(0f, bottom), Size(size.width, size.height - bottom))
                                drawRect(shade, Offset(0f, top), Size(left, bottom - top))
                                drawRect(shade, Offset(right, top), Size(size.width - right, bottom - top))
                                drawRect(
                                    color = if (activeTool == EditorTool.TRANSFORM) Color.White else Color.White.copy(alpha = 0.5f),
                                    topLeft = Offset(left, top),
                                    size = Size(right - left, bottom - top),
                                    style = Stroke(width = if (activeTool == EditorTool.TRANSFORM) 1.5.dp.toPx() else 1.dp.toPx())
                                )
                                if (activeTool == EditorTool.TRANSFORM) {
                                    val thirdW = (right - left) / 3f
                                    val thirdH = (bottom - top) / 3f
                                    for (i in 1..2) {
                                        drawLine(Color.White.copy(alpha = 0.42f), Offset(left + thirdW * i, top), Offset(left + thirdW * i, bottom), strokeWidth = 0.8.dp.toPx())
                                        drawLine(Color.White.copy(alpha = 0.42f), Offset(left, top + thirdH * i), Offset(right, top + thirdH * i), strokeWidth = 0.8.dp.toPx())
                                    }
                                    val minCropSide = minOf((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f))
                                    val cornerLen = minOf(22.dp.toPx(), minCropSide * 0.24f)
                                    val edgeLen = minOf(18.dp.toPx(), minCropSide * 0.20f)
                                    val handleStroke = 3.dp.toPx()
                                    val bgStroke = handleStroke + 2.dp.toPx()
                                    fun drawSegment(start: Offset, end: Offset) {
                                        drawLine(Color.Black.copy(alpha = 0.5f), start, end, strokeWidth = bgStroke, cap = StrokeCap.Round)
                                        drawLine(Color.White, start, end, strokeWidth = handleStroke, cap = StrokeCap.Round)
                                    }
                                    drawSegment(Offset(left, top), Offset(left + cornerLen, top))
                                    drawSegment(Offset(left, top), Offset(left, top + cornerLen))
                                    drawSegment(Offset(right, top), Offset(right - cornerLen, top))
                                    drawSegment(Offset(right, top), Offset(right, top + cornerLen))
                                    drawSegment(Offset(left, bottom), Offset(left + cornerLen, bottom))
                                    drawSegment(Offset(left, bottom), Offset(left, bottom - cornerLen))
                                    drawSegment(Offset(right, bottom), Offset(right - cornerLen, bottom))
                                    drawSegment(Offset(right, bottom), Offset(right, bottom - cornerLen))
                                    val midX = (left + right) / 2f
                                    val midY = (top + bottom) / 2f
                                    drawSegment(Offset(midX - edgeLen / 2f, top), Offset(midX + edgeLen / 2f, top))
                                    drawSegment(Offset(midX - edgeLen / 2f, bottom), Offset(midX + edgeLen / 2f, bottom))
                                    drawSegment(Offset(left, midY - edgeLen / 2f), Offset(left, midY + edgeLen / 2f))
                                    drawSegment(Offset(right, midY - edgeLen / 2f), Offset(right, midY + edgeLen / 2f))
                                }
                            }

                            allStrokes.forEach { stroke ->
                                if (stroke.points.size >= 2) {
                                    reusableStrokePath.reset()
                                    val first = stroke.points.first()
                                    reusableStrokePath.moveTo(first.x * size.width, first.y * size.height)
                                    for (i in 1 until stroke.points.size) {
                                        val p = stroke.points[i]
                                        reusableStrokePath.lineTo(p.x * size.width, p.y * size.height)
                                    }
                                    drawPath(
                                        path = reusableStrokePath,
                                        color = stroke.color,
                                        style = Stroke(
                                            width = (stroke.strokeWidthFraction * minDim).coerceAtLeast(1.5.dp.toPx()),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (showOriginalPreview) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                        ) {
                            Text(
                                text = "ORIGINAL",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Sleek Darkroom Control Deck
        Surface(
            color = EditorPanelBg,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = EditorDivider)
                Spacer(Modifier.height(14.dp))

                when (activeTool) {
                    EditorTool.TRANSFORM -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            // Action buttons row
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TransformActionPill(
                                    icon = Icons.AutoMirrored.Filled.RotateRight,
                                    label = "Rotate",
                                    active = editorState.rotationDegrees != 0,
                                    onClick = {
                                        val delta = if (editorState.flipHorizontal xor editorState.flipVertical) 270 else 90
                                        val nextRatio = if (editorState.cropRatio == CropAspectRatio.SQUARE) {
                                            CropAspectRatio.SQUARE
                                        } else {
                                            CropAspectRatio.FREE
                                        }
                                        updateEditorState(
                                            editorState.copy(
                                                rotationDegrees = (editorState.rotationDegrees + delta) % 360,
                                                cropRatio = nextRatio,
                                                cropRect = rotateCropRect90Cw(editorState.cropRect),
                                                strokes = editorState.strokes.map(::transformStrokeForRotation90Cw)
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TransformActionPill(
                                    icon = Icons.Filled.Flip,
                                    label = "Flip H",
                                    active = editorState.flipHorizontal,
                                    onClick = {
                                        updateEditorState(
                                            editorState.copy(
                                                flipHorizontal = !editorState.flipHorizontal,
                                                cropRect = flipCropRectHorizontal(editorState.cropRect),
                                                strokes = editorState.strokes.map(::transformStrokeForFlipH)
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TransformActionPill(
                                    icon = Icons.Filled.Flip,
                                    label = "Flip V",
                                    active = editorState.flipVertical,
                                    onClick = {
                                        updateEditorState(
                                            editorState.copy(
                                                flipVertical = !editorState.flipVertical,
                                                cropRect = flipCropRectVertical(editorState.cropRect),
                                                strokes = editorState.strokes.map(::transformStrokeForFlipV)
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Aspect Ratio Pills
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                CropAspectRatio.entries.forEach { ratio ->
                                    val selected = editorState.cropRatio == ratio
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) accent else EditorChipBg,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                val rect = cropRectForRatio(ratio.ratio, rotatedImageRatio)
                                                updateEditorState(editorState.copy(cropRatio = ratio, cropRect = rect))
                                            }
                                    ) {
                                        Text(
                                            text = ratio.label,
                                            color = if (selected) onAccent else Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            // Resize Slider
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Scale",
                                    color = Color.White.copy(alpha = 0.72f),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(46.dp)
                                )
                                Slider(
                                    value = editorState.resizeScale,
                                    onValueChange = {
                                        beginSliderEdit()
                                        previewSliderEdit(editorState.copy(resizeScale = it))
                                    },
                                    onValueChangeFinished = { finishSliderEdit() },
                                    valueRange = 0.25f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = accent,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${(editorState.resizeScale * 100).toInt()}%",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(44.dp)
                                )
                            }
                        }
                    }

                    EditorTool.ADJUST -> {
                        val currentValue = activeAdjust.read(editorState)
                        val modified = activeAdjust.isModified(editorState)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Single active slider row with readout & reset
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = activeAdjust.label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = activeAdjust.formatValue(currentValue),
                                    color = if (modified) accent else Color.White.copy(alpha = 0.65f),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (modified) {
                                    IconButton(
                                        onClick = { updateEditorState(activeAdjust.write(editorState, activeAdjust.defaultValue)) }
                                    ) {
                                        Icon(
                                            Icons.Filled.Refresh,
                                            contentDescription = "Reset ${activeAdjust.label}",
                                            tint = Color.White.copy(alpha = 0.78f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Slider(
                                value = currentValue,
                                onValueChange = {
                                    beginSliderEdit()
                                    previewSliderEdit(activeAdjust.write(editorState, it))
                                },
                                onValueChangeFinished = { finishSliderEdit() },
                                valueRange = activeAdjust.range,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )

                            if (activeAdjust == AdjustParam.BLUR && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                Text(
                                    text = "Live blur preview requires Android 12+; effect applies on Save.",
                                    color = Color.White.copy(alpha = 0.56f),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }

                            // Horizontal parameter icon strip (Lightroom / iOS Photos style)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp)
                            ) {
                                AdjustParam.entries.forEach { param ->
                                    val selected = activeAdjust == param
                                    val changed = param.isModified(editorState)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .width(62.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) accent.copy(alpha = 0.22f) else EditorChipBg)
                                            .border(
                                                width = if (selected) 1.dp else 0.dp,
                                                color = if (selected) accent else Color.Transparent,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .clickable { activeAdjust = param }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Box {
                                            Icon(
                                                imageVector = param.icon,
                                                contentDescription = param.label,
                                                tint = if (selected) accent else Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            if (changed) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .align(Alignment.TopEnd)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                            }
                                        }
                                        Text(
                                            text = param.label,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    EditorTool.FILTERS -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            val thumb = filterThumbBitmap
                            EditorFilter.entries.forEach { f ->
                                val selected = editorState.filter == f
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { updateEditorState(editorState.copy(filter = f)) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(EditorChipBg)
                                            .border(
                                                width = if (selected) 2.dp else 0.5.dp,
                                                color = if (selected) accent else Color.White.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                    ) {
                                        if (thumb != null) {
                                            Image(
                                                bitmap = thumb.asImageBitmap(),
                                                contentDescription = f.label,
                                                contentScale = ContentScale.Crop,
                                                colorFilter = filterThumbColorFilters[f],
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        } else {
                                            Icon(
                                                Icons.Filled.FilterVintage,
                                                contentDescription = f.label,
                                                tint = Color.White.copy(alpha = 0.6f),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = f.label,
                                        color = if (selected) accent else Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    EditorTool.DRAW -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    DrawPalette.forEach { color ->
                                        val selected = color == brushColor
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .clickable { brushColor = color }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (selected) 30.dp else 24.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.3f),
                                                        shape = CircleShape
                                                    )
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (editorState.strokes.isNotEmpty()) {
                                            updateEditorState(editorState.copy(strokes = editorState.strokes.dropLast(1)))
                                        }
                                    },
                                    enabled = editorState.strokes.isNotEmpty()
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Undo stroke",
                                        tint = if (editorState.strokes.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f)
                                    )
                                }
                                TextButton(
                                    onClick = { updateEditorState(editorState.copy(strokes = emptyList())) },
                                    enabled = editorState.strokes.isNotEmpty()
                                ) {
                                    Text("Clear", color = if (editorState.strokes.isNotEmpty()) accent else Color.White.copy(alpha = 0.3f))
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    val dotDp = (brushSizeFraction * 520f).coerceIn(6f, 24f).dp
                                    Box(
                                        modifier = Modifier
                                            .size(dotDp)
                                            .clip(CircleShape)
                                            .background(brushColor)
                                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Slider(
                                    value = brushSizeFraction,
                                    onValueChange = { brushSizeFraction = it },
                                    valueRange = 0.005f..0.045f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = accent,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = EditorDivider)

                // Bottom Tool Switcher
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    EditorTool.entries.forEach { tool ->
                        val active = activeTool == tool
                        val tint = if (active) accent else Color.White.copy(alpha = 0.65f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) accent.copy(alpha = 0.15f) else Color.Transparent)
                                .clickable { activeTool = tool }
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                                .testTag("editor_tab_${tool.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = tool.label,
                                color = if (active) Color.White else tint,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransformActionPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rawPrimary = MaterialTheme.colorScheme.primary
    val accent = remember(rawPrimary) {
        if (rawPrimary.luminance() < 0.42f) lerp(rawPrimary, Color.White, 0.36f) else rawPrimary
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) accent.copy(alpha = 0.2f) else EditorChipBg,
        border = if (active) BorderStroke(1.dp, accent) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accent else Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

internal fun hasUnsavedEdits(
    state: EditorTransformState,
    baseline: EditorTransformState = EditorTransformState()
): Boolean = state != baseline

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

internal fun rotateCropRect90Cw(rect: NormalizedCropRect): NormalizedCropRect {
    val safe = rect.clamped()
    return NormalizedCropRect(
        left = 1f - safe.bottom,
        top = safe.left,
        right = 1f - safe.top,
        bottom = safe.right
    ).clamped()
}

internal fun flipCropRectHorizontal(rect: NormalizedCropRect): NormalizedCropRect {
    val safe = rect.clamped()
    return NormalizedCropRect(
        left = 1f - safe.right,
        top = safe.top,
        right = 1f - safe.left,
        bottom = safe.bottom
    ).clamped()
}

internal fun flipCropRectVertical(rect: NormalizedCropRect): NormalizedCropRect {
    val safe = rect.clamped()
    return NormalizedCropRect(
        left = safe.left,
        top = 1f - safe.bottom,
        right = safe.right,
        bottom = 1f - safe.top
    ).clamped()
}

internal fun transformStrokeForRotation90Cw(stroke: DrawStroke): DrawStroke = stroke.copy(
    points = stroke.points.map { Offset(1f - it.y, it.x) }
)

internal fun transformStrokeForFlipH(stroke: DrawStroke): DrawStroke = stroke.copy(
    points = stroke.points.map { Offset(1f - it.x, it.y) }
)

internal fun transformStrokeForFlipV(stroke: DrawStroke): DrawStroke = stroke.copy(
    points = stroke.points.map { Offset(it.x, 1f - it.y) }
)

/**
 * Computes the next crop rect for a drag gesture.
 * Returns Pair(updatedRect, shouldSwitchToFreeRatio).
 */
internal fun updateCropRectForDrag(
    old: NormalizedCropRect,
    dragMode: String,
    dx: Float,
    dy: Float,
    targetRatio: Float?,
    imageRatio: Float,
    minSize: Float = 0.04f
): Pair<NormalizedCropRect, Boolean> {
    if (dragMode == "move") {
        val width = old.right - old.left
        val height = old.bottom - old.top
        val left = (old.left + dx).coerceIn(0f, (1f - width).coerceAtLeast(0f))
        val top = (old.top + dy).coerceIn(0f, (1f - height).coerceAtLeast(0f))
        return NormalizedCropRect(left, top, left + width, top + height).clamped(minSize) to false
    }

    val isCorner = dragMode == "tl" || dragMode == "tr" || dragMode == "bl" || dragMode == "br"
    if (isCorner && targetRatio != null && targetRatio > 0f && imageRatio > 0f) {
        val k = targetRatio / imageRatio
        val anchorX = if (dragMode == "tl" || dragMode == "bl") old.right else old.left
        val anchorY = if (dragMode == "tl" || dragMode == "tr") old.bottom else old.top
        val movedX = if (dragMode == "tl" || dragMode == "bl") old.left + dx else old.right + dx
        val movedY = if (dragMode == "tl" || dragMode == "tr") old.top + dy else old.bottom + dy

        val maxNw = if (dragMode == "tl" || dragMode == "bl") anchorX else 1f - anchorX
        val maxNh = if (dragMode == "tl" || dragMode == "tr") anchorY else 1f - anchorY

        val rawNw = abs(movedX - anchorX).coerceAtLeast(minSize)
        val rawNh = abs(movedY - anchorY).coerceAtLeast(minSize)

        var nw: Float
        var nh: Float
        if (abs(dx) >= abs(dy)) {
            nw = rawNw
            nh = nw / k
        } else {
            nh = rawNh
            nw = nh * k
        }

        if (nw > maxNw) {
            nw = maxNw
            nh = nw / k
        }
        if (nh > maxNh) {
            nh = maxNh
            nw = nh * k
        }
        if (nw < minSize) {
            nw = minSize.coerceAtMost(maxNw)
            nh = (nw / k).coerceAtMost(maxNh)
        }
        if (nh < minSize) {
            nh = minSize.coerceAtMost(maxNh)
            nw = (nh * k).coerceAtMost(maxNw)
        }

        val left = if (dragMode == "tl" || dragMode == "bl") anchorX - nw else anchorX
        val right = if (dragMode == "tl" || dragMode == "bl") anchorX else anchorX + nw
        val top = if (dragMode == "tl" || dragMode == "tr") anchorY - nh else anchorY
        val bottom = if (dragMode == "tl" || dragMode == "tr") anchorY else anchorY + nh
        return NormalizedCropRect(left, top, right, bottom).clamped(minSize) to false
    }

    val freeNext = when (dragMode) {
        "tl" -> old.copy(left = (old.left + dx).coerceIn(0f, old.right - minSize), top = (old.top + dy).coerceIn(0f, old.bottom - minSize))
        "tr" -> old.copy(right = (old.right + dx).coerceIn(old.left + minSize, 1f), top = (old.top + dy).coerceIn(0f, old.bottom - minSize))
        "bl" -> old.copy(left = (old.left + dx).coerceIn(0f, old.right - minSize), bottom = (old.bottom + dy).coerceIn(old.top + minSize, 1f))
        "br" -> old.copy(right = (old.right + dx).coerceIn(old.left + minSize, 1f), bottom = (old.bottom + dy).coerceIn(old.top + minSize, 1f))
        "top" -> old.copy(top = (old.top + dy).coerceIn(0f, old.bottom - minSize))
        "bottom" -> old.copy(bottom = (old.bottom + dy).coerceIn(old.top + minSize, 1f))
        "left" -> old.copy(left = (old.left + dx).coerceIn(0f, old.right - minSize))
        "right" -> old.copy(right = (old.right + dx).coerceIn(old.left + minSize, 1f))
        else -> old
    }
    return freeNext.clamped(minSize) to (targetRatio != null)
}
