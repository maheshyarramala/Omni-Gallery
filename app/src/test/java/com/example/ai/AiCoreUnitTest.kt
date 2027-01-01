package com.example.ai

import com.example.data.db.AiCleanerMetricsEntity
import com.example.data.db.AiDetectedObjectEntity
import com.example.data.db.AiEmbeddingEntity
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
        bucketId: Long = 1L,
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
            bucketId = bucketId,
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
            listOf(floatArrayOf(1f, 0.05f), floatArrayOf(0.99f, 0.08f), floatArrayOf(0f, 1f)),
            similarityThreshold = 0.85f
        )
        assertEquals(clusters[0], clusters[1])
        assertTrue(clusters[2] != clusters[0])
    }

    @Test
    fun `semantic search uses real embeddings, detected objects, labels, multilingual OCR, and respects model isolation`() {
        val items = listOf(
            fakeMedia(1, name = "vacation_01.jpg"),
            fakeMedia(2, name = "doc_02.jpg"),
            fakeMedia(3, name = "secret.jpg", isPrivate = true),
            fakeMedia(4, name = "dismissed.jpg"),
            fakeMedia(5, name = "tagged.jpg", tags = listOf(TagChipInfo(1L, "Sunset", "#FF6600"))),
            fakeMedia(6, name = "object_box.jpg"),
            fakeMedia(7, name = "vector_match.jpg"),
            fakeMedia(8, name = "wrong_model.jpg")
        )
        val labels = mapOf(
            1L to listOf(AiPhotoLabelEntity(1L, "ocean", "Ocean", 0.92f)),
            3L to listOf(AiPhotoLabelEntity(3L, "beach", "Beach", 0.99f)),
            4L to listOf(AiPhotoLabelEntity(4L, "beach", "Beach", 0.95f, isDismissed = true))
        )
        val objects = mapOf(
            6L to listOf(AiDetectedObjectEntity(mediaId = 6L, label = "Bicycle", normalizedLabel = "bicycle", confidence = 0.88f, leftNorm = 0.1f, topNorm = 0.2f, rightNorm = 0.7f, bottomNorm = 0.8f))
        )
        val ocr = mapOf(
            2L to AiOcrTextEntity(2L, "రసీదు Total नमस्ते", "రసీదు total नमस्ते", wordCount = 3, detectedScripts = "multi:en,hi,te")
        )
        val embeddings = mapOf(
            7L to AiEmbeddingEntity(7L, AiModelsCatalog.MOBILECLIP_S0, 2, VectorMath.packFloatArray(floatArrayOf(1f, 0f))),
            8L to AiEmbeddingEntity(8L, "other_model", 2, VectorMath.packFloatArray(floatArrayOf(1f, 0f)))
        )

        val beachResults = SemanticSearchEngine.search("beaches", items, labels, ocr, objects)
        assertEquals(listOf(1L), beachResults.map { it.mediaId })
        assertTrue(beachResults.first().reasons.any { it.startsWith("Label:") })

        val objResults = SemanticSearchEngine.search("bicycle", items, labels, ocr, objects)
        assertEquals(listOf(6L), objResults.map { it.mediaId })
        assertTrue(objResults.first().reasons.any { it.startsWith("Obj:") })

        val hindiOcr = SemanticSearchEngine.search("नमस्ते", items, labels, ocr, objects)
        assertEquals(listOf(2L), hindiOcr.map { it.mediaId })

        val teluguOcr = SemanticSearchEngine.search("రసీదు", items, labels, ocr, objects)
        assertEquals(listOf(2L), teluguOcr.map { it.mediaId })

        val vecResults = SemanticSearchEngine.search(
            query = "golden hour",
            mediaItems = items,
            labelsByMedia = emptyMap(),
            ocrByMedia = emptyMap(),
            queryVector = floatArrayOf(0.99f, 0.1f),
            queryModelId = AiModelsCatalog.MOBILECLIP_S0,
            embeddingsByMedia = embeddings
        )
        assertEquals(listOf(7L), vecResults.map { it.mediaId }) // ID 8 excluded (model mismatch)
        assertTrue(vecResults.first().reasons.any { it.startsWith("Visual ") })
    }

    @Test
    fun `script detector identifies English, Hindi, Telugu and mixed scripts`() {
        assertEquals("en", OfflineVisionAnalyzers.detectScriptTags("Hello Invoice 2026"))
        assertEquals("hi", OfflineVisionAnalyzers.detectScriptTags("नमस्ते भारत"))
        assertEquals("te", OfflineVisionAnalyzers.detectScriptTags("హైదరాబాద్ బిల్లు"))
        assertEquals("multi:en,hi,te", OfflineVisionAnalyzers.detectScriptTags("Total नमस्ते తెలుగు"))
    }

    @Test
    fun `onnx contract validators, CTC decoder, CLIP tokenizer, and NMS work accurately`() {
        val validClip = OnnxModelContract(
            inputs = listOf(OnnxTensorContract("image", longArrayOf(1, 3, 224, 224), "FLOAT")),
            outputs = listOf(OnnxTensorContract("embedding", longArrayOf(1, 512), "FLOAT"))
        )
        assertTrue(OnnxModelRunners.validateMobileClipVision(validClip).first)

        val badClip = OnnxModelContract(
            inputs = listOf(OnnxTensorContract("ids", longArrayOf(1, 77), "INT64")),
            outputs = listOf(OnnxTensorContract("logits", longArrayOf(1, 512), "FLOAT"))
        )
        assertFalse(OnnxModelRunners.validateMobileClipVision(badClip).first)
        assertTrue(OnnxModelRunners.validateMobileClipText(badClip).first)

        // CTC greedy decoding: blank=0, 'a'=1, 'b'=2, 'c'=3
        val charset = listOf("a", "b", "c")
        // Steps: 'a', 'a' (collapse), blank, 'a', 'b', 'c' -> "aabc"
        val logits = floatArrayOf(
            0f, 9f, 0f, 0f,
            0f, 8f, 0f, 0f,
            9f, 0f, 0f, 0f,
            0f, 7f, 0f, 0f,
            0f, 0f, 9f, 0f,
            0f, 0f, 0f, 9f
        )
        assertEquals("aabc", OnnxModelRunners.decodeCtcGreedy(logits, 6, 4, charset))

        // CLIP tokenization
        val tokens = OnnxModelRunners.tokenizeTextForClip("sunset beach", mapOf("sunset" to 10L, "beach" to 20L), seqLen = 8)
        assertEquals(49406L, tokens[0])
        assertEquals(10L, tokens[1])
        assertEquals(20L, tokens[2])
        assertEquals(49407L, tokens[3])

        // NMS suppresses overlapping duplicate boxes of same class
        val b1 = DetectedObjectInfo("Dog", 0.9f, 0.1f, 0.1f, 0.5f, 0.5f)
        val b2 = DetectedObjectInfo("Dog", 0.7f, 0.12f, 0.12f, 0.52f, 0.52f)
        val b3 = DetectedObjectInfo("Cat", 0.8f, 0.12f, 0.12f, 0.52f, 0.52f)
        val kept = OnnxModelRunners.applyNms(listOf(b1, b2, b3), iouThreshold = 0.5f)
        assertEquals(2, kept.size)
        assertEquals("Dog", kept[0].label)
        assertEquals("Cat", kept[1].label)

        // U2Net mask min-max normalization
        val normMask = OnnxModelRunners.minMaxNormalizeMask(floatArrayOf(2f, 4f, 6f), 3)
        assertEquals(0f, normMask[0], 1e-4f)
        assertEquals(0.5f, normMask[1], 1e-4f)
        assertEquals(1f, normMask[2], 1e-4f)
    }

    @Test
    fun `cleaner analyzer protects vault and protected folders, computes explainable scores and picks best`() {
        val hashA = GalleryCleanerAnalyzer.computeSha256(ByteArrayInputStream("identical".toByteArray()))
        val hashB = GalleryCleanerAnalyzer.computeSha256(ByteArrayInputStream("identical".toByteArray()))
        assertEquals(hashA, hashB)

        val items = listOf(
            fakeMedia(1, sizeBytes = 2_000_000L, isFavorite = false),
            fakeMedia(2, sizeBytes = 2_000_000L, isFavorite = true),
            fakeMedia(3, sizeBytes = 100_000L, width = 320, height = 240),
            fakeMedia(4, sizeBytes = 1_500_000L),
            fakeMedia(5, name = "Screenshot_2026.png", relPath = "Pictures/Screenshots/"),
            fakeMedia(6, sizeBytes = 25L * 1024L * 1024L, isVideo = true),
            fakeMedia(7, name = "vault.jpg", isPrivate = true, sizeBytes = 50L * 1024L * 1024L),
            fakeMedia(8, name = "protected_dup.jpg", bucketId = 99L, sizeBytes = 2_000_000L)
        )
        val metrics = mapOf(
            1L to AiCleanerMetricsEntity(1L, sha256Hash = hashA, dhash64 = 0x1111L, sharpnessScore = 100f),
            2L to AiCleanerMetricsEntity(2L, sha256Hash = hashB, dhash64 = 0x1111L, sharpnessScore = 80f),
            3L to AiCleanerMetricsEntity(3L, sha256Hash = "u3", dhash64 = 0b11110000L, sharpnessScore = 12f, isBlurry = true, qualityScore = 22f),
            4L to AiCleanerMetricsEntity(4L, sha256Hash = "u4", dhash64 = 0b11110011L, sharpnessScore = 120f, isDocument = true, qualityScore = 88f),
            5L to AiCleanerMetricsEntity(5L, sha256Hash = "u5", dhash64 = 0x77777777L, isScreenshot = true),
            6L to AiCleanerMetricsEntity(6L, sha256Hash = "u6"),
            7L to AiCleanerMetricsEntity(7L, sha256Hash = hashA, isBlurry = true),
            8L to AiCleanerMetricsEntity(8L, sha256Hash = hashA, isBlurry = true)
        )

        val report = GalleryCleanerAnalyzer.buildReport(items, metrics, protectedBucketIds = setOf(99L))
        assertEquals(2, report.protectedCountExcluded) // ID 7 (vault) + ID 8 (protected folder)
        assertEquals(1, report.exactDuplicates.size)
        assertEquals(2L, report.exactDuplicates.first().suggestedKeepId)
        assertEquals(100, report.exactDuplicates.first().confidencePercent)
        assertTrue(report.exactDuplicates.first().keepReason.contains("favorite", ignoreCase = true))

        assertEquals(1, report.visuallySimilar.size)
        assertTrue(report.visuallySimilar.first().confidencePercent in 80..99)
        assertEquals(listOf(3L), report.blurryPhotos.map { it.id })
        assertEquals(listOf(3L), report.lowQualityPhotos.map { it.id })
        assertEquals(listOf(5L), report.screenshots.map { it.id })
        assertEquals(listOf(4L), report.documents.map { it.id })
        assertEquals(listOf(6L), report.largeFiles.map { it.id })
        assertFalse(report.exactDuplicates.flatMap { it.items }.any { it.id == 7L || it.id == 8L })
        assertTrue(report.explanationsByMediaId.containsKey(3L))
    }
}
