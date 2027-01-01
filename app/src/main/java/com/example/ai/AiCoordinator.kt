package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.db.AiCleanerMetricsEntity
import com.example.data.db.AiDao
import com.example.data.db.AiDetectedObjectEntity
import com.example.data.db.AiEmbeddingEntity
import com.example.data.db.AiFaceEntity
import com.example.data.db.AiIndexStateEntity
import com.example.data.db.AiModelEntity
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPersonGroupEntity
import com.example.data.db.AiPhotoLabelEntity
import com.example.data.media.ImageEditorProcessor
import com.example.data.model.MediaItemUi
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

data class AiActiveBackends(
    val smartSearchBackend: String = "Keywords + OCR + Labels",
    val ocrBackend: String = "ML Kit Latin + Devanagari (Telugu via ONNX)",
    val objectDetectionBackend: String = "ML Kit Object Detection (5 categories)",
    val faceBackend: String = "Landmark Descriptor (opt-in)",
    val segmentationBackend: String = "ML Kit Selfie (People)"
)

/**
 * Coordinates 100% offline AI indexing via WorkManager with:
 * - Strict exclusion of Private Vault, hidden/excluded albums, and protected folders
 * - Connected ONNX Runtime inference when validated models exist (real shape checks)
 * - Honest fallback to bundled ML Kit / CV engines when optional ONNX models aren't installed
 * - Low-RAM device protection & single-session LRU eviction
 * - Version & model-ID aware skipping so unchanged media is never re-indexed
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

    private fun isLowMemoryEnvironment(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (am.isLowRamDevice) return true
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return memInfo.lowMemory
    }

    private fun analysisMaxDim(): Int = if (isLowMemoryEnvironment()) LOW_RAM_ANALYSIS_MAX_DIM else ANALYSIS_MAX_DIM

    suspend fun getActiveBackends(): AiActiveBackends {
        val clipVis = isOnnxReady(AiModelsCatalog.MOBILECLIP_S0)
        val clipTxt = isOnnxReady(AiModelsCatalog.MOBILECLIP_S0_TEXT) && modelManager.isAuxFilePresent(AiModelsCatalog.MOBILECLIP_S0_TEXT)
        val teOcr = isOnnxReady(AiModelsCatalog.PADDLE_OCR_V4_TELUGU) && modelManager.isAuxFilePresent(AiModelsCatalog.PADDLE_OCR_V4_TELUGU)
        val enOcr = isOnnxReady(AiModelsCatalog.PADDLE_OCR_V4) && modelManager.isAuxFilePresent(AiModelsCatalog.PADDLE_OCR_V4)
        val det = isOnnxReady(AiModelsCatalog.EFFICIENTDET_ONNX)
        val face = isOnnxReady(AiModelsCatalog.MOBILEFACENET_ONNX)
        val seg = isOnnxReady(AiModelsCatalog.U2NETP_ONNX)

        return AiActiveBackends(
            smartSearchBackend = when {
                clipVis && clipTxt -> "ONNX MobileCLIP-S0 (Vision + Text Vectors)"
                clipVis -> "ONNX Vision Vectors + OCR/Objects/Labels (add Text Encoder for NLP)"
                else -> "Keywords + Synonyms + OCR + Objects + Labels"
            },
            ocrBackend = buildString {
                append("ML Kit EN + HI")
                if (teOcr) append(" + ONNX Telugu")
                if (enOcr) append(" + ONNX PP-OCR")
            },
            objectDetectionBackend = if (det) "ONNX EfficientDet (COCO-80 Boxes)" else "ML Kit Object Detection (5 categories)",
            faceBackend = if (face) "ONNX MobileFaceNet (AES-256 Encrypted)" else "Pose/Appearance Descriptor (AES-256 Encrypted)",
            segmentationBackend = if (seg) "ML Kit People + ONNX U²-NetP Objects" else "ML Kit People (add U²-NetP ONNX for objects)"
        )
    }

    private suspend fun isOnnxReady(modelId: String): Boolean {
        val record = aiDao.getModel(modelId) ?: return false
        return record.status == AiModelEntity.STATUS_VERIFIED_ACTIVE &&
            record.inferenceValidated &&
            modelManager.isModelFilePresent(modelId)
    }

    suspend fun validateInstalledModel(modelId: String): OnnxValidationResult = withContext(Dispatchers.IO) {
        if (!modelManager.isModelFilePresent(modelId)) {
            return@withContext OnnxValidationResult(false, null, "Model file not installed")
        }
        val file = modelManager.modelFileFor(modelId)
        val result = onnxEngine.validateModel(modelId, file) { contract ->
            OnnxModelRunners.validateByModelId(modelId, contract)
        }
        modelManager.updateValidationResult(
            modelId = modelId,
            validated = result.isValid,
            inputShapeInfo = result.contract?.inputSummary.orEmpty(),
            outputShapeInfo = result.contract?.outputSummary.orEmpty(),
            incompatible = !result.isValid
        )
        // Release session right after inspection to keep memory usage low.
        onnxEngine.unloadSession(modelId)
        result
    }

    suspend fun computeTextQueryEmbedding(query: String): Pair<String, FloatArray>? = withContext(Dispatchers.IO) {
        if (!isOnnxReady(AiModelsCatalog.MOBILECLIP_S0_TEXT) ||
            !modelManager.isAuxFilePresent(AiModelsCatalog.MOBILECLIP_S0_TEXT)
        ) {
            return@withContext null
        }
        val res = OnnxModelRunners.runMobileClipText(
            engine = onnxEngine,
            modelFile = modelManager.modelFileFor(AiModelsCatalog.MOBILECLIP_S0_TEXT),
            vocabFile = modelManager.auxFileFor(AiModelsCatalog.MOBILECLIP_S0_TEXT),
            query = query
        )
        res.getOrNull()?.let { vec -> AiModelsCatalog.MOBILECLIP_S0 to vec }
    }

    suspend fun isU2NetReady(): Boolean = withContext(Dispatchers.IO) {
        isOnnxReady(AiModelsCatalog.U2NETP_ONNX)
    }

    suspend fun isMobileClipReady(): Boolean = withContext(Dispatchers.IO) {
        isOnnxReady(AiModelsCatalog.MOBILECLIP_S0) &&
            isOnnxReady(AiModelsCatalog.MOBILECLIP_S0_TEXT) &&
            modelManager.isAuxFilePresent(AiModelsCatalog.MOBILECLIP_S0_TEXT)
    }

    suspend fun segmentGeneralObject(bitmap: android.graphics.Bitmap): Result<FloatArray> = withContext(Dispatchers.IO) {
        if (!isOnnxReady(AiModelsCatalog.U2NETP_ONNX)) {
            return@withContext Result.failure(
                IllegalStateException("U²-NetP ONNX model is not installed or validated. Import & validate it in AI Studio.")
            )
        }
        try {
            OnnxModelRunners.runU2NetSegmentation(
                engine = onnxEngine,
                modelFile = modelManager.modelFileFor(AiModelsCatalog.U2NETP_ONNX),
                bitmap = bitmap
            )
        } finally {
            onnxEngine.unloadSession(AiModelsCatalog.U2NETP_ONNX)
        }
    }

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
        onnxEngine.close()
        _workStatus.value = AiWorkStatus(currentTask = "Cancelled")
        aiSettingsDataStore.setLastScanInfo(System.currentTimeMillis(), "Cancelled")
    }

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

            // Exclude Private Vault, Recycle Bin, hidden/excluded albums, and user-excluded protected folders.
            val albums = repository.allAlbums.first()
            val excludedAlbumIds = albums.filter { it.isExcluded || it.isHidden }.mapTo(HashSet()) { it.bucketId }
            val protectedExcludedIds = aiDao.getProtectedFolders()
                .filter { it.excludeFromIndexing }
                .mapTo(HashSet()) { it.bucketId }

            val eligibleMedia = repository.allEnrichedMedia.first().filterNot { item ->
                item.isPrivate || item.bucketId in excludedAlbumIds || item.bucketId in protectedExcludedIds
            }
            val liveIds = eligibleMedia.mapTo(HashSet()) { it.id }

            // Clean orphaned AI records for deleted/vaulted/excluded media.
            val indexedIds = aiDao.getAllIndexStateMediaIds()
            val orphanIds = indexedIds.filterNot { it in liveIds }
            if (orphanIds.isNotEmpty()) {
                aiDao.deleteAllAiDataForMedia(orphanIds)
            }

            val existingStates = if (eligibleMedia.isEmpty()) {
                emptyMap()
            } else {
                eligibleMedia.map { it.id }
                    .chunked(400)
                    .flatMap { chunk -> aiDao.getIndexStates(chunk) }
                    .associateBy { it.mediaId }
            }

            val activeEmbedModelId = if (isOnnxReady(AiModelsCatalog.MOBILECLIP_S0)) {
                AiModelsCatalog.MOBILECLIP_S0
            } else SemanticSearchEngine.VISUAL_MODEL_ID

            val activeFaceModelId = if (isOnnxReady(AiModelsCatalog.MOBILEFACENET_ONNX)) {
                AiModelsCatalog.MOBILEFACENET_ONNX
            } else FaceDescriptorExtractor.LANDMARK_MODEL_ID

            val activeDetOnnx = isOnnxReady(AiModelsCatalog.EFFICIENTDET_ONNX)
            val activeTeOcrOnnx = isOnnxReady(AiModelsCatalog.PADDLE_OCR_V4_TELUGU) &&
                modelManager.isAuxFilePresent(AiModelsCatalog.PADDLE_OCR_V4_TELUGU)
            val activeEnOcrOnnx = isOnnxReady(AiModelsCatalog.PADDLE_OCR_V4) &&
                modelManager.isAuxFilePresent(AiModelsCatalog.PADDLE_OCR_V4)
            val activeOcrModelKey = buildString {
                append("mlkit_en_hi")
                if (activeTeOcrOnnx) append("_te_onnx")
                if (activeEnOcrOnnx) append("_en_onnx")
            }

            val candidates = eligibleMedia.filter { item ->
                val state = existingStates[item.id]
                val metaChanged = state == null ||
                    state.dateModified != item.entity.dateModified ||
                    state.sizeBytes != item.sizeBytes
                if (forceAll || metaChanged) {
                    true
                } else if (item.isVideo) {
                    settings.cleanerEnabled && state.cleanerVersion < CLEANER_VERSION
                } else {
                    (settings.ocrEnabled && (state.ocrVersion < OCR_VERSION || state.ocrModelId != activeOcrModelKey)) ||
                        (settings.objectDetectionEnabled && state.labelsVersion < LABELS_VERSION) ||
                        (settings.objectDetectionEnabled && state.objectsVersion < OBJECTS_VERSION) ||
                        (settings.smartSearchEnabled && (state.embeddingVersion < EMBEDDING_VERSION || state.embeddingModelId != activeEmbedModelId)) ||
                        (settings.faceRecognitionOptIn && (state.facesVersion < FACES_VERSION || state.facesModelId != activeFaceModelId)) ||
                        (settings.cleanerEnabled && state.cleanerVersion < CLEANER_VERSION)
                }
            }

            if (candidates.isEmpty()) {
                val msg = "Up to date (${eligibleMedia.size} items checked)"
                _workStatus.value = AiWorkStatus(
                    isRunning = false,
                    processed = eligibleMedia.size,
                    total = eligibleMedia.size,
                    currentTask = msg
                )
                aiSettingsDataStore.setLastScanInfo(System.currentTimeMillis(), msg)
                return@withContext 0
            }

            val effectiveBatch = if (isLowMemoryEnvironment()) minOf(maxBatchSize, 12) else maxBatchSize
            val toProcess = candidates.take(effectiveBatch)
            val totalRemaining = candidates.size
            var processedCount = 0

            val personCentroids = if (settings.faceRecognitionOptIn) {
                loadPersonCentroids(activeFaceModelId)
            } else {
                mutableMapOf()
            }

            _workStatus.value = AiWorkStatus(
                isRunning = true,
                isPaused = false,
                processed = 0,
                total = totalRemaining,
                currentTask = "Analyzing media offline…"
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
                    activeEmbedModelId = activeEmbedModelId,
                    activeFaceModelId = activeFaceModelId,
                    activeDetOnnx = activeDetOnnx,
                    activeTeOcrOnnx = activeTeOcrOnnx,
                    activeEnOcrOnnx = activeEnOcrOnnx,
                    activeOcrModelKey = activeOcrModelKey,
                    personCentroids = personCentroids
                )
                processedCount++
            }

            // Free any ONNX runtime session memory once batch completes.
            onnxEngine.close()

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
        item: MediaItemUi,
        priorState: AiIndexStateEntity?,
        settings: AiSettings,
        forceAll: Boolean,
        activeEmbedModelId: String,
        activeFaceModelId: String,
        activeDetOnnx: Boolean,
        activeTeOcrOnnx: Boolean,
        activeEnOcrOnnx: Boolean,
        activeOcrModelKey: String,
        personCentroids: MutableMap<Long, FloatArray>
    ) {
        val metaChanged = priorState == null ||
            priorState.dateModified != item.entity.dateModified ||
            priorState.sizeBytes != item.sizeBytes

        var ocrVersion = if (metaChanged || forceAll) 0 else priorState.ocrVersion
        var ocrModelId = if (metaChanged || forceAll) "" else priorState.ocrModelId
        var labelsVersion = if (metaChanged || forceAll) 0 else priorState.labelsVersion
        var objectsVersion = if (metaChanged || forceAll) 0 else priorState.objectsVersion
        var embeddingVersion = if (metaChanged || forceAll) 0 else priorState.embeddingVersion
        var embeddingModelId = if (metaChanged || forceAll) "" else priorState.embeddingModelId
        var facesVersion = if (metaChanged || forceAll) 0 else priorState.facesVersion
        var facesModelId = if (metaChanged || forceAll) "" else priorState.facesModelId
        var cleanerVersion = if (metaChanged || forceAll) 0 else priorState.cleanerVersion
        var lastError: String? = null

        val uri = Uri.parse(item.contentUri)

        if (item.isVideo) {
            if (settings.cleanerEnabled && cleanerVersion < CLEANER_VERSION) {
                val sha = if (item.sizeBytes in 1..MAX_HASH_FILE_BYTES) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            GalleryCleanerAnalyzer.computeSha256(stream)
                        }
                    }.getOrNull()
                } else null
                val explanation = if (item.sizeBytes >= GalleryCleanerAnalyzer.LARGE_FILE_BYTES_THRESHOLD) {
                    "Large video (${item.sizeBytes / (1024 * 1024)} MB)"
                } else "Video hashed for duplicate check"
                aiDao.upsertCleanerMetrics(
                    AiCleanerMetricsEntity(
                        mediaId = item.id,
                        sha256Hash = sha,
                        qualityScore = 100f,
                        explanation = explanation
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
                    objectsVersion = objectsVersion,
                    embeddingVersion = embeddingVersion,
                    facesVersion = facesVersion,
                    cleanerVersion = cleanerVersion,
                    ocrModelId = ocrModelId,
                    embeddingModelId = embeddingModelId,
                    facesModelId = facesModelId
                )
            )
            return
        }

        val needOcr = settings.ocrEnabled && (ocrVersion < OCR_VERSION || ocrModelId != activeOcrModelKey)
        val needLabels = settings.objectDetectionEnabled && labelsVersion < LABELS_VERSION
        val needObjects = settings.objectDetectionEnabled && objectsVersion < OBJECTS_VERSION
        val needEmbed = settings.smartSearchEnabled && (embeddingVersion < EMBEDDING_VERSION || embeddingModelId != activeEmbedModelId)
        val needFaces = settings.faceRecognitionOptIn && (facesVersion < FACES_VERSION || facesModelId != activeFaceModelId)
        val needCleaner = settings.cleanerEnabled && cleanerVersion < CLEANER_VERSION

        if (!needOcr && !needLabels && !needObjects && !needEmbed && !needFaces && !needCleaner) return

        val bitmap = runCatching {
            ImageEditorProcessor.loadSampledBitmap(context, uri, maxDim = analysisMaxDim())
        }.getOrNull()

        if (bitmap == null) {
            aiDao.upsertIndexState(
                AiIndexStateEntity(
                    mediaId = item.id,
                    dateModified = item.entity.dateModified,
                    sizeBytes = item.sizeBytes,
                    ocrVersion = ocrVersion,
                    labelsVersion = labelsVersion,
                    objectsVersion = objectsVersion,
                    embeddingVersion = embeddingVersion,
                    facesVersion = facesVersion,
                    cleanerVersion = cleanerVersion,
                    ocrModelId = ocrModelId,
                    embeddingModelId = embeddingModelId,
                    facesModelId = facesModelId,
                    lastError = "Unable to decode bitmap"
                )
            )
            return
        }

        try {
            var detectedWordCount = 0
            val detectedLabelSet = HashSet<String>()

            // 1. Multilingual OCR (ML Kit Latin + Devanagari + optional verified Telugu/EN ONNX)
            if (needOcr) {
                runCatching {
                    val extras = mutableListOf<String>()
                    if (activeTeOcrOnnx) {
                        OnnxModelRunners.runPaddleOcrRec(
                            engine = onnxEngine,
                            modelId = AiModelsCatalog.PADDLE_OCR_V4_TELUGU,
                            modelFile = modelManager.modelFileFor(AiModelsCatalog.PADDLE_OCR_V4_TELUGU),
                            dictFile = modelManager.auxFileFor(AiModelsCatalog.PADDLE_OCR_V4_TELUGU),
                            bitmap = bitmap
                        ).getOrNull()?.takeIf { it.isNotBlank() }?.let { extras.add(it) }
                    }
                    if (activeEnOcrOnnx) {
                        OnnxModelRunners.runPaddleOcrRec(
                            engine = onnxEngine,
                            modelId = AiModelsCatalog.PADDLE_OCR_V4,
                            modelFile = modelManager.modelFileFor(AiModelsCatalog.PADDLE_OCR_V4),
                            dictFile = modelManager.auxFileFor(AiModelsCatalog.PADDLE_OCR_V4),
                            bitmap = bitmap
                        ).getOrNull()?.takeIf { it.isNotBlank() }?.let { extras.add(it) }
                    }
                    val res = analyzers.recognizeMultilingualText(
                        bitmap = bitmap,
                        extraText = extras.joinToString("\n").takeIf { it.isNotBlank() }
                    )
                    val normalized = res.text.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
                    val words = if (normalized.isEmpty()) 0 else normalized.split(' ').size
                    detectedWordCount = words
                    aiDao.upsertOcrText(
                        AiOcrTextEntity(
                            mediaId = item.id,
                            recognizedText = res.text,
                            normalizedText = normalized,
                            languageHint = res.detectedScripts,
                            wordCount = words,
                            detectedScripts = res.detectedScripts,
                            modelId = res.modelId
                        )
                    )
                    ocrVersion = OCR_VERSION
                    ocrModelId = activeOcrModelKey
                }.onFailure { lastError = "OCR: ${it.message}" }
            } else {
                detectedWordCount = aiDao.getOcrText(item.id)?.wordCount ?: 0
            }

            // 2. Whole-image Classification Labels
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
                    if (entities.isNotEmpty()) aiDao.insertLabelsIgnore(entities)
                    if (settings.autoApplyObjectTags && entities.isNotEmpty()) {
                        val existing = aiDao.getLabelsForMedia(item.id).associateBy { it.normalizedLabel }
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
                aiDao.getLabelsForMedia(item.id).filterNot { it.isDismissed }
                    .forEach { detectedLabelSet.add(it.normalizedLabel) }
            }

            // 3. Real Object Detection with Bounding Boxes (EfficientDet ONNX or ML Kit Object Detection)
            if (needObjects) {
                runCatching {
                    val objects = if (activeDetOnnx) {
                        OnnxModelRunners.runEfficientDet(
                            engine = onnxEngine,
                            modelFile = modelManager.modelFileFor(AiModelsCatalog.EFFICIENTDET_ONNX),
                            bitmap = bitmap
                        ).getOrElse { analyzers.detectObjects(bitmap) }
                    } else {
                        analyzers.detectObjects(bitmap)
                    }
                    val entities = objects.map { obj ->
                        val norm = obj.label.lowercase(Locale.ROOT)
                        detectedLabelSet.add(norm)
                        AiDetectedObjectEntity(
                            mediaId = item.id,
                            label = obj.label,
                            normalizedLabel = norm,
                            confidence = obj.confidence,
                            leftNorm = obj.leftNorm,
                            topNorm = obj.topNorm,
                            rightNorm = obj.rightNorm,
                            bottomNorm = obj.bottomNorm,
                            source = obj.source,
                            modelId = obj.modelId
                        )
                    }
                    aiDao.replaceDetectedObjectsForMedia(item.id, entities)
                    objectsVersion = OBJECTS_VERSION
                }.onFailure { lastError = "Objects: ${it.message}" }
            }

            // 4. Semantic Embedding (MobileCLIP ONNX if verified active, else local visual descriptor)
            if (needEmbed) {
                runCatching {
                    val vec = if (activeEmbedModelId == AiModelsCatalog.MOBILECLIP_S0) {
                        OnnxModelRunners.runMobileClipImage(
                            engine = onnxEngine,
                            modelFile = modelManager.modelFileFor(AiModelsCatalog.MOBILECLIP_S0),
                            bitmap = bitmap
                        ).getOrThrow()
                    } else {
                        SemanticSearchEngine.computeVisualEmbedding(bitmap)
                    }
                    aiDao.upsertEmbedding(
                        AiEmbeddingEntity(
                            mediaId = item.id,
                            modelId = activeEmbedModelId,
                            dimension = vec.size,
                            vectorBytes = VectorMath.packFloatArray(vec)
                        )
                    )
                    embeddingVersion = EMBEDDING_VERSION
                    embeddingModelId = activeEmbedModelId
                }.onFailure { lastError = "Embedding: ${it.message}" }
            }

            // 5. People Recognition & Encrypted Face Embeddings (opt-in only, model-scoped matching)
            if (needFaces) {
                runCatching {
                    aiDao.deleteFacesForMedia(listOf(item.id))
                    val faces = analyzers.detectFaces(bitmap)
                    val threshold = if (activeFaceModelId == AiModelsCatalog.MOBILEFACENET_ONNX) {
                        DEEP_FACE_SIMILARITY_THRESHOLD
                    } else FaceDescriptorExtractor.DEFAULT_SIMILARITY_THRESHOLD

                    for (face in faces) {
                        val descriptor = if (activeFaceModelId == AiModelsCatalog.MOBILEFACENET_ONNX) {
                            OnnxModelRunners.runMobileFaceNet(
                                engine = onnxEngine,
                                modelFile = modelManager.modelFileFor(AiModelsCatalog.MOBILEFACENET_ONNX),
                                source = bitmap,
                                face = face
                            ).getOrThrow()
                        } else {
                            FaceDescriptorExtractor.extractDescriptor(bitmap, face)
                        }
                        val encrypted = faceCipher.encrypt(descriptor)
                        var personId = FaceDescriptorExtractor.findBestPersonMatch(
                            vector = descriptor,
                            groupCentroids = personCentroids,
                            threshold = threshold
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
                            val prev = personCentroids[personId]
                            if (prev != null && prev.size == descriptor.size) {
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
                                modelId = activeFaceModelId,
                                qualityScore = face.qualityScore
                            )
                        )
                    }
                    facesVersion = FACES_VERSION
                    facesModelId = activeFaceModelId
                }.onFailure { lastError = "Faces: ${it.message}" }
            }

            // 6. Gallery Cleaner Metrics with explainable quality score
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
                    val qualityScore = GalleryCleanerAnalyzer.computeQualityScore(
                        width = item.entity.width,
                        height = item.entity.height,
                        sharpness = sharpness,
                        sizeBytes = item.sizeBytes
                    )
                    val reasons = mutableListOf<String>()
                    if (isBlurry) reasons.add("Soft focus (sharpness ${sharpness.toInt()})")
                    if (item.entity.width in 1..640 && item.entity.height in 1..640) {
                        reasons.add("Low resolution (${item.entity.width}×${item.entity.height})")
                    }
                    if (isScreenshot) reasons.add("Screenshot folder/name pattern")
                    if (isDocument) reasons.add("Document/receipt ($detectedWordCount OCR words)")
                    aiDao.upsertCleanerMetrics(
                        AiCleanerMetricsEntity(
                            mediaId = item.id,
                            sha256Hash = sha,
                            dhash64 = dhash,
                            sharpnessScore = sharpness,
                            isBlurry = isBlurry,
                            isScreenshot = isScreenshot,
                            isDocument = isDocument,
                            qualityScore = qualityScore,
                            explanation = reasons.joinToString(" • ")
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
                objectsVersion = objectsVersion,
                embeddingVersion = embeddingVersion,
                facesVersion = facesVersion,
                cleanerVersion = cleanerVersion,
                ocrModelId = ocrModelId,
                embeddingModelId = embeddingModelId,
                facesModelId = facesModelId,
                lastError = lastError
            )
        )
    }

    suspend fun reclusterFaces(): Int = withContext(Dispatchers.IO) {
        runMutex.withLock {
            val activeModelId = if (isOnnxReady(AiModelsCatalog.MOBILEFACENET_ONNX)) {
                AiModelsCatalog.MOBILEFACENET_ONNX
            } else FaceDescriptorExtractor.LANDMARK_MODEL_ID

            val faces = aiDao.getFacesByModel(activeModelId)
            if (faces.isEmpty()) return@withLock 0

            val decrypted = mutableListOf<Pair<AiFaceEntity, FloatArray>>()
            for (face in faces) {
                val vec = faceCipher.decrypt(face.embeddingIv, face.encryptedEmbedding) ?: continue
                decrypted.add(face to vec)
            }
            if (decrypted.isEmpty()) return@withLock 0

            val threshold = if (activeModelId == AiModelsCatalog.MOBILEFACENET_ONNX) {
                DEEP_FACE_SIMILARITY_THRESHOLD
            } else FaceDescriptorExtractor.DEFAULT_SIMILARITY_THRESHOLD

            val clusters = VectorMath.clusterEmbeddings(
                embeddings = decrypted.map { it.second },
                similarityThreshold = threshold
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

    private suspend fun loadPersonCentroids(modelId: String): MutableMap<Long, FloatArray> {
        val facesByPerson = aiDao.getFacesByModel(modelId)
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
        const val OCR_VERSION = 2
        const val LABELS_VERSION = 1
        const val OBJECTS_VERSION = 1
        const val EMBEDDING_VERSION = 1
        const val FACES_VERSION = 1
        const val CLEANER_VERSION = 2
        private const val ANALYSIS_MAX_DIM = 640
        private const val LOW_RAM_ANALYSIS_MAX_DIM = 512
        private const val DEFAULT_BATCH_SIZE = 25
        private const val AUTO_TAG_MIN_CONFIDENCE = 0.72f
        private const val DEEP_FACE_SIMILARITY_THRESHOLD = 0.62f
        private const val MAX_HASH_FILE_BYTES = 100L * 1024L * 1024L
    }
}
