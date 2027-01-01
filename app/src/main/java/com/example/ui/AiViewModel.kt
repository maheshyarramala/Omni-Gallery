package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.TagVaultApplication
import com.example.ai.AiActiveBackends
import com.example.ai.AiCoordinator
import com.example.ai.AiWorkStatus
import com.example.ai.CleanerReport
import com.example.ai.GalleryCleanerAnalyzer
import com.example.ai.SemanticSearchEngine
import com.example.ai.SmartSearchMatch
import com.example.data.db.AiDetectedObjectEntity
import com.example.data.db.AiEmbeddingEntity
import com.example.data.db.AiFaceEntity
import com.example.data.db.AiLabelSummary
import com.example.data.db.AiModelEntity
import com.example.data.db.AiObjectSummary
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPhotoLabelEntity
import com.example.data.db.AiProtectedFolderEntity
import com.example.data.db.PersonGroupWithStats
import com.example.data.model.MediaItemUi
import com.example.data.prefs.AiSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AiViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TagVaultApplication
    private val aiDao = app.database.aiDao()
    private val aiPrefs = app.aiSettingsDataStore
    private val coordinator = app.aiCoordinator
    private val modelManager = app.aiModelManager
    private val repository = app.repository

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private val _modelsStorageBytes = MutableStateFlow(modelManager.getTotalInstalledSizeBytes())
    val modelsStorageBytes: StateFlow<Long> = _modelsStorageBytes.asStateFlow()

    private val _availableStorageBytes = MutableStateFlow(modelManager.getAvailableStorageBytes())
    val availableStorageBytes: StateFlow<Long> = _availableStorageBytes.asStateFlow()

    private val _isVerifyingModelId = MutableStateFlow<String?>(null)
    val isVerifyingModelId: StateFlow<String?> = _isVerifyingModelId.asStateFlow()

    private val _activeBackends = MutableStateFlow(AiActiveBackends())
    val activeBackends: StateFlow<AiActiveBackends> = _activeBackends.asStateFlow()

    private val _u2NetReady = MutableStateFlow(false)
    val u2NetReady: StateFlow<Boolean> = _u2NetReady.asStateFlow()

    private val _clipReady = MutableStateFlow(false)
    val clipReady: StateFlow<Boolean> = _clipReady.asStateFlow()

    val aiSettings: StateFlow<AiSettings> = aiPrefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AiSettings()
    )

    val workStatus: StateFlow<AiWorkStatus> = coordinator.workStatus

    val publicMediaCount: StateFlow<Int> = repository.allEnrichedMedia
        .map { list -> list.count { !it.isPrivate } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val ocrIndexedCount: StateFlow<Int> = aiDao.observeOcrIndexedCount(AiCoordinator.OCR_VERSION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val ocrMatchCount: StateFlow<Int> = aiDao.observeOcrMatchCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val labelsIndexedCount: StateFlow<Int> = aiDao.observeLabelsIndexedCount(AiCoordinator.LABELS_VERSION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val objectsIndexedCount: StateFlow<Int> = aiDao.observeObjectsIndexedCount(AiCoordinator.OBJECTS_VERSION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val embeddingsIndexedCount: StateFlow<Int> = aiDao.observeEmbeddingsIndexedCount(AiCoordinator.EMBEDDING_VERSION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val facesIndexedCount: StateFlow<Int> = aiDao.observeFacesIndexedCount(AiCoordinator.FACES_VERSION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val cleanerIndexedCount: StateFlow<Int> = aiDao.observeCleanerIndexedCount(AiCoordinator.CLEANER_VERSION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val labelSummaries: StateFlow<List<AiLabelSummary>> = aiDao.observeLabelSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val objectSummaries: StateFlow<List<AiObjectSummary>> = aiDao.observeObjectSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeLabelsByMedia: StateFlow<Map<Long, List<AiPhotoLabelEntity>>> = aiDao.observeActiveLabels()
        .map { list -> list.groupBy { it.mediaId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val detectedObjectsByMedia: StateFlow<Map<Long, List<AiDetectedObjectEntity>>> =
        aiDao.observeAllDetectedObjects()
            .map { list -> list.groupBy { it.mediaId } }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val allEmbeddingsList: StateFlow<List<AiEmbeddingEntity>> = aiDao.observeAllEmbeddings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val embeddingsByMedia: StateFlow<Map<Long, AiEmbeddingEntity>> = allEmbeddingsList
        .map { list -> list.associateBy { it.mediaId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val ocrByMedia: StateFlow<Map<Long, AiOcrTextEntity>> = aiDao.observeAllNonEmptyOcr()
        .map { list -> list.associateBy { it.mediaId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val personGroups: StateFlow<List<PersonGroupWithStats>> = aiDao.observePersonGroupsWithStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val installedModels: StateFlow<List<AiModelEntity>> = aiDao.observeModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val protectedFolders: StateFlow<List<AiProtectedFolderEntity>> = aiDao.observeProtectedFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cleanerReport: StateFlow<CleanerReport> = combine(
        repository.allEnrichedMedia,
        aiDao.observeAllCleanerMetrics(),
        protectedFolders
    ) { media, metrics, protected ->
        val protectedIds = protected.mapTo(HashSet()) { it.bucketId }
        GalleryCleanerAnalyzer.buildReport(
            mediaItems = media,
            metricsByMedia = metrics.associateBy { it.mediaId },
            protectedBucketIds = protectedIds
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CleanerReport())

    init {
        viewModelScope.launch {
            installedModels.collect {
                refreshActiveBackends()
            }
        }
        refreshActiveBackends()
    }

    fun refreshActiveBackends() = viewModelScope.launch {
        _activeBackends.value = coordinator.getActiveBackends()
        _u2NetReady.value = coordinator.isU2NetReady()
        _clipReady.value = coordinator.isMobileClipReady()
    }

    fun observeFacesForPerson(personId: Long): Flow<List<AiFaceEntity>> =
        aiDao.observeFacesForPerson(personId)

    fun observeMediaIdsForPerson(personId: Long): Flow<List<Long>> =
        aiDao.observeMediaIdsForPerson(personId)

    fun observeLabelsForMedia(mediaId: Long): Flow<List<AiPhotoLabelEntity>> =
        aiDao.observeLabelsForMedia(mediaId)

    fun observeDetectedObjectsForMedia(mediaId: Long): Flow<List<AiDetectedObjectEntity>> =
        aiDao.observeDetectedObjectsForMedia(mediaId)

    fun computeSmartSearch(
        query: String,
        mediaItems: List<MediaItemUi>,
        queryVector: FloatArray? = null,
        queryModelId: String? = null
    ): List<SmartSearchMatch> {
        if (!aiSettings.value.smartSearchEnabled) return emptyList()
        return SemanticSearchEngine.search(
            query = query,
            mediaItems = mediaItems,
            labelsByMedia = activeLabelsByMedia.value,
            ocrByMedia = ocrByMedia.value,
            objectsByMedia = detectedObjectsByMedia.value,
            queryVector = queryVector,
            queryModelId = queryModelId,
            embeddingsByMedia = embeddingsByMedia.value
        )
    }

    suspend fun computeTextQueryEmbedding(query: String): Pair<String, FloatArray>? {
        if (query.trim().length < 2) return null
        return coordinator.computeTextQueryEmbedding(query)
    }

    fun findVisuallySimilar(mediaId: Long, topK: Int = 20): List<Pair<Long, Float>> {
        return SemanticSearchEngine.findVisuallySimilar(
            targetMediaId = mediaId,
            embeddings = allEmbeddingsList.value,
            topK = topK
        )
    }

    suspend fun segmentObjectWithU2Net(bitmap: Bitmap): Result<FloatArray> =
        coordinator.segmentGeneralObject(bitmap)

    fun emitMessage(msg: String) {
        _snackbar.tryEmit(msg)
    }

    // ---- Feature Toggles ----
    fun setSmartSearchEnabled(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setSmartSearchEnabled(enabled)
    }

    fun setOcrEnabled(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setOcrEnabled(enabled)
    }

    fun setObjectDetectionEnabled(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setObjectDetectionEnabled(enabled)
    }

    fun setAutoApplyObjectTags(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setAutoApplyObjectTags(enabled)
    }

    fun setCleanerEnabled(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setCleanerEnabled(enabled)
    }

    fun setBatteryAware(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setBatteryAware(enabled)
    }

    fun setFaceRecognitionOptIn(enabled: Boolean) = viewModelScope.launch {
        aiPrefs.setFaceRecognitionOptIn(enabled)
        if (enabled) {
            emitMessage("Face grouping enabled. Tap Scan Now to analyze photos locally.")
        } else {
            emitMessage("Face recognition paused. You can also clear saved face data anytime.")
        }
    }

    // ---- Protected Folders ----
    fun toggleProtectedFolder(
        bucketId: Long,
        folderName: String,
        protect: Boolean,
        excludeFromIndexing: Boolean = false
    ) = viewModelScope.launch {
        if (protect) {
            aiDao.upsertProtectedFolder(
                AiProtectedFolderEntity(
                    bucketId = bucketId,
                    folderName = folderName,
                    excludeFromIndexing = excludeFromIndexing
                )
            )
            emitMessage("Protected folder \"$folderName\" from AI Cleaner")
        } else {
            aiDao.removeProtectedFolder(bucketId)
            emitMessage("Removed protection from \"$folderName\"")
        }
    }

    // ---- Background Indexing Controls ----
    fun startBackgroundIndexing(forceAll: Boolean = false) = viewModelScope.launch {
        coordinator.enqueueIndexing(forceAll = forceAll)
        emitMessage(if (forceAll) "Queued full offline AI scan" else "Queued incremental offline AI scan")
    }

    fun runImmediateScan(forceAll: Boolean = false) = viewModelScope.launch {
        val count = coordinator.runIndexingPass(forceAll = forceAll, maxBatchSize = 40)
        emitMessage(
            if (count > 0) "Indexed $count item${if (count == 1) "" else "s"} offline"
            else "Library is already up to date"
        )
    }

    fun pauseIndexing() = viewModelScope.launch {
        coordinator.pauseIndexing()
        emitMessage("AI indexing paused")
    }

    fun resumeIndexing() = viewModelScope.launch {
        coordinator.resumeIndexing()
        emitMessage("AI indexing resumed")
    }

    fun cancelIndexing() = viewModelScope.launch {
        coordinator.cancelIndexing()
        emitMessage("AI indexing cancelled")
    }

    // ---- Label Dismissal & Tag Integration ----
    fun dismissLabel(mediaId: Long, normalizedLabel: String) = viewModelScope.launch {
        aiDao.setLabelDismissed(mediaId, normalizedLabel, true)
        emitMessage("AI tag dismissed (won't be re-added)")
    }

    fun restoreLabel(mediaId: Long, normalizedLabel: String) = viewModelScope.launch {
        aiDao.setLabelDismissed(mediaId, normalizedLabel, false)
    }

    fun promoteLabelToTag(mediaId: Long, label: String) = viewModelScope.launch {
        repository.createOrGetTag(label).onSuccess { tag ->
            repository.assignTagsToMedia(listOf(mediaId), listOf(tag.tagId))
            emitMessage("Added #$label tag")
        }.onFailure {
            emitMessage("Could not add tag: ${it.message ?: "Error"}")
        }
    }

    // ---- People Management ----
    fun renamePerson(personId: Long, newName: String) = viewModelScope.launch {
        val clean = newName.trim()
        if (clean.isEmpty()) return@launch
        aiDao.renamePersonGroup(personId, clean)
        emitMessage("Renamed to $clean")
    }

    fun mergePeople(sourcePersonId: Long, targetPersonId: Long) = viewModelScope.launch {
        if (sourcePersonId == targetPersonId) return@launch
        aiDao.mergePersonGroups(sourcePersonId, targetPersonId)
        emitMessage("Merged person albums")
    }

    fun splitFaceToNewPerson(faceId: Long, coverMediaId: Long, newName: String = "New Person") = viewModelScope.launch {
        aiDao.splitFaceIntoNewGroup(faceId, newName.trim().ifBlank { "New Person" }, coverMediaId)
        emitMessage("Moved face to a new person group")
    }

    fun reassignFaceToPerson(faceId: Long, targetPersonId: Long) = viewModelScope.launch {
        aiDao.assignFaceToPerson(faceId, targetPersonId)
        emitMessage("Face reassigned")
    }

    fun deletePersonGroup(personId: Long) = viewModelScope.launch {
        aiDao.deletePersonAndFaces(personId)
        emitMessage("Deleted person group")
    }

    fun reprocessPeople() = viewModelScope.launch {
        val groups = coordinator.reclusterFaces()
        emitMessage("Reclustered faces into $groups group${if (groups == 1) "" else "s"}")
    }

    fun clearAllFaceData() = viewModelScope.launch {
        aiDao.clearAllFaceRecognitionData()
        emitMessage("Cleared all face embeddings & people groups")
    }

    // ---- Privacy / Clearing Data ----
    fun clearOcrData() = viewModelScope.launch {
        aiDao.clearAllOcr()
        aiDao.resetOcrVersions()
        emitMessage("Cleared OCR text index")
    }

    fun clearAllAiData() = viewModelScope.launch {
        coordinator.cancelIndexing()
        aiDao.clearAllAiGeneratedData()
        emitMessage("Cleared all offline AI indexes")
    }

    // ---- Optional ONNX Model Manager ----
    fun refreshStorageStats() {
        _modelsStorageBytes.value = modelManager.getTotalInstalledSizeBytes()
        _availableStorageBytes.value = modelManager.getAvailableStorageBytes()
    }

    fun importModel(modelId: String, uri: Uri) = viewModelScope.launch {
        _isVerifyingModelId.value = modelId
        modelManager.importModelFromUri(modelId, uri)
            .onSuccess { model ->
                refreshStorageStats()
                refreshActiveBackends()
                emitMessage("Installed ${model.displayName} (tap Validate to verify tensor contract)")
            }
            .onFailure { err ->
                emitMessage("Import failed: ${err.message ?: "Invalid model file"}")
            }
        _isVerifyingModelId.value = null
    }

    fun importAuxFile(modelId: String, uri: Uri) = viewModelScope.launch {
        _isVerifyingModelId.value = modelId
        modelManager.importAuxFileFromUri(modelId, uri)
            .onSuccess { file ->
                refreshStorageStats()
                refreshActiveBackends()
                emitMessage("Imported companion file: ${file.name}")
            }
            .onFailure { err ->
                emitMessage("Companion import failed: ${err.message ?: "Invalid file"}")
            }
        _isVerifyingModelId.value = null
    }

    fun validateModel(modelId: String) = viewModelScope.launch {
        _isVerifyingModelId.value = modelId
        val result = coordinator.validateInstalledModel(modelId)
        refreshActiveBackends()
        emitMessage(
            if (result.isValid) "Model verified & active! ${result.contract?.inputSummary.orEmpty()}"
            else "Incompatible model: ${result.reason}"
        )
        _isVerifyingModelId.value = null
    }

    fun verifyModel(modelId: String) = viewModelScope.launch {
        _isVerifyingModelId.value = modelId
        val ok = modelManager.verifyInstalledModel(modelId)
        refreshActiveBackends()
        emitMessage(
            if (ok) "Model integrity verified (SHA-256 OK)"
            else "Integrity check failed — model flagged as corrupted"
        )
        _isVerifyingModelId.value = null
    }

    fun deleteModel(modelId: String) = viewModelScope.launch {
        coordinator.releaseOnnxSessions()
        modelManager.deleteModel(modelId)
        refreshStorageStats()
        refreshActiveBackends()
        emitMessage("Removed optional ONNX model")
    }
}
