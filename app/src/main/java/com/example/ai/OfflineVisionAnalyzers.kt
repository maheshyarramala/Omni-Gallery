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
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.Closeable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DetectedLabel(
    val text: String,
    val confidence: Float
)

data class DetectedObjectInfo(
    val label: String,
    val confidence: Float,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val source: String = "MLKIT_OBJ",
    val modelId: String = "mlkit_object_detection_v1"
)

data class OcrResult(
    val text: String,
    val detectedScripts: String,
    val modelId: String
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
 * Unified offline vision facade backed by bundled ML Kit models:
 * - Latin (English) + Devanagari (Hindi) Text Recognition
 * - Whole-image Classification (Image Labeling)
 * - Object Detection with bounding boxes (5 coarse categories)
 * - Face Detection with landmarks
 * - Selfie Segmentation (person cutouts)
 *
 * Zero network calls, zero Firebase, zero API keys.
 */
class OfflineVisionAnalyzers : Closeable {

    private val latinTextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariTextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    private val imageLabeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.45f)
                .build()
        )
    }

    private val objectDetector by lazy {
        ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .enableClassification()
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

    suspend fun recognizeText(bitmap: Bitmap): String = recognizeMultilingualText(bitmap).text

    /**
     * Runs bundled Latin (English) and Devanagari (Hindi) offline OCR models,
     * merges unique lines for mixed-language photos, and reports detected scripts.
     */
    suspend fun recognizeMultilingualText(bitmap: Bitmap, extraText: String? = null): OcrResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val mergedLines = LinkedHashSet<String>()

        val latinText = runCatching { latinTextRecognizer.process(image).awaitResult().text }.getOrDefault("")
        latinText.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { mergedLines.add(it) }

        val devanagariText = runCatching { devanagariTextRecognizer.process(image).awaitResult().text }.getOrDefault("")
        devanagariText.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { mergedLines.add(it) }

        extraText?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { mergedLines.add(it) }

        val combined = mergedLines.joinToString("\n").trim()
        val scripts = detectScriptTags(combined)
        val modelId = if (!extraText.isNullOrBlank()) {
            "mlkit_latin_devanagari+onnx_ocr"
        } else {
            "mlkit_latin_devanagari_v1"
        }
        return OcrResult(text = combined, detectedScripts = scripts, modelId = modelId)
    }

    suspend fun detectLabels(bitmap: Bitmap, minConfidence: Float = 0.45f): List<DetectedLabel> {
        val image = InputImage.fromBitmap(bitmap, 0)
        return imageLabeler.process(image).awaitResult()
            .filter { it.confidence >= minConfidence }
            .sortedByDescending { it.confidence }
            .map { DetectedLabel(text = it.text.trim(), confidence = it.confidence) }
    }

    /**
     * Runs real bundled ML Kit Object Detection returning normalized bounding boxes
     * and coarse categories (distinct from whole-image classification labels).
     */
    suspend fun detectObjects(bitmap: Bitmap, minConfidence: Float = 0.40f): List<DetectedObjectInfo> {
        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        val image = InputImage.fromBitmap(bitmap, 0)
        val raw = objectDetector.process(image).awaitResult()
        val results = mutableListOf<DetectedObjectInfo>()
        for (obj in raw) {
            val box = obj.boundingBox
            val left = (box.left / w).coerceIn(0f, 1f)
            val top = (box.top / h).coerceIn(0f, 1f)
            val right = (box.right / w).coerceIn(0f, 1f)
            val bottom = (box.bottom / h).coerceIn(0f, 1f)
            if (right <= left + 0.01f || bottom <= top + 0.01f) continue
            val bestLabel = obj.labels.maxByOrNull { it.confidence }
            val labelText = bestLabel?.text?.takeIf { it.isNotBlank() } ?: "Object"
            val conf = (bestLabel?.confidence ?: 0.55f).coerceIn(0f, 1f)
            if (conf >= minConfidence) {
                results.add(
                    DetectedObjectInfo(
                        label = labelText,
                        confidence = conf,
                        leftNorm = left,
                        topNorm = top,
                        rightNorm = right,
                        bottomNorm = bottom,
                        source = "MLKIT_OBJ",
                        modelId = "mlkit_object_detection_v1"
                    )
                )
            }
        }
        return results.sortedByDescending { it.confidence }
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
            OnnxModelRunners.bilinearUpscaleFloatMask(raw, maskW, maskH, bitmap.width, bitmap.height)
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

    override fun close() {
        runCatching { latinTextRecognizer.close() }
        runCatching { devanagariTextRecognizer.close() }
        runCatching { imageLabeler.close() }
        runCatching { objectDetector.close() }
        runCatching { faceDetector.close() }
        runCatching { selfieSegmenter.close() }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result -> if (cont.isActive) cont.resume(result) }
        addOnFailureListener { error -> if (cont.isActive) cont.resumeWithException(error) }
        addOnCanceledListener { if (cont.isActive) cont.cancel() }
    }

    companion object {
        /**
         * Detects Unicode scripts present in OCR output (Latin/English, Devanagari/Hindi, Telugu).
         */
        fun detectScriptTags(text: String): String {
            var hasLatin = false
            var hasDevanagari = false
            var hasTelugu = false
            for (ch in text) {
                val code = ch.code
                when {
                    code in 0x0041..0x007A -> hasLatin = true
                    code in 0x0900..0x097F -> hasDevanagari = true
                    code in 0x0C00..0x0C7F -> hasTelugu = true
                }
            }
            val found = mutableListOf<String>()
            if (hasLatin) found.add("en")
            if (hasDevanagari) found.add("hi")
            if (hasTelugu) found.add("te")
            return when {
                found.isEmpty() -> "en"
                found.size == 1 -> found.first()
                else -> "multi:${found.joinToString(",")}"
            }
        }
    }
}
