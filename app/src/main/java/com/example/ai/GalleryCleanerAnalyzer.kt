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
    val reclaimableBytes: Long
)

data class CleanerReport(
    val exactDuplicates: List<CleanerGroup> = emptyList(),
    val visuallySimilar: List<CleanerGroup> = emptyList(),
    val blurryPhotos: List<MediaItemUi> = emptyList(),
    val screenshots: List<MediaItemUi> = emptyList(),
    val documents: List<MediaItemUi> = emptyList(),
    val largeFiles: List<MediaItemUi> = emptyList()
) {
    val estimatedReclaimableBytes: Long
        get() = exactDuplicates.sumOf { it.reclaimableBytes } +
            visuallySimilar.sumOf { it.reclaimableBytes }
}

/**
 * Deterministic, 100% offline duplicate, similarity, blur, screenshot,
 * document, and large-media analyzer for AI Gallery Cleaner.
 */
object GalleryCleanerAnalyzer {
    const val BLUR_SHARPNESS_THRESHOLD = 45f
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

    /**
     * 64-bit perceptual difference hash (dHash) over a 9×8 grayscale downsample.
     */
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

    /**
     * Computes variance of a 3×3 discrete Laplacian kernel over a bounded grayscale copy.
     * Lower values indicate less high-frequency detail (blurry or soft focus).
     */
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
        maxHamming: Int = DEFAULT_DHASH_MAX_HAMMING
    ): CleanerReport {
        val publicItems = mediaItems.filterNot { it.isPrivate }
        val byId = publicItems.associateBy { it.id }

        // 1. Exact duplicate groups (SHA-256)
        val exactGroups = publicItems
            .mapNotNull { item -> metricsByMedia[item.id]?.sha256Hash?.let { it to item } }
            .groupBy({ it.first }, { it.second })
            .filter { it.value.size >= 2 }
            .map { (hash, items) ->
                val keepId = pickBestItemId(items, metricsByMedia)
                val reclaim = items.filter { it.id != keepId }.sumOf { it.sizeBytes }
                CleanerGroup(
                    id = "dup_$hash",
                    title = "Exact Duplicates (${items.size})",
                    items = items.sortedByDescending { it.id == keepId },
                    suggestedKeepId = keepId,
                    reclaimableBytes = reclaim
                )
            }
            .sortedByDescending { it.reclaimableBytes }

        val exactDupIds = exactGroups.flatMapTo(HashSet()) { g -> g.items.map { it.id } }

        // 2. Visually similar groups (64-bit dHash Hamming clustering)
        val candidates = publicItems.filter { item ->
            !item.isVideo && item.id !in exactDupIds && metricsByMedia[item.id]?.dhash64 != null
        }
        val visited = HashSet<Long>()
        val similarGroups = mutableListOf<CleanerGroup>()
        for (i in candidates.indices) {
            val seed = candidates[i]
            if (seed.id in visited) continue
            val seedHash = metricsByMedia[seed.id]?.dhash64 ?: continue
            val group = mutableListOf(seed)
            visited.add(seed.id)
            for (j in i + 1 until candidates.size) {
                val other = candidates[j]
                if (other.id in visited) continue
                val otherHash = metricsByMedia[other.id]?.dhash64 ?: continue
                if (hammingDistance(seedHash, otherHash) <= maxHamming) {
                    group.add(other)
                    visited.add(other.id)
                }
            }
            if (group.size >= 2) {
                val keepId = pickBestItemId(group, metricsByMedia)
                val reclaim = group.filter { it.id != keepId }.sumOf { it.sizeBytes }
                similarGroups.add(
                    CleanerGroup(
                        id = "sim_${seed.id}",
                        title = "Similar Photos (${group.size})",
                        items = group.sortedByDescending { it.id == keepId },
                        suggestedKeepId = keepId,
                        reclaimableBytes = reclaim
                    )
                )
            }
        }

        // 3. Potentially blurry photos
        val blurry = publicItems
            .filter { !it.isVideo && metricsByMedia[it.id]?.isBlurry == true }
            .sortedBy { metricsByMedia[it.id]?.sharpnessScore ?: Float.MAX_VALUE }

        // 4. Screenshots & Documents
        val screenshots = publicItems.filter {
            !it.isVideo && (metricsByMedia[it.id]?.isScreenshot == true ||
                isLikelyScreenshot(it.displayName, it.entity.relativePath))
        }.sortedByDescending { it.dateTaken }

        val documents = publicItems.filter {
            !it.isVideo && metricsByMedia[it.id]?.isDocument == true
        }.sortedByDescending { it.dateTaken }

        // 5. Large media files
        val largeFiles = publicItems
            .filter { it.sizeBytes >= LARGE_FILE_BYTES_THRESHOLD }
            .sortedByDescending { it.sizeBytes }

        // Sanity filter so every ID maps cleanly to visible public media.
        return CleanerReport(
            exactDuplicates = exactGroups,
            visuallySimilar = similarGroups.sortedByDescending { it.reclaimableBytes },
            blurryPhotos = blurry.filter { it.id in byId },
            screenshots = screenshots,
            documents = documents,
            largeFiles = largeFiles
        )
    }

    internal fun pickBestItemId(
        items: List<MediaItemUi>,
        metricsByMedia: Map<Long, AiCleanerMetricsEntity>
    ): Long? {
        return items.maxWithOrNull(
            compareBy<MediaItemUi> { it.isFavorite }
                .thenBy { !(metricsByMedia[it.id]?.isBlurry ?: false) }
                .thenBy { metricsByMedia[it.id]?.sharpnessScore ?: 0f }
                .thenBy { it.entity.width.toLong() * it.entity.height.toLong() }
                .thenBy { it.sizeBytes }
        )?.id
    }

    private fun luminance(pixel: Int): Float =
        0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)
}
