package com.example.ai

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DetectedLabel(
    val text: String,
    val confidence: Float
)

data class DetectedFaceInfo(
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val qualityScore: Float,
    val landmarkRatios: FloatArray
)

/**
 * Unified offline inference facade backed by bundled ML Kit models
 * (zero network calls, zero Firebase, zero API keys).
 */
class OfflineVisionAnalyzers : Closeable {

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.45f)
                .build()
        )
    }

    private val faceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.08f)
                .build()
        )
    }

    private val selfieSegmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .enableRawSizeMask()
                .build()
        )
    }

    suspend fun recognizeText(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        return textRecognizer.process(image).awaitResult().text.trim()
    }

    suspend fun detectLabels(bitmap: Bitmap, minConfidence: Float = 0.45f): List<DetectedLabel> {
        val image = InputImage.fromBitmap(bitmap, 0)
        return imageLabeler.process(image).awaitResult()
            .filter { it.confidence >= minConfidence }
            .sortedByDescending { it.confidence }
            .map { DetectedLabel(text = it.text.trim(), confidence = it.confidence) }
    }

    suspend fun detectFaces(bitmap: Bitmap): List<DetectedFaceInfo> {
        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        val image = InputImage.fromBitmap(bitmap, 0)
        val faces = faceDetector.process(image).awaitResult()
        return faces.mapNotNull { face -> toFaceInfo(face, w, h) }
    }

    /**
     * Returns a normalized alpha mask FloatArray sized [width * height] matching [bitmap].
     */
    suspend fun segmentSubject(bitmap: Bitmap): FloatArray? {
        val image = InputImage.fromBitmap(bitmap, 0)
        val mask = selfieSegmenter.process(image).awaitResult()
        val maskW = mask.width
        val maskH = mask.height
        val buffer = mask.buffer
        buffer.rewind()

        val raw = FloatArray(maskW * maskH)
        for (i in raw.indices) {
            raw[i] = buffer.float.coerceIn(0f, 1f)
        }
        return if (maskW == bitmap.width && maskH == bitmap.height) {
            raw
        } else {
            bilinearUpscaleMask(raw, maskW, maskH, bitmap.width, bitmap.height)
        }
    }

    private fun toFaceInfo(face: Face, imgW: Float, imgH: Float): DetectedFaceInfo? {
        val box = face.boundingBox
        val left = (box.left / imgW).coerceIn(0f, 1f)
        val top = (box.top / imgH).coerceIn(0f, 1f)
        val right = (box.right / imgW).coerceIn(0f, 1f)
        val bottom = (box.bottom / imgH).coerceIn(0f, 1f)
        val bw = (right - left)
        val bh = (bottom - top)
        if (bw < 0.03f || bh < 0.03f) return null

        val yawPenalty = (kotlin.math.abs(face.headEulerAngleY) / 90f).coerceIn(0f, 1f)
        val rollPenalty = (kotlin.math.abs(face.headEulerAngleZ) / 90f).coerceIn(0f, 1f)
        val areaScore = (bw * bh * 6f).coerceIn(0.1f, 1f)
        val quality = (areaScore * (1f - 0.35f * yawPenalty) * (1f - 0.2f * rollPenalty)).coerceIn(0f, 1f)

        val ratios = extractLandmarkRatios(face)
        return DetectedFaceInfo(left, top, right, bottom, quality, ratios)
    }

    private fun extractLandmarkRatios(face: Face): FloatArray {
        val box = face.boundingBox
        val bw = box.width().toFloat().coerceAtLeast(1f)
        val bh = box.height().toFloat().coerceAtLeast(1f)
        val cx = box.exactCenterX()
        val cy = box.exactCenterY()

        val types = intArrayOf(
            FaceLandmark.LEFT_EYE,
            FaceLandmark.RIGHT_EYE,
            FaceLandmark.NOSE_BASE,
            FaceLandmark.MOUTH_LEFT,
            FaceLandmark.MOUTH_RIGHT,
            FaceLandmark.MOUTH_BOTTOM,
            FaceLandmark.LEFT_CHEEK,
            FaceLandmark.RIGHT_CHEEK
        )
        val out = FloatArray(types.size * 2)
        for (i in types.indices) {
            val pos = face.getLandmark(types[i])?.position
            if (pos != null) {
                out[i * 2] = ((pos.x - cx) / bw).coerceIn(-1f, 1f)
                out[i * 2 + 1] = ((pos.y - cy) / bh).coerceIn(-1f, 1f)
            }
        }
        return out
    }

    private fun bilinearUpscaleMask(
        src: FloatArray,
        sw: Int,
        sh: Int,
        dw: Int,
        dh: Int
    ): FloatArray {
        if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0) return FloatArray(0)
        val dst = FloatArray(dw * dh)
        val scaleX = (sw - 1).coerceAtLeast(1).toFloat() / (dw - 1).coerceAtLeast(1)
        val scaleY = (sh - 1).coerceAtLeast(1).toFloat() / (dh - 1).coerceAtLeast(1)
        for (y in 0 until dh) {
            val sy = y * scaleY
            val y0 = sy.toInt().coerceIn(0, sh - 1)
            val y1 = (y0 + 1).coerceIn(0, sh - 1)
            val fy = sy - y0
            for (x in 0 until dw) {
                val sx = x * scaleX
                val x0 = sx.toInt().coerceIn(0, sw - 1)
                val x1 = (x0 + 1).coerceIn(0, sw - 1)
                val fx = sx - x0
                val v00 = src[y0 * sw + x0]
                val v10 = src[y0 * sw + x1]
                val v01 = src[y1 * sw + x0]
                val v11 = src[y1 * sw + x1]
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                dst[y * dw + x] = (top + (bot - top) * fy).coerceIn(0f, 1f)
            }
        }
        return dst
    }

    override fun close() {
        runCatching { textRecognizer.close() }
        runCatching { imageLabeler.close() }
        runCatching { faceDetector.close() }
        runCatching { selfieSegmenter.close() }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { error ->
            if (cont.isActive) cont.resumeWithException(error)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
