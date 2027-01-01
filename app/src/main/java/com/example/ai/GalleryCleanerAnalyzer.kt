package com.example.ai

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.db.AiCleanerMetricsEntity
import com.example.data.model.MediaItemUi
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

data class CleanerGroup(
    val id: String,
    val title: String,
    val items: List<MediaItemUi>,
    val suggestedKeepId: Long?,
    val reclaimableBytes: Long,
    val confidencePercent: Int = 100,
    val explanation: String = "",
    val keepReason: String = ""
)

data class CleanerFlaggedItem(
    val item: MediaItemUi,
    val reason: String,
    val confidencePercent: Int,
    val qualityScore: Float
)

data class CleanerReport(
    val exactDuplicates: List<CleanerGroup> = emptyList(),
    val visuallySimilar: List<CleanerGroup> = emptyList(),
    val blurryPhotos: List<MediaItemUi> = emptyList(),
    val lowQualityPhotos: List<MediaItemUi> = emptyList(),
    val screenshots: List<MediaItemUi> = emptyList(),
    val documents: List<MediaItemUi> = emptyList(),
    val largeFiles: List<MediaItemUi> = emptyList(),
    val explanationsByMediaId: Map<Long, CleanerFlaggedItem> = emptyMap(),
    val protectedCountExcluded: Int = 0
) {
    val estimatedReclaimableBytes: Long
        get() = exactDuplicates.sumOf { it.reclaimableBytes } +
            visuallySimilar.sumOf { it.reclaimableBytes }
}

/**
 * Deterministic, 100% offline duplicate, similarity, blur, low-quality,
 * screenshot, document, and large-media analyzer with explainable scoring,
 * confidence indicators, and strict protection for Private Vault, locked/hidden
 * albums, and user-selected protected folders.
 */
object GalleryCleanerAnalyzer {
    const val BLUR_SHARPNESS_THRESHOLD = 45f
    const val LOW_QUALITY_SCORE_THRESHOLD = 42f
    const val LARGE_FILE_BYTES_THRESHOLD = 20L * 1024L * 1024L
    const val DEFAULT_DHASH_MAX_HAMMING = 7

    fun computeSha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun computeDHash64(source: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(source, 9, 8, true)
        try {
            val pixels = IntArray(9 * 8)
            scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val left = luminance(pixels[y * 9 + x])
                    val right = luminance(pixels[y * 9 + x + 1])
                    if (left > right) {
                        hash = hash or (1L shl bit)
                    }
                    bit++
                }
            }
            return hash
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun computeLaplacianSharpness(source: Bitmap, maxDim: Int = 256): Float {
        val w = source.width
        val h = source.height
        if (w < 4 || h < 4) return 0f
        val scale = (maxDim.toFloat() / maxOf(w, h).toFloat()).coerceAtMost(1f)
        val tw = (w * scale).toInt().coerceAtLeast(4)
        val th = (h * scale).toInt().coerceAtLeast(4)
        val scaled = if (tw == w && th == h) source else Bitmap.createScaledBitmap(source, tw, th, true)
        try {
            val pixels = IntArray(tw * th)
            scaled.getPixels(pixels, 0, tw, 0, 0, tw, th)
            val gray = FloatArray(tw * th) { i -> luminance(pixels[i]) }

            var sum = 0.0
            var sumSq = 0.0
            var count = 0
            for (y in 1 until th - 1) {
                val row = y * tw
                for (x in 1 until tw - 1) {
                    val lap = gray[row - tw + x] +
                        gray[row + tw + x] +
                        gray[row + x - 1] +
                        gray[row + x + 1] -
                        4f * gray[row + x]
                    sum += lap
                    sumSq += lap * lap
                    count++
                }
            }
            if (count <= 0) return 0f
            val mean = sum / count
            return ((sumSq / count) - (mean * mean)).coerceAtLeast(0.0).toFloat()
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }

    /**
     * Produces a 0..100 composite quality score combining resolution, sharpness, and bitrate/size.
     */
    fun computeQualityScore(
        width: Int,
        height: Int,
        sharpness: Float,
        sizeBytes: Long
    ): Float {
        val pixels = width.toLong() * height.toLong()
        val resScore = when {
            pixels <= 0L -> 50f
            pixels >= 4_000_000L -> 100f
            pixels >= 1_500_000L -> 80f
            pixels >= 500_000L -> 55f
            else -> 25f
        }
        val sharpScore = ((sharpness / 150f) * 100f).coerceIn(0f, 100f)
        val sizeScore = when {
            sizeBytes <= 0L -> 50f
            sizeBytes >= 1_000_000L -> 100f
            sizeBytes >= 250_000L -> 75f
            sizeBytes >= 60_000L -> 50f
            else -> 20f
        }
        return (0.40f * sharpScore + 0.40f * resScore + 0.20f * sizeScore).coerceIn(0f, 100f)
    }

    fun isLikelyScreenshot(displayName: String, relativePath: String): Boolean {
        val n = displayName.lowercase(Locale.ROOT)
        val p = relativePath.lowercase(Locale.ROOT)
        return p.contains("screenshot") || n.startsWith("screenshot") || n.startsWith("screen_")
    }

    fun isLikelyDocument(ocrWordCount: Int, labelNames: Set<String>): Boolean {
        val docLabels = setOf("document", "paper", "receipt", "text", "handwriting", "screenshot", "invoice", "page", "book")
        return ocrWordCount >= 12 || labelNames.any { it in docLabels }
    }

    fun buildReport(
        mediaItems: List<MediaItemUi>,
        metricsByMedia: Map<Long, AiCleanerMetricsEntity>,
        protectedBucketIds: Set<Long> = emptySet(),
        maxHamming: Int = DEFAULT_DHASH_MAX_HAMMING
    ): CleanerReport {
        var excludedProtected = 0
        val cleanableItems = mediaItems.filter { item ->
            val excluded = item.isPrivate || item.bucketId in protectedBucketIds
            if (excluded) excludedProtected++
            !excluded
        }
        val byId = cleanableItems.associateBy { it.id }

        // 1. Exact duplicate groups (SHA-256 = 100% confidence)
        val exactGroups = cleanableItems
            .mapNotNull { item -> metricsByMedia[item.id]?.sha256Hash?.let { it to item } }
            .groupBy({ it.first }, { it.second })
            .filter { it.value.size >= 2 }
            .map { (hash, items) ->
                val keepItem = pickBestItem(items, metricsByMedia)
                val keepId = keepItem?.id
                val reclaim = items.filter { it.id != keepId }.sumOf { it.sizeBytes }
                CleanerGroup(
                    id = "dup_$hash",
                    title = "Exact Duplicates (${items.size})",
                    items = items.sortedByDescending { it.id == keepId },
                    suggestedKeepId = keepId,
                    reclaimableBytes = reclaim,
                    confidencePercent = 100,
                    explanation = "Byte-for-byte identical SHA-256 hash",
                    keepReason = keepReasonFor(keepItem, items, metricsByMedia)
                )
            }
            .sortedByDescending { it.reclaimableBytes }

        val exactDupIds = exactGroups.flatMapTo(HashSet()) { g -> g.items.map { it.id } }

        // 2. Visually similar groups (64-bit dHash Hamming clustering)
        val candidates = cleanableItems.filter { item ->
            !item.isVideo && item.id !in exactDupIds && metricsByMedia[item.id]?.dhash64 != null
        }
        val visited = HashSet<Long>()
        val similarGroups = mutableListOf<CleanerGroup>()
        for (i in candidates.indices) {
            val seed = candidates[i]
            if (seed.id in visited) continue
            val seedHash = metricsByMedia[seed.id]?.dhash64 ?: continue
            val group = mutableListOf(seed)
            var maxDist = 0
            visited.add(seed.id)
            for (j in i + 1 until candidates.size) {
                val other = candidates[j]
                if (other.id in visited) continue
                val otherHash = metricsByMedia[other.id]?.dhash64 ?: continue
                val dist = hammingDistance(seedHash, otherHash)
                if (dist <= maxHamming) {
                    group.add(other)
                    visited.add(other.id)
                    if (dist > maxDist) maxDist = dist
                }
            }
            if (group.size >= 2) {
                val keepItem = pickBestItem(group, metricsByMedia)
                val keepId = keepItem?.id
                val reclaim = group.filter { it.id != keepId }.sumOf { it.sizeBytes }
                val simPct = (((64 - maxDist) / 64f) * 100f).toInt().coerceIn(50, 99)
                similarGroups.add(
                    CleanerGroup(
                        id = "sim_${seed.id}",
                        title = "Similar Photos (${group.size})",
                        items = group.sortedByDescending { it.id == keepId },
                        suggestedKeepId = keepId,
                        reclaimableBytes = reclaim,
                        confidencePercent = simPct,
                        explanation = "Perceptual dHash match (max distance $maxDist/64 bits)",
                        keepReason = keepReasonFor(keepItem, group, metricsByMedia)
                    )
                )
            }
        }

        // 3. Blurry & Low-Quality photos with explainable reasons
        val explanations = LinkedHashMap<Long, CleanerFlaggedItem>()
        val blurry = cleanableItems
            .filter { !it.isVideo && metricsByMedia[it.id]?.isBlurry == true }
            .sortedBy { metricsByMedia[it.id]?.sharpnessScore ?: Float.MAX_VALUE }
            .onEach { item ->
                val m = metricsByMedia[item.id]
                val sharp = m?.sharpnessScore ?: 0f
                val conf = (100 - (sharp / BLUR_SHARPNESS_THRESHOLD * 40f).toInt()).coerceIn(55, 96)
                val qs = m?.qualityScore?.takeIf { it > 0f }
                    ?: computeQualityScore(item.entity.width, item.entity.height, sharp, item.sizeBytes)
                explanations[item.id] = CleanerFlaggedItem(
                    item = item,
                    reason = m?.explanation?.ifBlank { "Soft focus (sharpness ${sharp.toInt()})" }
                        ?: "Soft focus (sharpness ${sharp.toInt()})",
                    confidencePercent = conf,
                    qualityScore = qs
                )
            }

        val lowQuality = cleanableItems
            .filter { item ->
                if (item.isVideo) return@filter false
                val m = metricsByMedia[item.id] ?: return@filter false
                val qs = if (m.qualityScore > 0f) m.qualityScore
                else computeQualityScore(item.entity.width, item.entity.height, m.sharpnessScore, item.sizeBytes)
                qs < LOW_QUALITY_SCORE_THRESHOLD
            }
            .sortedBy {
                val m = metricsByMedia[it.id]
                m?.qualityScore?.takeIf { s -> s > 0f }
                    ?: computeQualityScore(it.entity.width, it.entity.height, m?.sharpnessScore ?: 0f, it.sizeBytes)
            }
            .onEach { item ->
                if (item.id !in explanations) {
                    val m = metricsByMedia[item.id]
                    val qs = m?.qualityScore?.takeIf { it > 0f }
                        ?: computeQualityScore(item.entity.width, item.entity.height, m?.sharpnessScore ?: 0f, item.sizeBytes)
                    explanations[item.id] = CleanerFlaggedItem(
                        item = item,
                        reason = "Quality ${qs.toInt()}/100 (${item.entity.width}×${item.entity.height})",
                        confidencePercent = (100 - qs.toInt()).coerceIn(55, 95),
                        qualityScore = qs
                    )
                }
            }

        val screenshots = cleanableItems.filter {
            !it.isVideo && (metricsByMedia[it.id]?.isScreenshot == true ||
                isLikelyScreenshot(it.displayName, it.entity.relativePath))
        }.sortedByDescending { it.dateTaken }
            .onEach { item ->
                if (item.id !in explanations) {
                    explanations[item.id] = CleanerFlaggedItem(
                        item = item,
                        reason = "Screenshot folder or filename pattern",
                        confidencePercent = 92,
                        qualityScore = metricsByMedia[item.id]?.qualityScore ?: 75f
                    )
                }
            }

        val documents = cleanableItems.filter {
            !it.isVideo && metricsByMedia[it.id]?.isDocument == true
        }.sortedByDescending { it.dateTaken }
            .onEach { item ->
                if (item.id !in explanations) {
                    explanations[item.id] = CleanerFlaggedItem(
                        item = item,
                        reason = metricsByMedia[item.id]?.explanation?.ifBlank { "Document text/label match" }
                            ?: "Document text/label match",
                        confidencePercent = 82,
                        qualityScore = metricsByMedia[item.id]?.qualityScore ?: 70f
                    )
                }
            }

        val largeFiles = cleanableItems
            .filter { it.sizeBytes >= LARGE_FILE_BYTES_THRESHOLD }
            .sortedByDescending { it.sizeBytes }
            .onEach { item ->
                if (item.id !in explanations) {
                    explanations[item.id] = CleanerFlaggedItem(
                        item = item,
                        reason = "Large file (${item.sizeBytes / (1024 * 1024)} MB)",
                        confidencePercent = 100,
                        qualityScore = 100f
                    )
                }
            }

        return CleanerReport(
            exactDuplicates = exactGroups,
            visuallySimilar = similarGroups.sortedByDescending { it.reclaimableBytes },
            blurryPhotos = blurry.filter { it.id in byId },
            lowQualityPhotos = lowQuality.filter { it.id in byId },
            screenshots = screenshots,
            documents = documents,
            largeFiles = largeFiles,
            explanationsByMediaId = explanations,
            protectedCountExcluded = excludedProtected
        )
    }

    internal fun pickBestItemId(
        items: List<MediaItemUi>,
        metricsByMedia: Map<Long, AiCleanerMetricsEntity>
    ): Long? = pickBestItem(items, metricsByMedia)?.id

    private fun pickBestItem(
        items: List<MediaItemUi>,
        metricsByMedia: Map<Long, AiCleanerMetricsEntity>
    ): MediaItemUi? {
        return items.maxWithOrNull(
            compareBy<MediaItemUi> { it.isFavorite }
                .thenBy { !(metricsByMedia[it.id]?.isBlurry ?: false) }
                .thenBy { metricsByMedia[it.id]?.sharpnessScore ?: 0f }
                .thenBy { it.entity.width.toLong() * it.entity.height.toLong() }
                .thenBy { it.sizeBytes }
        )
    }

    private fun keepReasonFor(
        best: MediaItemUi?,
        all: List<MediaItemUi>,
        metricsByMedia: Map<Long, AiCleanerMetricsEntity>
    ): String {
        if (best == null) return ""
        val reasons = mutableListOf<String>()
        if (best.isFavorite) reasons.add("Marked favorite")
        val maxSharp = all.maxOfOrNull { metricsByMedia[it.id]?.sharpnessScore ?: 0f } ?: 0f
        if ((metricsByMedia[best.id]?.sharpnessScore ?: 0f) >= maxSharp && maxSharp > 0f) {
            reasons.add("Sharpest focus")
        }
        val maxRes = all.maxOfOrNull { it.entity.width.toLong() * it.entity.height.toLong() } ?: 0L
        if (best.entity.width.toLong() * best.entity.height.toLong() >= maxRes && maxRes > 0L) {
            reasons.add("Highest resolution")
        }
        return if (reasons.isEmpty()) "Best overall quality" else "Keep: ${reasons.joinToString(", ")}"
    }

    private fun luminance(pixel: Int): Float =
        0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)
}
