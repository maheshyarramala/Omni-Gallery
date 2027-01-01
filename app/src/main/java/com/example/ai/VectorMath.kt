package com.example.ai

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Pure numeric helpers for float32 embeddings, compact Room BLOB serialization,
 * cosine similarity, and agglomerative face clustering.
 */
object VectorMath {

    fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vector) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat()
        if (norm <= 1e-8f) return vector.copyOf()
        return FloatArray(vector.size) { i -> vector[i] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom <= 1e-12) return 0f
        return (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    fun packFloatArray(vector: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in vector) buffer.putFloat(v)
        return buffer.array()
    }

    fun unpackFloatArray(bytes: ByteArray): FloatArray {
        if (bytes.size < 4 || bytes.size % 4 != 0) return FloatArray(0)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 4) { buffer.getFloat() }
    }

    /**
     * Computes average-normalized centroid of a group of vectors.
     */
    fun computeCentroid(vectors: List<FloatArray>): FloatArray {
        if (vectors.isEmpty()) return FloatArray(0)
        val dim = vectors.first().size
        val sum = FloatArray(dim)
        var count = 0
        for (vec in vectors) {
            if (vec.size != dim) continue
            for (i in 0 until dim) sum[i] += vec[i]
            count++
        }
        if (count == 0) return FloatArray(0)
        for (i in 0 until dim) sum[i] /= count.toFloat()
        return l2Normalize(sum)
    }

    /**
     * Assigns each item embedding to the most similar existing cluster centroid
     * above [similarityThreshold], or creates a new cluster. Returns a map of
     * item index -> cluster index.
     */
    fun clusterEmbeddings(
        embeddings: List<FloatArray>,
        similarityThreshold: Float = 0.72f
    ): IntArray {
        val assignments = IntArray(embeddings.size) { -1 }
        val clusterSums = mutableListOf<FloatArray>()
        val clusterCounts = mutableListOf<Int>()

        for (i in embeddings.indices) {
            val vec = l2Normalize(embeddings[i])
            if (vec.isEmpty()) continue
            var bestCluster = -1
            var bestScore = similarityThreshold

            for (c in clusterSums.indices) {
                val count = clusterCounts[c].toFloat()
                val centroid = FloatArray(clusterSums[c].size) { d -> clusterSums[c][d] / count }
                val score = cosineSimilarity(vec, centroid)
                if (score >= bestScore) {
                    bestScore = score
                    bestCluster = c
                }
            }

            if (bestCluster >= 0) {
                assignments[i] = bestCluster
                val acc = clusterSums[bestCluster]
                if (acc.size == vec.size) {
                    for (d in vec.indices) acc[d] += vec[d]
                    clusterCounts[bestCluster] = clusterCounts[bestCluster] + 1
                }
            } else {
                val newIdx = clusterSums.size
                assignments[i] = newIdx
                clusterSums.add(vec.copyOf())
                clusterCounts.add(1)
            }
        }
        return assignments
    }
}
