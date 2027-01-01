package com.example.ai

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPhotoLabelEntity
import com.example.data.model.MediaItemUi
import java.util.Locale
import kotlin.math.abs

data class SmartSearchMatch(
    val mediaId: Long,
    val score: Float,
    val reasons: List<String>
)

/**
 * Computes compact offline visual embeddings and evaluates natural-language
 * photo search queries across AI-detected labels, OCR text, manual tags,
 * filenames, and semantic synonym expansion.
 */
object SemanticSearchEngine {
    const val VISUAL_MODEL_ID = "omni_visual_semantic_v1"
    const val VISUAL_DIM = 64

    val SUGGESTED_QUERIES = listOf(
        "sunset", "mountains", "cars", "documents", "food", "pets", "beaches"
    )

    private val semanticSynonyms: Map<String, Set<String>> = mapOf(
        "sunset" to setOf("sunset", "sunrise", "dusk", "dawn", "horizon", "sky", "evening", "afterglow", "sun"),
        "sunrise" to setOf("sunrise", "sunset", "dawn", "morning", "horizon", "sky"),
        "mountain" to setOf("mountain", "mountains", "hill", "peak", "alp", "nature", "cliff", "ridge", "hiking"),
        "mountains" to setOf("mountain", "mountains", "hill", "peak", "nature", "ridge", "hiking"),
        "beach" to setOf("beach", "beaches", "ocean", "sea", "coast", "shore", "sand", "wave", "island", "water"),
        "beaches" to setOf("beach", "beaches", "ocean", "sea", "coast", "shore", "sand", "wave", "island"),
        "car" to setOf("car", "cars", "vehicle", "automobile", "sedan", "suv", "truck", "traffic", "road", "wheel"),
        "cars" to setOf("car", "cars", "vehicle", "automobile", "sedan", "suv", "truck", "traffic", "road"),
        "document" to setOf("document", "documents", "paper", "receipt", "text", "invoice", "letter", "page", "screenshot", "handwriting"),
        "documents" to setOf("document", "documents", "paper", "receipt", "text", "invoice", "letter", "page", "screenshot", "handwriting"),
        "receipt" to setOf("receipt", "invoice", "bill", "total", "tax", "document", "paper", "payment"),
        "food" to setOf("food", "meal", "dish", "cuisine", "restaurant", "dessert", "fruit", "vegetable", "coffee", "drink", "pizza", "cake"),
        "pet" to setOf("pet", "pets", "dog", "cat", "puppy", "kitten", "animal", "mammal", "bird"),
        "pets" to setOf("pet", "pets", "dog", "cat", "puppy", "kitten", "animal", "mammal", "bird"),
        "dog" to setOf("dog", "puppy", "canine", "pet", "animal", "hound"),
        "cat" to setOf("cat", "kitten", "feline", "pet", "animal"),
        "night" to setOf("night", "dark", "evening", "cityscape", "light", "neon", "moon", "star"),
        "flower" to setOf("flower", "flowers", "blossom", "petal", "plant", "garden", "rose"),
        "flowers" to setOf("flower", "flowers", "blossom", "petal", "plant", "garden"),
        "water" to setOf("water", "lake", "river", "ocean", "sea", "pool", "waterfall", "pond"),
        "forest" to setOf("forest", "tree", "trees", "wood", "jungle", "nature", "plant", "leaf"),
        "snow" to setOf("snow", "winter", "ice", "frost", "cold", "mountain", "ski"),
        "selfie" to setOf("selfie", "portrait", "face", "person", "smile", "people")
    )

    /**
     * Generates a 64-D L2-normalized visual descriptor over a 4×4 spatial grid
     * (mean R, G, B + edge/contrast) for fast offline similarity search.
     */
    fun computeVisualEmbedding(source: Bitmap): FloatArray {
        val scaled = if (source.width == 32 && source.height == 32) source
        else Bitmap.createScaledBitmap(source, 32, 32, true)
        try {
            val pixels = IntArray(32 * 32)
            scaled.getPixels(pixels, 0, 32, 0, 0, 32, 32)
            val vec = FloatArray(VISUAL_DIM)
            var idx = 0
            for (gy in 0 until 4) {
                for (gx in 0 until 4) {
                    var sumR = 0f
                    var sumG = 0f
                    var sumB = 0f
                    var edgeSum = 0f
                    val startY = gy * 8
                    val startX = gx * 8
                    for (y in startY until startY + 8) {
                        for (x in startX until startX + 8) {
                            val p = pixels[y * 32 + x]
                            val r = Color.red(p) / 255f
                            val g = Color.green(p) / 255f
                            val b = Color.blue(p) / 255f
                            sumR += r
                            sumG += g
                            sumB += b
                            if (x + 1 < 32) {
                                val next = pixels[y * 32 + x + 1]
                                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                                val nLum = 0.299f * (Color.red(next) / 255f) +
                                    0.587f * (Color.green(next) / 255f) +
                                    0.114f * (Color.blue(next) / 255f)
                                edgeSum += abs(lum - nLum)
                            }
                        }
                    }
                    vec[idx++] = sumR / 64f
                    vec[idx++] = sumG / 64f
                    vec[idx++] = sumB / 64f
                    vec[idx++] = edgeSum / 64f
                }
            }
            return VectorMath.l2Normalize(vec)
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }

    fun expandQueryTokens(rawQuery: String): Set<String> {
        val tokens = rawQuery.trim()
            .lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
        val expanded = LinkedHashSet<String>()
        for (token in tokens) {
            expanded.add(token)
            semanticSynonyms[token]?.let { expanded.addAll(it) }
            if (token.endsWith("s") && token.length > 3) {
                val singular = token.dropLast(1)
                expanded.add(singular)
                semanticSynonyms[singular]?.let { expanded.addAll(it) }
            }
        }
        return expanded
    }

    /**
     * Ranks photos matching a natural-language query across AI labels, OCR text,
     * manual tags, filenames, and optional visual embeddings.
     */
    fun search(
        query: String,
        mediaItems: List<MediaItemUi>,
        labelsByMedia: Map<Long, List<AiPhotoLabelEntity>>,
        ocrByMedia: Map<Long, AiOcrTextEntity>
    ): List<SmartSearchMatch> {
        val raw = query.trim().lowercase(Locale.ROOT)
        if (raw.length < 2) return emptyList()
        val expanded = expandQueryTokens(raw)
        if (expanded.isEmpty()) return emptyList()

        val matches = ArrayList<SmartSearchMatch>()
        for (item in mediaItems) {
            if (item.isPrivate) continue
            var score = 0f
            val reasons = LinkedHashSet<String>()

            // 1. AI Image Labeling matches (real ML Kit labels + confidence)
            val labels = labelsByMedia[item.id].orEmpty()
            for (lbl in labels) {
                if (lbl.isDismissed) continue
                val norm = lbl.normalizedLabel
                val exactHit = expanded.any { token -> norm == token }
                val partialHit = !exactHit && expanded.any { token -> token.length >= 3 && norm.contains(token) }
                if (exactHit) {
                    score += 0.9f * lbl.confidence.coerceIn(0.45f, 1f) + 0.35f
                    reasons.add("${lbl.label} ${(lbl.confidence * 100).toInt()}%")
                } else if (partialHit) {
                    score += 0.5f * lbl.confidence.coerceIn(0.45f, 1f)
                    reasons.add("${lbl.label} ${(lbl.confidence * 100).toInt()}%")
                }
            }

            // 2. OCR text recognition matches
            val ocr = ocrByMedia[item.id]
            if (ocr != null && ocr.wordCount > 0) {
                val text = ocr.normalizedText
                if (text.contains(raw)) {
                    score += 1.25f
                    reasons.add("OCR text")
                } else {
                    val tokenHits = expanded.count { it.length >= 3 && text.contains(it) }
                    if (tokenHits > 0) {
                        score += (tokenHits * 0.4f).coerceAtMost(1.0f)
                        reasons.add("OCR text")
                    }
                }
            }

            // 3. Manual user tags
            for (tag in item.tags) {
                val tn = tag.name.lowercase(Locale.ROOT)
                if (tn.contains(raw) || expanded.any { it == tn }) {
                    score += 1.1f
                    reasons.add("#${tag.name}")
                }
            }

            // 4. Filename / album match
            val nameLower = item.displayName.lowercase(Locale.ROOT)
            val bucketLower = item.bucketName.lowercase(Locale.ROOT)
            if (nameLower.contains(raw) || bucketLower.contains(raw)) {
                score += 0.55f
                reasons.add("Name")
            }

            if (score > 0.25f) {
                matches.add(
                    SmartSearchMatch(
                        mediaId = item.id,
                        score = score,
                        reasons = reasons.take(3)
                    )
                )
            }
        }
        return matches.sortedByDescending { it.score }
    }
}
