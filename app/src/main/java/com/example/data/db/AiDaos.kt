package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AiDao {
    // ---- Index State ----
    @Query("SELECT * FROM ai_index_state WHERE media_id = :mediaId LIMIT 1")
    suspend fun getIndexState(mediaId: Long): AiIndexStateEntity?

    @Query("SELECT * FROM ai_index_state WHERE media_id IN (:mediaIds)")
    suspend fun getIndexStates(mediaIds: List<Long>): List<AiIndexStateEntity>

    @Query("SELECT media_id FROM ai_index_state")
    suspend fun getAllIndexStateMediaIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIndexState(state: AiIndexStateEntity)

    @Query("SELECT COUNT(*) FROM ai_index_state WHERE ocr_version >= :version")
    fun observeOcrIndexedCount(version: Int): Flow<Int>

    @Query("SELECT COUNT(*) FROM ai_index_state WHERE labels_version >= :version")
    fun observeLabelsIndexedCount(version: Int): Flow<Int>

    @Query("SELECT COUNT(*) FROM ai_index_state WHERE objects_version >= :version")
    fun observeObjectsIndexedCount(version: Int): Flow<Int>

    @Query("SELECT COUNT(*) FROM ai_index_state WHERE embedding_version >= :version")
    fun observeEmbeddingsIndexedCount(version: Int): Flow<Int>

    @Query("SELECT COUNT(*) FROM ai_index_state WHERE faces_version >= :version")
    fun observeFacesIndexedCount(version: Int): Flow<Int>

    @Query("SELECT COUNT(*) FROM ai_index_state WHERE cleaner_version >= :version")
    fun observeCleanerIndexedCount(version: Int): Flow<Int>

    @Query("UPDATE ai_index_state SET ocr_version = 0, ocr_model_id = ''")
    suspend fun resetOcrVersions()

    @Query("UPDATE ai_index_state SET labels_version = 0")
    suspend fun resetLabelsVersions()

    @Query("UPDATE ai_index_state SET objects_version = 0")
    suspend fun resetObjectsVersions()

    @Query("UPDATE ai_index_state SET embedding_version = 0, embedding_model_id = ''")
    suspend fun resetEmbeddingVersions()

    @Query("UPDATE ai_index_state SET faces_version = 0, faces_model_id = ''")
    suspend fun resetFacesVersions()

    @Query("UPDATE ai_index_state SET cleaner_version = 0")
    suspend fun resetCleanerVersions()

    @Query("DELETE FROM ai_index_state WHERE media_id IN (:ids)")
    suspend fun deleteIndexStates(ids: List<Long>)

    // ---- OCR ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOcrText(entity: AiOcrTextEntity)

    @Query("SELECT * FROM ai_ocr_text WHERE media_id = :mediaId LIMIT 1")
    suspend fun getOcrText(mediaId: Long): AiOcrTextEntity?

    @Query("SELECT * FROM ai_ocr_text WHERE word_count > 0")
    fun observeAllNonEmptyOcr(): Flow<List<AiOcrTextEntity>>

    @Query("SELECT media_id FROM ai_ocr_text WHERE normalized_text LIKE '%' || :query || '%' AND word_count > 0")
    suspend fun searchMediaIdsByOcrText(query: String): List<Long>

    @Query("SELECT COUNT(*) FROM ai_ocr_text WHERE word_count > 0")
    fun observeOcrMatchCount(): Flow<Int>

    @Query("DELETE FROM ai_ocr_text WHERE media_id IN (:ids)")
    suspend fun deleteOcrForMedia(ids: List<Long>)

    @Query("DELETE FROM ai_ocr_text")
    suspend fun clearAllOcr()

    // ---- Auto Labels / Image Classification ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLabelsIgnore(labels: List<AiPhotoLabelEntity>)

    @Query("SELECT * FROM ai_photo_labels WHERE is_dismissed = 0")
    fun observeActiveLabels(): Flow<List<AiPhotoLabelEntity>>

    @Query("SELECT * FROM ai_photo_labels WHERE media_id = :mediaId ORDER BY confidence DESC")
    fun observeLabelsForMedia(mediaId: Long): Flow<List<AiPhotoLabelEntity>>

    @Query("SELECT * FROM ai_photo_labels WHERE media_id = :mediaId")
    suspend fun getLabelsForMedia(mediaId: Long): List<AiPhotoLabelEntity>

    @Query(
        """
        SELECT normalized_label, MIN(label) AS label, COUNT(DISTINCT media_id) AS item_count
        FROM ai_photo_labels
        WHERE is_dismissed = 0
        GROUP BY normalized_label
        ORDER BY item_count DESC, label COLLATE NOCASE ASC
        """
    )
    fun observeLabelSummaries(): Flow<List<AiLabelSummary>>

    @Query("UPDATE ai_photo_labels SET is_dismissed = :dismissed WHERE media_id = :mediaId AND normalized_label = :normalizedLabel")
    suspend fun setLabelDismissed(mediaId: Long, normalizedLabel: String, dismissed: Boolean)

    @Query("DELETE FROM ai_photo_labels WHERE media_id IN (:ids)")
    suspend fun deleteLabelsForMedia(ids: List<Long>)

    @Query("DELETE FROM ai_photo_labels WHERE is_dismissed = 0")
    suspend fun clearActiveLabels()

    @Query("DELETE FROM ai_photo_labels")
    suspend fun clearAllLabels()

    // ---- Object Detection (Bounding Boxes) ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDetectedObjects(objects: List<AiDetectedObjectEntity>)

    @Query("SELECT * FROM ai_detected_objects")
    fun observeAllDetectedObjects(): Flow<List<AiDetectedObjectEntity>>

    @Query("SELECT * FROM ai_detected_objects WHERE media_id = :mediaId ORDER BY confidence DESC")
    fun observeDetectedObjectsForMedia(mediaId: Long): Flow<List<AiDetectedObjectEntity>>

    @Query("SELECT * FROM ai_detected_objects WHERE media_id = :mediaId ORDER BY confidence DESC")
    suspend fun getDetectedObjectsForMedia(mediaId: Long): List<AiDetectedObjectEntity>

    @Query(
        """
        SELECT normalized_label, MIN(label) AS label, COUNT(DISTINCT media_id) AS item_count
        FROM ai_detected_objects
        GROUP BY normalized_label
        ORDER BY item_count DESC, label COLLATE NOCASE ASC
        """
    )
    fun observeObjectSummaries(): Flow<List<AiObjectSummary>>

    @Query("DELETE FROM ai_detected_objects WHERE media_id IN (:ids)")
    suspend fun deleteDetectedObjectsForMedia(ids: List<Long>)

    @Query("DELETE FROM ai_detected_objects")
    suspend fun clearAllDetectedObjects()

    @Transaction
    suspend fun replaceDetectedObjectsForMedia(mediaId: Long, objects: List<AiDetectedObjectEntity>) {
        deleteDetectedObjectsForMedia(listOf(mediaId))
        if (objects.isNotEmpty()) insertDetectedObjects(objects)
    }

    // ---- Embeddings ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmbedding(entity: AiEmbeddingEntity)

    @Query("SELECT * FROM ai_embeddings")
    fun observeAllEmbeddings(): Flow<List<AiEmbeddingEntity>>

    @Query("SELECT * FROM ai_embeddings")
    suspend fun getAllEmbeddings(): List<AiEmbeddingEntity>

    @Query("SELECT * FROM ai_embeddings WHERE model_id = :modelId")
    suspend fun getEmbeddingsByModel(modelId: String): List<AiEmbeddingEntity>

    @Query("SELECT * FROM ai_embeddings WHERE media_id = :mediaId LIMIT 1")
    suspend fun getEmbedding(mediaId: Long): AiEmbeddingEntity?

    @Query("SELECT COUNT(*) FROM ai_embeddings")
    fun observeEmbeddingCount(): Flow<Int>

    @Query("DELETE FROM ai_embeddings WHERE media_id IN (:ids)")
    suspend fun deleteEmbeddingsForMedia(ids: List<Long>)

    @Query("DELETE FROM ai_embeddings")
    suspend fun clearAllEmbeddings()

    // ---- People & Encrypted Face Embeddings ----
    @Query(
        """
        SELECT g.person_id, g.display_name, g.cover_media_id, g.is_named_by_user,
               COUNT(f.face_id) AS face_count,
               COUNT(DISTINCT f.media_id) AS photo_count
        FROM ai_person_groups g
        LEFT JOIN ai_faces f ON g.person_id = f.person_id
        GROUP BY g.person_id
        HAVING face_count > 0 OR g.is_named_by_user = 1
        ORDER BY photo_count DESC, g.display_name COLLATE NOCASE ASC
        """
    )
    fun observePersonGroupsWithStats(): Flow<List<PersonGroupWithStats>>

    @Query("SELECT * FROM ai_person_groups WHERE person_id = :personId LIMIT 1")
    suspend fun getPersonGroup(personId: Long): AiPersonGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonGroup(group: AiPersonGroupEntity): Long

    @Query("UPDATE ai_person_groups SET display_name = :name, is_named_by_user = 1, updated_at = :now WHERE person_id = :personId")
    suspend fun renamePersonGroup(personId: Long, name: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM ai_person_groups WHERE person_id = :personId")
    suspend fun deletePersonGroup(personId: Long)

    @Query("SELECT * FROM ai_faces")
    suspend fun getAllFaces(): List<AiFaceEntity>

    @Query("SELECT * FROM ai_faces WHERE model_id = :modelId")
    suspend fun getFacesByModel(modelId: String): List<AiFaceEntity>

    @Query("SELECT * FROM ai_faces WHERE person_id = :personId ORDER BY created_at DESC")
    fun observeFacesForPerson(personId: Long): Flow<List<AiFaceEntity>>

    @Query("SELECT * FROM ai_faces WHERE media_id = :mediaId")
    suspend fun getFacesForMedia(mediaId: Long): List<AiFaceEntity>

    @Query("SELECT DISTINCT media_id FROM ai_faces WHERE person_id = :personId")
    fun observeMediaIdsForPerson(personId: Long): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFace(face: AiFaceEntity): Long

    @Query("UPDATE ai_faces SET person_id = :newPersonId WHERE face_id = :faceId")
    suspend fun assignFaceToPerson(faceId: Long, newPersonId: Long)

    @Query("UPDATE ai_faces SET person_id = :targetPersonId WHERE person_id = :sourcePersonId")
    suspend fun reassignAllFaces(sourcePersonId: Long, targetPersonId: Long)

    @Query("DELETE FROM ai_faces WHERE media_id IN (:ids)")
    suspend fun deleteFacesForMedia(ids: List<Long>)

    @Query("DELETE FROM ai_faces WHERE person_id = :personId")
    suspend fun deleteFacesForPerson(personId: Long)

    @Query("DELETE FROM ai_faces")
    suspend fun clearAllFaces()

    @Query("DELETE FROM ai_person_groups")
    suspend fun clearAllPersonGroups()

    @Transaction
    suspend fun mergePersonGroups(sourcePersonId: Long, targetPersonId: Long) {
        if (sourcePersonId == targetPersonId) return
        reassignAllFaces(sourcePersonId, targetPersonId)
        deletePersonGroup(sourcePersonId)
    }

    @Transaction
    suspend fun splitFaceIntoNewGroup(faceId: Long, newGroupName: String, coverMediaId: Long): Long {
        val newPersonId = insertPersonGroup(
            AiPersonGroupEntity(
                displayName = newGroupName,
                coverMediaId = coverMediaId,
                isNamedByUser = false
            )
        )
        assignFaceToPerson(faceId, newPersonId)
        return newPersonId
    }

    @Transaction
    suspend fun deletePersonAndFaces(personId: Long) {
        deleteFacesForPerson(personId)
        deletePersonGroup(personId)
    }

    @Transaction
    suspend fun clearAllFaceRecognitionData() {
        clearAllFaces()
        clearAllPersonGroups()
        resetFacesVersions()
    }

    // ---- Cleaner Metrics ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCleanerMetrics(metrics: AiCleanerMetricsEntity)

    @Query("SELECT * FROM ai_cleaner_metrics")
    fun observeAllCleanerMetrics(): Flow<List<AiCleanerMetricsEntity>>

    @Query("SELECT * FROM ai_cleaner_metrics")
    suspend fun getAllCleanerMetrics(): List<AiCleanerMetricsEntity>

    @Query("DELETE FROM ai_cleaner_metrics WHERE media_id IN (:ids)")
    suspend fun deleteCleanerMetricsForMedia(ids: List<Long>)

    @Query("DELETE FROM ai_cleaner_metrics")
    suspend fun clearAllCleanerMetrics()

    // ---- Protected Folders ----
    @Query("SELECT * FROM ai_protected_folders ORDER BY folder_name COLLATE NOCASE ASC")
    fun observeProtectedFolders(): Flow<List<AiProtectedFolderEntity>>

    @Query("SELECT * FROM ai_protected_folders")
    suspend fun getProtectedFolders(): List<AiProtectedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProtectedFolder(folder: AiProtectedFolderEntity)

    @Query("DELETE FROM ai_protected_folders WHERE bucket_id = :bucketId")
    suspend fun removeProtectedFolder(bucketId: Long)

    // ---- Installed Models ----
    @Query("SELECT * FROM ai_models ORDER BY display_name ASC")
    fun observeModels(): Flow<List<AiModelEntity>>

    @Query("SELECT * FROM ai_models WHERE model_id = :modelId LIMIT 1")
    suspend fun getModel(modelId: String): AiModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModel(model: AiModelEntity)

    @Query("DELETE FROM ai_models WHERE model_id = :modelId")
    suspend fun deleteModelRecord(modelId: String)

    // ---- Cleanup helpers ----
    @Transaction
    suspend fun deleteAllAiDataForMedia(ids: List<Long>) {
        ids.chunked(400).forEach { chunk ->
            deleteIndexStates(chunk)
            deleteOcrForMedia(chunk)
            deleteLabelsForMedia(chunk)
            deleteDetectedObjectsForMedia(chunk)
            deleteEmbeddingsForMedia(chunk)
            deleteFacesForMedia(chunk)
            deleteCleanerMetricsForMedia(chunk)
        }
    }

    @Transaction
    suspend fun clearAllAiGeneratedData() {
        clearAllOcr()
        clearAllLabels()
        clearAllDetectedObjects()
        clearAllEmbeddings()
        clearAllFaces()
        clearAllPersonGroups()
        clearAllCleanerMetrics()
        resetOcrVersions()
        resetLabelsVersions()
        resetObjectsVersions()
        resetEmbeddingVersions()
        resetFacesVersions()
        resetCleanerVersions()
    }
}
