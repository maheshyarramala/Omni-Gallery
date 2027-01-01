package com.example.ai

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.media.applyBlurAndSharpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

enum class CutoutBackgroundMode(val label: String) {
    TRANSPARENT("Transparent"),
    SOLID_WHITE("White"),
    SOLID_BLACK("Black"),
    SOLID_EMERALD("Emerald"),
    SOLID_BLUE("Ocean"),
    BLURRED("Blur BG")
}

/**
 * Offline subject segmentation & background removal processor.
 * Uses ML Kit Selfie Segmentation masks and preserves original images by
 * exporting new PNG/JPEG copies into MediaStore.
 */
object BackgroundRemovalProcessor {

    /**
     * Pure-Kotlin alpha mask refinement:
     * 1. Morphological shrink/expand (erode if < 0, dilate if > 0) using separable min/max filter
     * 2. Separable box-blur feathering for soft edges
     * 3. Threshold remapping around [threshold] with [softness] transition band
     */
    fun refineMask(
        mask: FloatArray,
        width: Int,
        height: Int,
        threshold: Float = 0.50f,
        softness: Float = 0.25f,
        erodeDilateRadius: Int = 0
    ): FloatArray {
        require(mask.size == width * height) { "Mask size ${mask.size} does not match ${width}x${height}" }
        val radius = erodeDilateRadius.coerceIn(-4, 4)
        var current = if (radius != 0) {
            morphologicalFilter(mask, width, height, radius)
        } else {
            mask.copyOf()
        }

        val featherRadius = (softness * 6f).toInt().coerceIn(0, 4)
        if (featherRadius > 0) {
            current = boxBlurSeparable(current, width, height, featherRadius)
        }

        val halfBand = (softness * 0.45f).coerceIn(0.02f, 0.45f)
        val low = (threshold - halfBand).coerceIn(0f, 0.98f)
        val high = (threshold + halfBand).coerceIn(low + 0.02f, 1f)
        val span = high - low

        val out = FloatArray(current.size)
        for (i in current.indices) {
            out[i] = ((current[i] - low) / span).coerceIn(0f, 1f)
        }
        return out
    }

    private fun morphologicalFilter(src: FloatArray, w: Int, h: Int, signedRadius: Int): FloatArray {
        val dilate = signedRadius > 0
        val r = kotlin.math.abs(signedRadius)
        val temp = FloatArray(src.size)
        val out = FloatArray(src.size)

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var best = src[row + x]
                val x0 = (x - r).coerceAtLeast(0)
                val x1 = (x + r).coerceAtMost(w - 1)
                for (kx in x0..x1) {
                    val v = src[row + kx]
                    best = if (dilate) maxOf(best, v) else minOf(best, v)
                }
                temp[row + x] = best
            }
        }
        // Vertical pass
        for (y in 0 until h) {
            val y0 = (y - r).coerceAtLeast(0)
            val y1 = (y + r).coerceAtMost(h - 1)
            val row = y * w
            for (x in 0 until w) {
                var best = temp[row + x]
                for (ky in y0..y1) {
                    val v = temp[ky * w + x]
                    best = if (dilate) maxOf(best, v) else minOf(best, v)
                }
                out[row + x] = best
            }
        }
        return out
    }

    private fun boxBlurSeparable(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val temp = FloatArray(src.size)
        val out = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val x0 = (x - r).coerceAtLeast(0)
                val x1 = (x + r).coerceAtMost(w - 1)
                var sum = 0f
                for (kx in x0..x1) sum += src[row + kx]
                temp[row + x] = sum / (x1 - x0 + 1)
            }
        }
        for (y in 0 until h) {
            val y0 = (y - r).coerceAtLeast(0)
            val y1 = (y + r).coerceAtMost(h - 1)
            val count = (y1 - y0 + 1).toFloat()
            val row = y * w
            for (x in 0 until w) {
                var sum = 0f
                for (ky in y0..y1) sum += temp[ky * w + x]
                out[row + x] = sum / count
            }
        }
        return out
    }

    fun compositeSubjectMask(
        source: Bitmap,
        mask: FloatArray,
        mode: CutoutBackgroundMode,
        solidColor: Int = Color.WHITE,
        softEdgeLow: Float = 0.25f,
        softEdgeHigh: Float = 0.75f
    ): Bitmap {
        val w = source.width
        val h = source.height
        require(mask.size == w * h) { "Mask size ${mask.size} does not match bitmap ${w}x${h}" }

        val blurredBg = if (mode == CutoutBackgroundMode.BLURRED) {
            applyBlurAndSharpen(source, blur = 95f, sharpen = 0f)
        } else null

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val srcRow = IntArray(w)
        val bgRow = if (blurredBg != null) IntArray(w) else null
        val outRow = IntArray(w)
        val edgeSpan = (softEdgeHigh - softEdgeLow).coerceAtLeast(0.01f)

        try {
            val bgR = Color.red(solidColor)
            val bgG = Color.green(solidColor)
            val bgB = Color.blue(solidColor)

            for (y in 0 until h) {
                source.getPixels(srcRow, 0, w, 0, y, w, 1)
                if (blurredBg != null && bgRow != null) {
                    blurredBg.getPixels(bgRow, 0, w, 0, y, w, 1)
                }
                val offset = y * w
                for (x in 0 until w) {
                    val conf = mask[offset + x]
                    val alpha = ((conf - softEdgeLow) / edgeSpan).coerceIn(0f, 1f)
                    val fg = srcRow[x]
                    val fgR = Color.red(fg)
                    val fgG = Color.green(fg)
                    val fgB = Color.blue(fg)

                    outRow[x] = when (mode) {
                        CutoutBackgroundMode.TRANSPARENT -> {
                            val a = (alpha * Color.alpha(fg)).toInt().coerceIn(0, 255)
                            Color.argb(a, fgR, fgG, fgB)
                        }
                        CutoutBackgroundMode.BLURRED -> {
                            val bg = bgRow?.get(x) ?: fg
                            val r = (fgR * alpha + Color.red(bg) * (1f - alpha)).toInt().coerceIn(0, 255)
                            val g = (fgG * alpha + Color.green(bg) * (1f - alpha)).toInt().coerceIn(0, 255)
                            val b = (fgB * alpha + Color.blue(bg) * (1f - alpha)).toInt().coerceIn(0, 255)
                            Color.argb(255, r, g, b)
                        }
                        else -> {
                            val r = (fgR * alpha + bgR * (1f - alpha)).toInt().coerceIn(0, 255)
                            val g = (fgG * alpha + bgG * (1f - alpha)).toInt().coerceIn(0, 255)
                            val b = (fgB * alpha + bgB * (1f - alpha)).toInt().coerceIn(0, 255)
                            Color.argb(255, r, g, b)
                        }
                    }
                }
                output.setPixels(outRow, 0, w, 0, y, w, 1)
            }
            return output
        } finally {
            if (blurredBg != null && blurredBg !== source && !blurredBg.isRecycled) {
                blurredBg.recycle()
            }
        }
    }

    fun solidColorForMode(mode: CutoutBackgroundMode): Int = when (mode) {
        CutoutBackgroundMode.SOLID_WHITE -> Color.WHITE
        CutoutBackgroundMode.SOLID_BLACK -> Color.BLACK
        CutoutBackgroundMode.SOLID_EMERALD -> Color.parseColor("#1B6E53")
        CutoutBackgroundMode.SOLID_BLUE -> Color.parseColor("#1D5E96")
        else -> Color.WHITE
    }

    suspend fun exportCutoutToMediaStore(
        context: Context,
        bitmap: Bitmap,
        originalDisplayName: String,
        asTransparentPng: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val base = originalDisplayName.substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .take(48)
                .ifBlank { "photo" }
            val ext = if (asTransparentPng) "png" else "jpg"
            val mime = if (asTransparentPng) "image/png" else "image/jpeg"
            val name = "${base}_cutout_${System.currentTimeMillis()}.$ext"
            val relPath = "${Environment.DIRECTORY_PICTURES}/Omni Gallery Cutouts/"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create cutout file in gallery")

            try {
                context.contentResolver.openOutputStream(uri)?.use { out: OutputStream ->
                    val format = if (asTransparentPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    val quality = if (asTransparentPng) 100 else 94
                    check(bitmap.compress(format, quality, out)) { "Failed to encode cutout image" }
                } ?: throw IllegalStateException("Could not open cutout output stream")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    check(context.contentResolver.update(uri, done, null, null) > 0) {
                        "Could not publish cutout image"
                    }
                }
                uri
            } catch (error: Throwable) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                throw error
            }
        }
    }
}
