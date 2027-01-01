package com.example.ai

import com.example.data.db.AiCleanerMetricsEntity
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPhotoLabelEntity
import com.example.data.db.PhotoMetadataEntity
import com.example.data.model.MediaItemUi
import com.example.data.model.TagChipInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import kotlin.math.abs

class AiCoreUnitTest {

    private fun fakeMedia(
        id: Long,
        name: String = "IMG_$id.jpg",
        bucket: String = "Camera",
        relPath: String = "DCIM/Camera/",
        isVideo: Boolean = false,
        isFavorite: Boolean = false,
        isPrivate: Boolean = false,
        width: Int = 1000,
        height: Int = 1000,
        sizeBytes: Long = 1_000_000L,
        tags: List<TagChipInfo> = emptyList()
    ) = MediaItemUi(
        entity = PhotoMetadataEntity(
            id = id,
            contentUri = "content://media/external/images/media/$id",
            displayName = name,
            relativePath = relPath,
            bucketId = 1L,
            bucketName = bucket,
            mimeType = if (isVideo) "video/mp4" else "image/jpeg",
            isVideo = isVideo,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            dateAdded = id * 1000L,
            dateModified = id * 1000L,
            dateTaken = id * 1000L
        ),
        isFavorite = isFavorite,
        isPrivate = isPrivate,
        tags = tags
    )

    @Test
    fun `vector math normalizes, measures cosine similarity, packs and clusters accurately`() {
        val norm = VectorMath.l2Normalize(floatArrayOf(3f, 4f))
        assertTrue(abs(norm[0] - 0.6f) < 1e-4f)
        assertTrue(abs(norm[1] - 0.8f) < 1e-4f)

        val same = VectorMath.cosineSimilarity(floatArrayOf(1f, 2f, 3f), floatArrayOf(2f, 4f, 6f))
        assertTrue(same > 0.999f)

        val ortho = VectorMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))
        assertTrue(abs(ortho) < 1e-4f)

        val original = floatArrayOf(0.25f, -0.5f, 1.75f, 0f)
        val roundTrip = VectorMath.unpackFloatArray(VectorMath.packFloatArray(original))
        assertEquals(original.size, roundTrip.size)
        for (i in original.indices) {
            assertTrue(abs(original[i] - roundTrip[i]) < 1e-6f)
        }

        val clusters = VectorMath.clusterEmbeddings(
            listOf(
                floatArrayOf(1f, 0.05f),
                floatArrayOf(0.99f, 0.08f),
                floatArrayOf(0f, 1f)
            ),
            similarityThreshold = 0.85f
        )
        assertEquals(clusters[0], clusters[1])
        assertTrue(clusters[2] != clusters[0])
    }

    @Test
    fun `semantic search matches synonyms, OCR text, tags while excluding dismissed and private items`() {
        val items = listOf(
            fakeMedia(1, name = "vacation_01.jpg"),
            fakeMedia(2, name = "doc_02.jpg"),
            fakeMedia(3, name = "secret.jpg", isPrivate = true),
            fakeMedia(4, name = "dismissed.jpg"),
            fakeMedia(5, name = "tagged.jpg", tags = listOf(TagChipInfo(1L, "Sunset", "#FF6600")))
        )
        val labels = mapOf(
            1L to listOf(AiPhotoLabelEntity(1L, "ocean", "Ocean", 0.92f)),
            3L to listOf(AiPhotoLabelEntity(3L, "beach", "Beach", 0.99f)),
            4L to listOf(AiPhotoLabelEntity(4L, "beach", "Beach", 0.95f, isDismissed = true))
        )
        val ocr = mapOf(
            2L to AiOcrTextEntity(2L, "Total Invoice $42.50", "total invoice $42.50", wordCount = 3)
        )

        val beachResults = SemanticSearchEngine.search("beaches", items, labels, ocr)
        assertEquals(listOf(1L), beachResults.map { it.mediaId })
        assertTrue(beachResults.first().reasons.any { it.contains("Ocean") })

        val receiptResults = SemanticSearchEngine.search("receipt", items, labels, ocr)
        assertEquals(listOf(2L), receiptResults.map { it.mediaId })
        assertTrue(receiptResults.first().reasons.contains("OCR text"))

        val sunsetResults = SemanticSearchEngine.search("sunset", items, labels, ocr)
        assertEquals(listOf(5L), sunsetResults.map { it.mediaId })
    }

    @Test
    fun `cleaner analyzer detects exact duplicates, similar dhash, blurry, screenshots, documents, large files and picks favorite best`() {
        val hashA = GalleryCleanerAnalyzer.computeSha256(ByteArrayInputStream("identical".toByteArray()))
        val hashB = GalleryCleanerAnalyzer.computeSha256(ByteArrayInputStream("identical".toByteArray()))
        assertEquals(hashA, hashB)

        val items = listOf(
            fakeMedia(1, sizeBytes = 2_000_000L, isFavorite = false),
            fakeMedia(2, sizeBytes = 2_000_000L, isFavorite = true),
            fakeMedia(3, sizeBytes = 1_500_000L),
            fakeMedia(4, sizeBytes = 1_500_000L),
            fakeMedia(5, name = "Screenshot_2026.png", relPath = "Pictures/Screenshots/"),
            fakeMedia(6, sizeBytes = 25L * 1024L * 1024L, isVideo = true),
            fakeMedia(7, name = "vault.jpg", isPrivate = true, sizeBytes = 50L * 1024L * 1024L)
        )
        val metrics = mapOf(
            1L to AiCleanerMetricsEntity(1L, sha256Hash = hashA, dhash64 = 0x1111L, sharpnessScore = 100f),
            2L to AiCleanerMetricsEntity(2L, sha256Hash = hashB, dhash64 = 0x1111L, sharpnessScore = 80f),
            3L to AiCleanerMetricsEntity(3L, sha256Hash = "u3", dhash64 = 0b11110000L, sharpnessScore = 12f, isBlurry = true),
            4L to AiCleanerMetricsEntity(4L, sha256Hash = "u4", dhash64 = 0b11110011L, sharpnessScore = 120f, isDocument = true),
            5L to AiCleanerMetricsEntity(5L, sha256Hash = "u5", dhash64 = 0x77777777L, isScreenshot = true),
            6L to AiCleanerMetricsEntity(6L, sha256Hash = "u6"),
            7L to AiCleanerMetricsEntity(7L, sha256Hash = hashA, isBlurry = true)
        )

        val report = GalleryCleanerAnalyzer.buildReport(items, metrics)
        assertEquals(1, report.exactDuplicates.size)
        assertEquals(2L, report.exactDuplicates.first().suggestedKeepId) // favorite wins
        assertEquals(2_000_000L, report.exactDuplicates.first().reclaimableBytes)

        assertEquals(1, report.visuallySimilar.size)
        assertEquals(4L, report.visuallySimilar.first().suggestedKeepId) // sharper wins

        assertEquals(listOf(3L), report.blurryPhotos.map { it.id })
        assertEquals(listOf(5L), report.screenshots.map { it.id })
        assertEquals(listOf(4L), report.documents.map { it.id })
        assertEquals(listOf(6L), report.largeFiles.map { it.id })
        // Private vault item 7 must never appear anywhere.
        assertFalse(report.exactDuplicates.flatMap { it.items }.any { it.id == 7L })
        assertFalse(report.blurryPhotos.any { it.id == 7L })
        assertFalse(report.largeFiles.any { it.id == 7L })
    }
}
