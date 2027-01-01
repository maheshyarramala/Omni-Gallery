package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Path
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.exifinterface.media.ExifInterface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class EditorFilter(val label: String) {
    NONE("Original"),
    VIVID("Vivid"),
    BW("B&W"),
    SEPIA("Sepia"),
    WARM("Warm"),
    COOL("Cool"),
    CONTRAST("Punch"),
    FADE("Fade")
}

enum class CropAspectRatio(val label: String, val ratio: Float?) {
    FREE("Full", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_TWO("3:2", 3f / 2f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f)
}

data class DrawStroke(
    val points: List<Offset>, // Normalized 0..1 relative to image dimensions
    val color: Color,
    val strokeWidthFraction: Float
)

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    fun clamped(minSize: Float = 0.04f): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f - minSize)
        val t = top.coerceIn(0f, 1f - minSize)
        val r = right.coerceIn(l + minSize, 1f)
        val b = bottom.coerceIn(t + minSize, 1f)
        return NormalizedCropRect(l, t, r, b)
    }
}

data class EditorTransformState(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRatio: CropAspectRatio = CropAspectRatio.FREE,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val brightness: Float = 0f,     // -100..100
    val contrast: Float = 1f,       // 0.5..1.8
    val saturation: Float = 1f,     // 0..2
    val exposure: Float = 0f,       // -2..2 EV
    val warmth: Float = 0f,         // -100..100
    val tint: Float = 0f,           // -100..100
    val vignette: Float = 0f,       // 0..100
    val blur: Float = 0f,           // 0..100
    val sharpen: Float = 0f,        // 0..100
    val filter: EditorFilter = EditorFilter.NONE,
    val resizeScale: Float = 1f,    // 0.25..1.0
    val strokes: List<DrawStroke> = emptyList()
)

internal fun exifOrientationMatrix(orientation: Int): Matrix = Matrix().apply {
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            setRotate(90f)
            postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            setRotate(-90f)
            postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
    }
}


internal fun mapStrokeToCrop(
    stroke: DrawStroke,
    crop: NormalizedCropRect,
    sourceWidth: Int,
    sourceHeight: Int
): DrawStroke {
    val safeCrop = crop.clamped()
    val cropWidth = (safeCrop.right - safeCrop.left).coerceAtLeast(0.0001f)
    val cropHeight = (safeCrop.bottom - safeCrop.top).coerceAtLeast(0.0001f)
    val fullMinDimension = minOf(sourceWidth, sourceHeight).coerceAtLeast(1).toFloat()
    val cropMinDimension = minOf(sourceWidth * cropWidth, sourceHeight * cropHeight).coerceAtLeast(1f)
    return stroke.copy(
        points = stroke.points.map { point ->
            Offset(
                x = (point.x - safeCrop.left) / cropWidth,
                y = (point.y - safeCrop.top) / cropHeight
            )
        },
        strokeWidthFraction = stroke.strokeWidthFraction * fullMinDimension / cropMinDimension
    )
}


internal fun applyBlurAndSharpen(source: Bitmap, blur: Float, sharpen: Float): Bitmap {
    val blurAmount = blur.coerceIn(0f, 100f) / 100f
    val sharpenAmount = sharpen.coerceIn(0f, 100f) / 100f * 1.5f
    if (blurAmount <= 0f && sharpenAmount <= 0f) return source

    val width = source.width
    val height = source.height
    if (width <= 0 || height <= 0) return source

    // Keep only one full-frame working buffer. The previous implementation held
    // four full-size IntArrays at once, which could consume over 100 MB for a
    // 2560x2560 export in addition to the source and destination bitmaps.
    val horizontal = IntArray(width * height)
    val sourceRow = IntArray(width)
    val outputRow = IntArray(width)
    val radius = (1 + (blurAmount * 9f).toInt()).coerceIn(1, 10)
    val window = radius * 2 + 1

    fun channel(pixel: Int, shift: Int) = (pixel ushr shift) and 0xff

    // O(W * H) sliding-window horizontal pass (independent of radius).
    for (y in 0 until height) {
        source.getPixels(sourceRow, 0, width, 0, y, width, 1)
        val rowOffset = y * width
        var sumA = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0
        for (dx in -radius..radius) {
            val pixel = sourceRow[dx.coerceIn(0, width - 1)]
            sumA += channel(pixel, 24)
            sumR += channel(pixel, 16)
            sumG += channel(pixel, 8)
            sumB += channel(pixel, 0)
        }
        for (x in 0 until width) {
            horizontal[rowOffset + x] =
                ((sumA / window) shl 24) or ((sumR / window) shl 16) or
                ((sumG / window) shl 8) or (sumB / window)
            if (x + 1 < width) {
                val outPixel = sourceRow[(x - radius).coerceIn(0, width - 1)]
                val inPixel = sourceRow[(x + radius + 1).coerceIn(0, width - 1)]
                sumA += channel(inPixel, 24) - channel(outPixel, 24)
                sumR += channel(inPixel, 16) - channel(outPixel, 16)
                sumG += channel(inPixel, 8) - channel(outPixel, 8)
                sumB += channel(inPixel, 0) - channel(outPixel, 0)
            }
        }
    }

    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        // O(W * H) sliding-window vertical pass using column running sums so we keep
        // only a single full-frame buffer in memory (alpha channel is preserved directly).
        val colSumR = IntArray(width)
        val colSumG = IntArray(width)
        val colSumB = IntArray(width)

        for (dy in -radius..radius) {
            val sy = dy.coerceIn(0, height - 1)
            val rowOffset = sy * width
            for (x in 0 until width) {
                val pixel = horizontal[rowOffset + x]
                colSumR[x] += channel(pixel, 16)
                colSumG[x] += channel(pixel, 8)
                colSumB[x] += channel(pixel, 0)
            }
        }

        fun mix(base: Int, blurred: Int): Int {
            val b = base.toFloat()
            val value = b * (1f - blurAmount) +
                blurred * blurAmount + (b - blurred) * sharpenAmount
            return value.toInt().coerceIn(0, 255)
        }

        for (y in 0 until height) {
            source.getPixels(sourceRow, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val original = sourceRow[x]
                val blurredR = colSumR[x] / window
                val blurredG = colSumG[x] / window
                val blurredB = colSumB[x] / window
                outputRow[x] = (channel(original, 24) shl 24) or
                    (mix(channel(original, 16), blurredR) shl 16) or
                    (mix(channel(original, 8), blurredG) shl 8) or
                    mix(channel(original, 0), blurredB)
            }
            output.setPixels(outputRow, 0, width, 0, y, width, 1)

            if (y + 1 < height) {
                val outRowOffset = (y - radius).coerceIn(0, height - 1) * width
                val inRowOffset = (y + radius + 1).coerceIn(0, height - 1) * width
                for (x in 0 until width) {
                    val outPixel = horizontal[outRowOffset + x]
                    val inPixel = horizontal[inRowOffset + x]
                    colSumR[x] += channel(inPixel, 16) - channel(outPixel, 16)
                    colSumG[x] += channel(inPixel, 8) - channel(outPixel, 8)
                    colSumB[x] += channel(inPixel, 0) - channel(outPixel, 0)
                }
            }
        }
        return output
    } catch (error: Throwable) {
        if (!output.isRecycled) output.recycle()
        throw error
    }
}

object ImageEditorProcessor {

    fun buildCombinedColorMatrix(
        brightness: Float,
        contrast: Float,
        saturation: Float,
        filter: EditorFilter,
        exposure: Float = 0f,
        warmth: Float = 0f,
        tint: Float = 0f
    ): ColorMatrix {
        val result = ColorMatrix()

        // Saturation
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        result.postConcat(satMatrix)

        // Contrast + Brightness
        val translate = brightness * 1.5f + (1f - contrast) * 128f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(bcMatrix)

        // Exposure is measured in EV stops. Warmth and tint are subtle channel offsets.
        val exposureMultiplier = Math.pow(2.0, exposure.coerceIn(-2f, 2f).toDouble()).toFloat()
        val warmthOffset = warmth.coerceIn(-100f, 100f) * 0.22f
        val tintOffset = tint.coerceIn(-100f, 100f) * 0.18f
        val toneMatrix = ColorMatrix(floatArrayOf(
            exposureMultiplier, 0f, 0f, 0f, warmthOffset,
            0f, exposureMultiplier, 0f, 0f, tintOffset,
            0f, 0f, exposureMultiplier, 0f, -warmthOffset,
            0f, 0f, 0f, 1f, 0f
        ))
        result.postConcat(toneMatrix)

        // Preset filter
        val filterMatrix = when (filter) {
            EditorFilter.NONE -> null
            EditorFilter.VIVID -> ColorMatrix().apply { setSaturation(1.45f) }
            EditorFilter.BW -> ColorMatrix().apply { setSaturation(0f) }
            EditorFilter.SEPIA -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            EditorFilter.WARM -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 14f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            EditorFilter.COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -8f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.15f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            EditorFilter.CONTRAST -> ColorMatrix(
                floatArrayOf(
                    1.32f, 0f, 0f, 0f, -32f,
                    0f, 1.32f, 0f, 0f, -32f,
                    0f, 0f, 1.32f, 0f, -32f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            EditorFilter.FADE -> ColorMatrix(
                floatArrayOf(
                    0.85f, 0f, 0f, 0f, 28f,
                    0f, 0.85f, 0f, 0f, 26f,
                    0f, 0f, 0.82f, 0f, 32f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        if (filterMatrix != null) {
            result.postConcat(filterMatrix)
        }
        return result
    }

    suspend fun loadSampledBitmap(context: Context, uri: Uri, maxDim: Int = 1800): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                    throw IllegalArgumentException("Unsupported or unreadable image")
                }

                var sample = 1
                while (boundsOpts.outWidth / sample > maxDim || boundsOpts.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: throw IllegalStateException("Could not decode image")

                val orientation = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }
                }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

                val matrix = exifOrientationMatrix(orientation)

                if (matrix.isIdentity()) {
                    decoded
                } else {
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                        .also { corrected -> if (corrected !== decoded) decoded.recycle() }
                }
            }.getOrNull()
        }

    suspend fun renderAndSaveEditedCopy(
        context: Context,
        sourceUri: Uri,
        originalDisplayName: String,
        state: EditorTransformState,
        format: String = "JPEG",
        quality: Int = 92,
        replaceOriginal: Boolean = false
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val base = loadSampledBitmap(context, sourceUri, maxDim = 2560)
                ?: throw IllegalStateException("Could not decode image for editing")

            // 1. Apply rotation & flips
            val matrix = Matrix().apply {
                postRotate(state.rotationDegrees.toFloat())
                postScale(
                    if (state.flipHorizontal) -1f else 1f,
                    if (state.flipVertical) -1f else 1f
                )
            }
            val transformed = Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true)
            if (transformed !== base) base.recycle()

            // 2. Apply the exact crop rectangle selected in the preview.
            // Coordinates are normalized against the EXIF-corrected, rotated image.
            val crop = state.cropRect.clamped()
            val cropLeft = (crop.left * transformed.width).toInt().coerceIn(0, transformed.width - 1)
            val cropTop = (crop.top * transformed.height).toInt().coerceIn(0, transformed.height - 1)
            val cropRight = (crop.right * transformed.width).toInt().coerceIn(cropLeft + 1, transformed.width)
            val cropBottom = (crop.bottom * transformed.height).toInt().coerceIn(cropTop + 1, transformed.height)
            val transformedWidth = transformed.width
            val transformedHeight = transformed.height
            val cropped = Bitmap.createBitmap(
                transformed,
                cropLeft,
                cropTop,
                cropRight - cropLeft,
                cropBottom - cropTop
            )
            if (cropped !== transformed) transformed.recycle()

            // 3. Apply resize scale
            val finalW = (cropped.width * state.resizeScale).toInt().coerceAtLeast(1)
            val finalH = (cropped.height * state.resizeScale).toInt().coerceAtLeast(1)
            val resultBitmap = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(resultBitmap)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(
                    buildCombinedColorMatrix(
                        brightness = state.brightness,
                        contrast = state.contrast,
                        saturation = state.saturation,
                        filter = state.filter,
                        exposure = state.exposure,
                        warmth = state.warmth,
                        tint = state.tint
                    )
                )
            }
            val dstRect = android.graphics.Rect(0, 0, finalW, finalH)
            val effectedBitmap = applyBlurAndSharpen(cropped, state.blur, state.sharpen)
            canvas.drawBitmap(effectedBitmap, null, dstRect, paint)
            if (effectedBitmap !== cropped && !effectedBitmap.isRecycled) effectedBitmap.recycle()
            if (state.vignette > 0f) {
                val radius = kotlin.math.hypot(finalW.toDouble() / 2.0, finalH.toDouble() / 2.0).toFloat()
                val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        finalW / 2f, finalH / 2f, radius,
                        intArrayOf(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK),
                        floatArrayOf(0.38f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    alpha = (state.vignette.coerceIn(0f, 100f) * 2.2f).toInt().coerceIn(0, 220)
                }
                canvas.drawRect(0f, 0f, finalW.toFloat(), finalH.toFloat(), vignettePaint)
            }
            cropped.recycle()

            // 4. Draw strokes in crop-local coordinates so they remain aligned after cropping.
            state.strokes.forEach { originalStroke ->
                val stroke = mapStrokeToCrop(originalStroke, crop, transformedWidth, transformedHeight)
                if (stroke.points.size >= 2) {
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.color.toArgb()
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = (stroke.strokeWidthFraction * minOf(finalW, finalH)).coerceAtLeast(3f)
                    }
                    val path = Path().apply {
                        val first = stroke.points.first()
                        moveTo(first.x * finalW, first.y * finalH)
                        for (i in 1 until stroke.points.size) {
                            val p = stroke.points[i]
                            lineTo(p.x * finalW, p.y * finalH)
                        }
                    }
                    canvas.drawPath(path, strokePaint)
                }
            }

            // 5. Save edited copy to Pictures/Omni Gallery Edited (original preserved!)
            val outputFormat = if (replaceOriginal) {
                when (context.contentResolver.getType(sourceUri)?.lowercase()) {
                    "image/png" -> "PNG"
                    "image/webp" -> "WEBP"
                    else -> "JPEG"
                }
            } else format.uppercase()
            val ext = when (outputFormat) {
                "PNG" -> "png"
                "WEBP" -> "webp"
                else -> "jpg"
            }
            val mime = when (outputFormat) {
                "PNG" -> "image/png"
                "WEBP" -> "image/webp"
                else -> "image/jpeg"
            }
            val compressFormat = when (outputFormat) {
                "PNG" -> Bitmap.CompressFormat.PNG
                "WEBP" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                else -> Bitmap.CompressFormat.JPEG
            }
            val cleanBase = originalDisplayName.substringBeforeLast('.').ifBlank { "photo" }
            val outName = "${cleanBase}_edited_${System.currentTimeMillis()}.$ext"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, outName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Omni Gallery Edited/")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val destUri = if (replaceOriginal) sourceUri else {
                context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not save edited image to MediaStore")
            }

            try {
                val compressed = context.contentResolver.openOutputStream(destUri, if (replaceOriginal) "wt" else "w")?.use { out ->
                    resultBitmap.compress(compressFormat, quality.coerceIn(50, 100), out)
                } ?: throw IllegalStateException("Failed to write edited image bytes")
                if (!compressed) throw IllegalStateException("Image encoder could not save this format")

                if (!replaceOriginal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val published = context.contentResolver.update(
                        destUri,
                        ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                    if (published <= 0) throw IllegalStateException("Could not publish edited image")
                }
                destUri
            } catch (error: Throwable) {
                if (!replaceOriginal) context.contentResolver.delete(destUri, null, null)
                throw error
            } finally {
                if (!resultBitmap.isRecycled) resultBitmap.recycle()
            }
        }
    }
}
