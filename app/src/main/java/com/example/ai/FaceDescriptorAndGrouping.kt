package com.example.ai

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

/**
 * Extracts a compact, L2-normalized pose/landmark + crop-appearance descriptor
 * from a detected face region so Omni Gallery can group similar faces locally
 * without uploading any biometric data.
 *
 * Clearly distinguished from deep identity embeddings (such as an optional
 * user-imported MobileFaceNet ONNX model).
 */
object FaceDescriptorExtractor {
    const val LANDMARK_MODEL_ID = "omni_face_landmark_v1"
    const val DEFAULT_SIMILARITY_THRESHOLD = 0.80f

    fun extractDescriptor(source: Bitmap, face: DetectedFaceInfo): FloatArray {
        val geom = face.landmarkRatios // 16 floats
        val cropVec = extractFaceCropAppearance(source, face) // 48 floats (4x4 RGB)
        val combined = FloatArray(geom.size + cropVec.size)
        for (i in geom.indices) combined[i] = geom[i] * 1.4f
        for (i in cropVec.indices) combined[geom.size + i] = cropVec[i]
        return VectorMath.l2Normalize(combined)
    }

    private fun extractFaceCropAppearance(source: Bitmap, face: DetectedFaceInfo): FloatArray {
        val w = source.width
        val h = source.height
        val x0 = (face.leftNorm * w).roundToInt().coerceIn(0, (w - 1).coerceAtLeast(0))
        val y0 = (face.topNorm * h).roundToInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        val x1 = (face.rightNorm * w).roundToInt().coerceIn(x0 + 1, w.coerceAtLeast(1))
        val y1 = (face.bottomNorm * h).roundToInt().coerceIn(y0 + 1, h.coerceAtLeast(1))

        val cropW = (x1 - x0).coerceAtLeast(1)
        val cropH = (y1 - y0).coerceAtLeast(1)
        val crop = Bitmap.createBitmap(source, x0, y0, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(crop, 16, 16, true)
        try {
            val pixels = IntArray(16 * 16)
            scaled.getPixels(pixels, 0, 16, 0, 0, 16, 16)
            val out = FloatArray(48)
            var idx = 0
            for (gy in 0 until 4) {
                for (gx in 0 until 4) {
                    var sr = 0f
                    var sg = 0f
                    var sb = 0f
                    for (y in gy * 4 until gy * 4 + 4) {
                        for (x in gx * 4 until gx * 4 + 4) {
                            val p = pixels[y * 16 + x]
                            sr += Color.red(p) / 255f
                            sg += Color.green(p) / 255f
                            sb += Color.blue(p) / 255f
                        }
                    }
                    out[idx++] = (sr / 16f) - 0.5f
                    out[idx++] = (sg / 16f) - 0.5f
                    out[idx++] = (sb / 16f) - 0.5f
                }
            }
            return out
        } finally {
            if (scaled !== crop && !scaled.isRecycled) scaled.recycle()
            if (crop !== source && !crop.isRecycled) crop.recycle()
        }
    }

    /**
     * Finds the best matching person group centroid above [threshold], returning
     * null when a new person group should be created.
     */
    fun findBestPersonMatch(
        vector: FloatArray,
        groupCentroids: Map<Long, FloatArray>,
        threshold: Float = DEFAULT_SIMILARITY_THRESHOLD
    ): Long? {
        var bestId: Long? = null
        var bestScore = threshold
        for ((personId, centroid) in groupCentroids) {
            val score = VectorMath.cosineSimilarity(vector, centroid)
            if (score >= bestScore) {
                bestScore = score
                bestId = personId
            }
        }
        return bestId
    }
}
