package com.example.ai

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.db.AiCleanerMetricsEntity
import com.example.data.db.AiDao
import com.example.data.db.AiEmbeddingEntity
import com.example.data.db.AiFaceEntity
import com.example.data.db.AiIndexStateEntity
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPersonGroupEntity
import com.example.data.db.AiPhotoLabelEntity
import com.example.data.media.ImageEditorProcessor
import com.example.data.prefs.AiSettings
import com.example.data.prefs.AiSettingsDataStore
import com.example.data.repository.GalleryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

data class AiWorkStatus(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val currentTask: String = "Idle",
    val lastError: String? = null
)

/**
 * Coordinates offline background AI indexing via WorkManager with pause/resume/cancel,
 * battery- and storage-aware constraints, bounded batches, orphan cleanup, and
 * strict privacy protections (never touches Private Vault, opt-in only for faces,
 * respects dismissed AI labels, never overwrites manual tags).
 */
class AiCoordinator(
    private val context: Context,
    private val repository: GalleryRepository,
    private val aiDao: AiDao,
    private val aiSettingsDataStore: AiSettingsDataStore,
    private val faceCipher: FaceEmbeddingCipher,
    private val modelManager: AiModelManager,
    private val onnxEngine: OnnxInferenceEngine
) {
    private val runMutex = Mutex()
    private val _workStatus = MutableStateFlow(AiWorkStatus())
    val workStatus: StateFlow<AiWorkStatus> = _workStatus.asStateFlow()

    val analyzers: OfflineVisionAnalyzers by lazy { OfflineVisionAnalyzers() }

    suspend fun enqueueIndexing(forceAll: Boolean = false) {
        val settings = aiSettingsDataStore.settingsFlow.first()
        if (settings.isProcessingPaused) {
            aiSettingsDataStore.setPaused(false)
        }
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(settings.requireChargingOrGoodBattery)
            .setRequiresStorageNotLow(true)
            .build()

        val request = OneTimeWorkRequestBuilder<AiIndexingWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(AiIndexingWorker.KEY_FORCE_ALL to forceAll))
            .addTag(WORK_NAME)
            .build()

        val policy = if (forceAll) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
        _workStatus.value = _workStatus.value.copy(
            isPaused = false,
            currentTask = if (forceAll) "Queued full AI rescan…" else "Queued incremental AI scan…"
        )
    }

    suspend fun pauseIndexing() {
        aiSettingsDataStore.setPaused(true)
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        _workStatus.value = _workStatus.value.copy(
            isRunning = false,
            isPaused = true,
            currentTask = "Paused"
        )
    }

    suspend fun resumeIndexing() {
        aiSettingsDataStore.setPaused(false)
        enqueueIndexing(forceAll = false)
    }

    suspend fun cancelIndexing() {
        aiSettingsDataStore.setPaused(false)
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        _workStatus.value = AiWorkStatus(currentTask = "Cancelled")
        aiSettingsDataStore.setLastScanInfo(System.currentTimeMillis(), "Cancelled")
    }

    /**
     * Executes an incremental bounded pass over public (non-vault, non-recycled) media.
     * Returns number of items processed in this pass.
     */
    suspend fun runIndexingPass(
        forceAll: Boolean = false,
        maxBatchSize: Int = DEFAULT_BATCH_SIZE,
        isStopped: () -> Boolean = { false }
    ): Int = withContext(Dispatchers.IO) {
        if (!runMutex.tryLock()) return@withContext 0
        try {
            val settings = aiSettingsDataStore.settingsFlow.first()
            if (settings.isProcessingPaused || isStopped()) {
                _workStatus.value = _workStatus.value.copy(
                    isRunning = false,
                    isPaused = settings.isProcessingPaused,
                    currentTask = if (settings.isProcessingPaused) "Paused" else "Idle"
                )
                return@withContext 0
            }

            // Never touch Private Vault items; repository.allEnrichedMedia already excludes Recycle Bin.
            val publicMedia = repository.allEnrichedMedia.first().filterNot { it.isPrivate }
            val liveIds = publicMedia.mapTo(HashSet()) { it.id }

            // Clean orphaned AI records for deleted/recycled media.
            val indexedIds = aiDao.getAllIndexStateMediaIds()
            val orphanIds = indexedIds.filterNot { it in liveIds }
            if (orphanIds.isNotEmpty()) {
                aiDao.deleteAllAiDataForMedia(orphanIds)
            }

            val existingStates = if (publicMedia.isEmpty()) {
                emptyMap()
            } else {
                publicMedia.map { it.id }
                    .chunked(400)
                    .flatMap { chunk -> aiDao.getIndexStates(chunk) }
                    .associateBy { it.mediaId }
            }

            val candidates = publicMedia.filter { item ->
                val state = existingStates[item.id]
                val metaChanged = state == null ||
                    state.dateModified != item.entity.dateModified ||
                    state.sizeBytes != item.sizeBytes
                if (forceAll || metaChanged) {
                    true
                } else if (item.isVideo) {
                    settings.cleanerEnabled && state.cleanerVersion < CLEANER_VERSION
                } else {
                    (settings.ocrEnabled && state.ocrVersion < OCR_VERSION) ||
                        (settings.objectDetectionEnabled && state.labelsVersion < LABELS_VERSION) ||
                        (settings.smartSearchEnabled && state.embeddingVersion < EMBEDDING_VERSION) ||
                        (settings.faceRecognitionOptIn && state.facesVersion < FACES_VERSION) ||
                        (settings.cleanerEnabled && state.cleanerVersion < CLEANER_VERSION)
                }
            }

            if (candidates.isEmpty()) {
                val msg = "Up to date (${publicMedia.size} items checked)"
                _workStatus.value = AiWorkStatus(
                    isRunning = false,
                    processed = publicMedia.size,
                    total = publicMedia.size,
                    currentTask = msg
                )
                aiSettingsDataStore.setLastScanInfo(System.currentTimeMillis(), msg)
                return@withContext 0
            }

            val toProcess = candidates.take(maxBatchSize)
            val totalRemaining = candidates.size
            var processedCount = 0

            // Cache existing person centroids in memory when face opt-in is enabled.
            val personCentroids = if (settings.faceRecognitionOptIn) {
                loadPersonCentroids()
            } else {
                mutableMapOf()
            }

            _workStatus.value = AiWorkStatus(
                isRunning = true,
                isPaused = false,
                processed = 0,
                total = totalRemaining,
                currentTask = "Analyzing media…"
            )

            for (item in toProcess) {
                val liveSettings = aiSettingsDataStore.settingsFlow.first()
                if (liveSettings.isProcessingPaused || isStopped()) {
                    _workStatus.value = _workStatus.value.copy(
                        isRunning = false,
                        isPaused = liveSettings.isProcessingPaused,
                        processed = processedCount,
                        total = totalRemaining,
                        currentTask = if (liveSettings.isProcessingPaused) "Paused" else "Stopped"
                    )
                    break
                }

                _workStatus.value = _workStatus.value.copy(
                    isRunning = true,
                    processed = processedCount,
                    total = totalRemaining,
                    currentTask = "Scanning ${item.displayName}"
                )

                processSingleMedia(
                    item = item,
                    priorState = existingStates[item.id],
                    settings = liveSettings,
                    forceAll = forceAll,
                    personCentroids = personCentroids
                )
                processedCount++
            }

            val stillRemaining = (totalRemaining - processedCount).coerceAtLeast(0)
            val statusMsg = if (stillRemaining > 0) {
                "Indexed $processedCount items ($stillRemaining remaining)"
            } else {
                "Completed: indexed $processedCount item${if (processedCount == 1) "" else "s"}"
            }
            _workStatus.value = AiWorkStatus(
                isRunning = false,
                isPaused = aiSettingsDataStore.settingsFlow.first().isProcessingPaused,
                processed = processedCount,
                total = totalRemaining,
                currentTask = statusMsg
            )
            aiSettingsDataStore.setLastScanInfo(System.currentTimeMillis(), statusMsg)
            processedCount
        } catch (ce: CancellationException) {
            _workStatus.value = _workStatus.value.copy(isRunning = false, currentTask = "Paused")
            throw ce
        } catch (err: Throwable) {
            val msg = err.message ?: "AI indexing error"
            _workStatus.value = _workStatus.value.copy(
                isRunning = false,
                currentTask = "Error",
                lastError = msg
            )
            aiSettingsDataStore.setLastScanInfo(System.currentTimeMillis(), "Error: $msg")
            0
        } finally {
            runMutex.unlock()
        }
    }

    private suspend fun processSingleMedia(
        item: com.example.data.model.MediaItemUi,
        priorState: AiIndexStateEntity?,
        settings: AiSettings,
        forceAll: Boolean,
        personCentroids: MutableMap<Long, FloatArray>
    ) {
        val metaChanged = priorState == null ||
            priorState.dateModified != item.entity.dateModified ||
            priorState.sizeBytes != item.sizeBytes

        var ocrVersion = if (metaChanged || forceAll) 0 else priorState.ocrVersion
        var labelsVersion = if (metaChanged || forceAll) 0 else priorState.labelsVersion
        var embeddingVersion = if (metaChanged || forceAll) 0 else priorState.embeddingVersion
        var facesVersion = if (metaChanged || forceAll) 0 else priorState.facesVersion
        var cleanerVersion = if (metaChanged || forceAll) 0 else priorState.cleanerVersion
        var lastError: String? = null

        val uri = Uri.parse(item.contentUri)

        // Videos: skip heavy image vision passes; compute lightweight duplicate hash only up to 100 MB.
        if (item.isVideo) {
            if (settings.cleanerEnabled && cleanerVersion < CLEANER_VERSION) {
                val sha = if (item.sizeBytes in 1..MAX_HASH_FILE_BYTES) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            GalleryCleanerAnalyzer.computeSha256(stream)
                        }
                    }.getOrNull()
                } else null
                aiDao.upsertCleanerMetrics(
                    AiCleanerMetricsEntity(
                        mediaId = item.id,
                        sha256Hash = sha,
                        dhash64 = null,
                        sharpnessScore = 0f,
                        isBlurry = false,
                        isScreenshot = false,
                        isDocument = false
                    )
                )
                cleanerVersion = CLEANER_VERSION
            }
            aiDao.upsertIndexState(
                AiIndexStateEntity(
                    mediaId = item.id,
                    dateModified = item.entity.dateModified,
                    sizeBytes = item.sizeBytes,
                    ocrVersion = ocrVersion,
                    labelsVersion = labelsVersion,
                    embeddingVersion = embeddingVersion,
                    facesVersion = facesVersion,
                    cleanerVersion = cleanerVersion
                )
            )
            return
        }

        val needOcr = settings.ocrEnabled && ocrVersion < OCR_VERSION
        val needLabels = settings.objectDetectionEnabled && labelsVersion < LABELS_VERSION
        val needEmbed = settings.smartSearchEnabled && embeddingVersion < EMBEDDING_VERSION
        val needFaces = settings.faceRecognitionOptIn && facesVersion < FACES_VERSION
        val needCleaner = settings.cleanerEnabled && cleanerVersion < CLEANER_VERSION

        if (!needOcr && !needLabels && !needEmbed && !needFaces && !needCleaner) return

        val bitmap = runCatching {
            ImageEditorProcessor.loadSampledBitmap(context, uri, maxDim = ANALYSIS_MAX_DIM)
        }.getOrNull()

        if (bitmap == null) {
            aiDao.upsertIndexState(
                AiIndexStateEntity(
                    mediaId = item.id,
                    dateModified = item.entity.dateModified,
                    sizeBytes = item.sizeBytes,
                    ocrVersion = ocrVersion,
                    labelsVersion = labelsVersion,
                    embeddingVersion = embeddingVersion,
                    facesVersion = facesVersion,
                    cleanerVersion = cleanerVersion,
                    lastError = "Unable to decode bitmap"
                )
            )
            return
        }

        try {
            var detectedWordCount = 0
            val detectedLabelSet = HashSet<String>()

            // 1. OCR Text Recognition
            if (needOcr) {
                runCatching {
                    val rawText = analyzers.recognizeText(bitmap)
                    val normalized = rawText.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
                    val words = if (normalized.isEmpty()) 0 else normalized.split(' ').size
                    detectedWordCount = words
                    aiDao.upsertOcrText(
                        AiOcrTextEntity(
                            mediaId = item.id,
                            recognizedText = rawText,
                            normalizedText = normalized,
                            wordCount = words
                        )
                    )
                    ocrVersion = OCR_VERSION
                }.onFailure { lastError = "OCR: ${it.message}" }
            } else {
                detectedWordCount = aiDao.getOcrText(item.id)?.wordCount ?: 0
            }

            // 2. Object Detection / Image Labeling
            if (needLabels) {
                runCatching {
                    val labels = analyzers.detectLabels(bitmap, minConfidence = 0.45f)
                    val entities = labels.map { lbl ->
                        val norm = lbl.text.lowercase(Locale.ROOT)
                        detectedLabelSet.add(norm)
                        AiPhotoLabelEntity(
                            mediaId = item.id,
                            normalizedLabel = norm,
                            label = lbl.text,
                            confidence = lbl.confidence,
                            source = "MLKIT",
                            isDismissed = false
                        )
                    }
                    // OnConflictStrategy.IGNORE preserves any previously dismissed labels.
                    if (entities.isNotEmpty()) {
                        aiDao.insertLabelsIgnore(entities)
                    }
                    // Optional auto-apply into user Tags (never overwrites manual tags, respects dismissals).
                    if (settings.autoApplyObjectTags && entities.isNotEmpty()) {
                        val existing = aiDao.getLabelsForMedia(item.id)
                            .associateBy { it.normalizedLabel }
                        for (lbl in labels.take(5)) {
                            if (lbl.confidence < AUTO_TAG_MIN_CONFIDENCE) continue
                            val norm = lbl.text.lowercase(Locale.ROOT)
                            if (existing[norm]?.isDismissed == true) continue
                            repository.createOrGetTag(lbl.text).onSuccess { tag ->
                                repository.assignTagsToMedia(listOf(item.id), listOf(tag.tagId))
                            }
                        }
                    }
                    labelsVersion = LABELS_VERSION
                }.onFailure { lastError = "Labels: ${it.message}" }
            } else {
                aiDao.getLabelsForMedia(item.id)
                    .filterNot { it.isDismissed }
                    .forEach { detectedLabelSet.add(it.normalizedLabel) }
            }

            // 3. Visual Embedding (for offline semantic search)
            if (needEmbed) {
                runCatching {
                    val vec = SemanticSearchEngine.computeVisualEmbedding(bitmap)
                    aiDao.upsertEmbedding(
                        AiEmbeddingEntity(
                            mediaId = item.id,
                            modelId = SemanticSearchEngine.VISUAL_MODEL_ID,
                            dimension = vec.size,
                            vectorBytes = VectorMath.packFloatArray(vec)
                        )
                    )
                    embeddingVersion = EMBEDDING_VERSION
                }.onFailure { lastError = "Embedding: ${it.message}" }
            }

            // 4. People Recognition & Face Grouping (strictly opt-in + Keystore AES-256-GCM)
            if (needFaces) {
                runCatching {
                    aiDao.deleteFacesForMedia(listOf(item.id))
                    val faces = analyzers.detectFaces(bitmap)
                    for (face in faces) {
                        val descriptor = FaceDescriptorExtractor.extractDescriptor(bitmap, face)
                        val encrypted = faceCipher.encrypt(descriptor)
                        var personId = FaceDescriptorExtractor.findBestPersonMatch(
                            vector = descriptor,
                            groupCentroids = personCentroids
                        )
                        if (personId == null) {
                            val nextIndex = personCentroids.size + 1
                            personId = aiDao.insertPersonGroup(
                                AiPersonGroupEntity(
                                    displayName = "Person $nextIndex",
                                    coverMediaId = item.id,
                                    isNamedByUser = false
                                )
                            )
                            personCentroids[personId] = descriptor
                        } else {
                            // Update running centroid cleanly.
                            val prev = personCentroids[personId]
                            if (prev != null) {
                                personCentroids[personId] = VectorMath.computeCentroid(listOf(prev, descriptor))
                            }
                        }
                        aiDao.insertFace(
                            AiFaceEntity(
                                mediaId = item.id,
                                personId = personId,
                                leftNorm = face.leftNorm,
                                topNorm = face.topNorm,
                                rightNorm = face.rightNorm,
                                bottomNorm = face.bottomNorm,
                                embeddingIv = encrypted.iv,
                                encryptedEmbedding = encrypted.ciphertext,
                                modelId = FaceDescriptorExtractor.LANDMARK_MODEL_ID,
                                qualityScore = face.qualityScore
                            )
                        )
                    }
                    facesVersion = FACES_VERSION
                }.onFailure { lastError = "Faces: ${it.message}" }
            }

            // 5. Gallery Cleaner Metrics (SHA-256, 64-bit dHash, Laplacian blur, screenshot/doc)
            if (needCleaner) {
                runCatching {
                    val sha = if (item.sizeBytes in 1..MAX_HASH_FILE_BYTES) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            GalleryCleanerAnalyzer.computeSha256(stream)
                        }
                    } else null
                    val dhash = GalleryCleanerAnalyzer.computeDHash64(bitmap)
                    val sharpness = GalleryCleanerAnalyzer.computeLaplacianSharpness(bitmap)
                    val isBlurry = sharpness < GalleryCleanerAnalyzer.BLUR_SHARPNESS_THRESHOLD
                    val isScreenshot = GalleryCleanerAnalyzer.isLikelyScreenshot(
                        item.displayName,
                        item.entity.relativePath
                    )
                    val isDocument = GalleryCleanerAnalyzer.isLikelyDocument(
                        detectedWordCount,
                        detectedLabelSet
                    )
                    aiDao.upsertCleanerMetrics(
                        AiCleanerMetricsEntity(
                            mediaId = item.id,
                            sha256Hash = sha,
                            dhash64 = dhash,
                            sharpnessScore = sharpness,
                            isBlurry = isBlurry,
                            isScreenshot = isScreenshot,
                            isDocument = isDocument
                        )
                    )
                    cleanerVersion = CLEANER_VERSION
                }.onFailure { lastError = "Cleaner: ${it.message}" }
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }

        aiDao.upsertIndexState(
            AiIndexStateEntity(
                mediaId = item.id,
                dateModified = item.entity.dateModified,
                sizeBytes = item.sizeBytes,
                ocrVersion = ocrVersion,
                labelsVersion = labelsVersion,
                embeddingVersion = embeddingVersion,
                facesVersion = facesVersion,
                cleanerVersion = cleanerVersion,
                lastError = lastError
            )
        )
    }

    /**
     * Re-clusters all locally stored encrypted face descriptors into clean groups.
     * Preserves user-named group labels where matched.
     */
    suspend fun reclusterFaces(): Int = withContext(Dispatchers.IO) {
        runMutex.withLock {
            val allFaces = aiDao.getAllFaces()
            if (allFaces.isEmpty()) return@withLock 0

            val decrypted = mutableListOf<Pair<AiFaceEntity, FloatArray>>()
            for (face in allFaces) {
                val vec = faceCipher.decrypt(face.embeddingIv, face.encryptedEmbedding) ?: continue
                decrypted.add(face to vec)
            }
            if (decrypted.isEmpty()) return@withLock 0

            val clusters = VectorMath.clusterEmbeddings(
                embeddings = decrypted.map { it.second },
                similarityThreshold = FaceDescriptorExtractor.DEFAULT_SIMILARITY_THRESHOLD
            )
            val clusterToPersonId = mutableMapOf<Int, Long>()
            for (i in decrypted.indices) {
                val (face, _) = decrypted[i]
                val cid = clusters[i]
                if (cid < 0) continue
                val existingPid = face.personId
                if (cid !in clusterToPersonId) {
                    val keepGroup = existingPid?.let { aiDao.getPersonGroup(it) }
                    val targetPid = keepGroup?.personId ?: aiDao.insertPersonGroup(
                        AiPersonGroupEntity(
                            displayName = "Person ${clusterToPersonId.size + 1}",
                            coverMediaId = face.mediaId,
                            isNamedByUser = false
                        )
                    )
                    clusterToPersonId[cid] = targetPid
                }
                val assignedPid = clusterToPersonId[cid] ?: continue
                if (face.personId != assignedPid) {
                    aiDao.assignFaceToPerson(face.faceId, assignedPid)
                }
            }
            clusterToPersonId.size
        }
    }

    private suspend fun loadPersonCentroids(): MutableMap<Long, FloatArray> {
        val facesByPerson = aiDao.getAllFaces()
            .filter { it.personId != null }
            .groupBy { it.personId!! }
        val result = mutableMapOf<Long, FloatArray>()
        for ((personId, faces) in facesByPerson) {
            val vectors = faces.mapNotNull { faceCipher.decrypt(it.embeddingIv, it.encryptedEmbedding) }
            if (vectors.isNotEmpty()) {
                result[personId] = VectorMath.computeCentroid(vectors)
            }
        }
        return result
    }

    fun getInstalledModelsStorageBytes(): Long = modelManager.getTotalInstalledSizeBytes()

    fun releaseOnnxSessions() {
        onnxEngine.close()
    }

    companion object {
        const val WORK_NAME = "omni_ai_indexing"
        const val OCR_VERSION = 1
        const val LABELS_VERSION = 1
        const val EMBEDDING_VERSION = 1
        const val FACES_VERSION = 1
        const val CLEANER_VERSION = 1
        private const val ANALYSIS_MAX_DIM = 640
        private const val DEFAULT_BATCH_SIZE = 25
        private const val AUTO_TAG_MIN_CONFIDENCE = 0.72f
        private const val MAX_HASH_FILE_BYTES = 100L * 1024L * 1024L
    }
}
