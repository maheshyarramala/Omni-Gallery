package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AiDetectedObjectEntity
import com.example.data.db.AiFaceEntity
import com.example.data.db.AiModelEntity
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPersonGroupEntity
import com.example.data.db.AiPhotoLabelEntity
import com.example.data.db.AiProtectedFolderEntity
import com.example.data.db.GalleryDatabase
import com.example.security.VaultKeyProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AiAndroidIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: GalleryDatabase

    private val inMemoryKeyProvider = object : VaultKeyProvider {
        private val key: SecretKey by lazy {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        }
        override fun getOrCreateKey(): SecretKey = key
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `face embedding cipher round trips vectors and rejects tampered ciphertext`() {
        val cipher = FaceEmbeddingCipher(inMemoryKeyProvider)
        val vector = FloatArray(64) { i -> (i - 32) / 64f }
        val encrypted = cipher.encrypt(vector)

        val decrypted = cipher.decrypt(encrypted.iv, encrypted.ciphertext)
        assertNotNull(decrypted)
        assertEquals(vector.size, decrypted!!.size)
        for (i in vector.indices) {
            assertEquals(vector[i], decrypted[i], 1e-6f)
        }

        val tampered = encrypted.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        assertNull(cipher.decrypt(encrypted.iv, tampered))
    }

    @Test
    fun `model manager verifies sha256, tracks validation state, rejects mismatch and deletes aux`() = runBlocking {
        val manager = AiModelManager(context, db.aiDao())
        val spec = AiModelsCatalog.findById(AiModelsCatalog.PADDLE_OCR_V4_TELUGU)!!
        val payload = "onnx-test-payload-bytes".toByteArray()
        val goodSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }

        val badResult = runCatching {
            manager.importModelStream(spec, ByteArrayInputStream(payload), expectedSha256 = "0".repeat(64))
        }
        assertTrue(badResult.isFailure)
        assertFalse(manager.isModelFilePresent(spec.modelId))

        val installed = manager.importModelStream(spec, ByteArrayInputStream(payload), expectedSha256 = goodSha)
        // Freshly imported model MUST stay INSTALLED (unvalidated) until shape validation succeeds.
        assertEquals(AiModelEntity.STATUS_INSTALLED, installed.status)
        assertFalse(installed.inferenceValidated)
        assertTrue(manager.verifyInstalledModel(spec.modelId))

        // Failed validation marks STATUS_INCOMPATIBLE
        manager.updateValidationResult(
            modelId = spec.modelId,
            validated = false,
            inputShapeInfo = "FLOAT [1, 3, 24, 24]",
            outputShapeInfo = "FLOAT [1, 10]",
            incompatible = true
        )
        assertEquals(AiModelEntity.STATUS_INCOMPATIBLE, db.aiDao().getModel(spec.modelId)?.status)
        assertFalse(db.aiDao().getModel(spec.modelId)!!.inferenceValidated)

        // Successful validation promotes to STATUS_VERIFIED_ACTIVE
        manager.updateValidationResult(
            modelId = spec.modelId,
            validated = true,
            inputShapeInfo = "FLOAT [1, 3, 48, -1]",
            outputShapeInfo = "FLOAT [1, -1, 128]",
            incompatible = false
        )
        assertEquals(AiModelEntity.STATUS_VERIFIED_ACTIVE, db.aiDao().getModel(spec.modelId)?.status)
        assertTrue(db.aiDao().getModel(spec.modelId)!!.inferenceValidated)

        // Simulate on-disk corruption -> must drop validation & flag corrupted
        manager.modelFileFor(spec.modelId).writeText("corrupted!")
        assertFalse(manager.verifyInstalledModel(spec.modelId))
        val corrupted = db.aiDao().getModel(spec.modelId)!!
        assertEquals(AiModelEntity.STATUS_CORRUPTED, corrupted.status)
        assertFalse(corrupted.inferenceValidated)

        // Write companion dict and verify deletion cleans both
        manager.auxFileFor(spec.modelId).writeText("అ\nఆ\nఇ\n")
        assertTrue(manager.isAuxFilePresent(spec.modelId))
        manager.deleteModel(spec.modelId)
        assertFalse(manager.isModelFilePresent(spec.modelId))
        assertFalse(manager.isAuxFilePresent(spec.modelId))
        assertNull(db.aiDao().getModel(spec.modelId))
    }

    @Test
    fun `onnx inference engine rejects corrupt model file gracefully`() {
        val engine = OnnxInferenceEngine(maxLoadedSessions = 1)
        val corrupt = File(context.cacheDir, "corrupt_test.onnx").apply {
            writeText("definitely-not-a-valid-onnx-protobuf")
        }
        try {
            val res = engine.validateModel(AiModelsCatalog.EFFICIENTDET_ONNX, corrupt) { contract ->
                OnnxModelRunners.validateByModelId(AiModelsCatalog.EFFICIENTDET_ONNX, contract)
            }
            assertFalse(res.isValid)
            assertTrue(res.reason.isNotBlank())
        } finally {
            engine.close()
            corrupt.delete()
        }
    }

    @Test
    fun `background removal composites modes and refines mask edges`() {
        val src = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                src.setPixel(x, y, Color.rgb(220, 40, 60))
            }
        }
        val mask = FloatArray(64) { i -> if (i % 8 < 4) 0f else 1f }

        val transparent = BackgroundRemovalProcessor.compositeSubjectMask(
            src, mask, CutoutBackgroundMode.TRANSPARENT
        )
        assertEquals(0, Color.alpha(transparent.getPixel(0, 0)))
        assertEquals(255, Color.alpha(transparent.getPixel(7, 7)))

        val solidWhite = BackgroundRemovalProcessor.compositeSubjectMask(
            src, mask, CutoutBackgroundMode.SOLID_WHITE, solidColor = Color.WHITE
        )
        assertEquals(Color.WHITE, solidWhite.getPixel(0, 0))
        assertEquals(Color.rgb(220, 40, 60), solidWhite.getPixel(7, 7))

        val blurred = BackgroundRemovalProcessor.compositeSubjectMask(
            src, mask, CutoutBackgroundMode.BLURRED
        )
        assertEquals(255, Color.alpha(blurred.getPixel(0, 0)))
        assertEquals(255, Color.alpha(blurred.getPixel(7, 7)))

        // Morphological erode shrinks the foreground mask; dilate expands it.
        val dilated = BackgroundRemovalProcessor.refineMask(mask, 8, 8, threshold = 0.5f, softness = 0f, erodeDilateRadius = 1)
        val eroded = BackgroundRemovalProcessor.refineMask(mask, 8, 8, threshold = 0.5f, softness = 0f, erodeDilateRadius = -1)
        assertTrue("Dilate should expand foreground boundary", dilated[0 * 8 + 3] > 0.5f)
        assertTrue("Erode should shrink foreground boundary", eroded[0 * 8 + 4] < 0.5f)

        src.recycle()
        transparent.recycle()
        solidWhite.recycle()
        blurred.recycle()
    }

    @Test
    fun `ai dao handles detected objects, protected folders, dismissed labels, ocr, and people`() = runBlocking {
        val dao = db.aiDao()

        // OCR search (including mixed script)
        dao.upsertOcrText(
            AiOcrTextEntity(10L, "Boarding Pass రశీదు", "boarding pass రశీదు", wordCount = 3, detectedScripts = "multi:en,te")
        )
        assertEquals(listOf(10L), dao.searchMediaIdsByOcrText("boarding"))
        assertEquals(listOf(10L), dao.searchMediaIdsByOcrText("రశీదు"))

        // Detected objects CRUD & summaries
        dao.replaceDetectedObjectsForMedia(
            10L,
            listOf(
                AiDetectedObjectEntity(
                    mediaId = 10L, label = "Car", normalizedLabel = "car", confidence = 0.88f,
                    leftNorm = 0.1f, topNorm = 0.2f, rightNorm = 0.7f, bottomNorm = 0.8f,
                    source = "mlkit_object_detection", modelId = "mlkit_obj_v1"
                )
            )
        )
        assertEquals(1, dao.getDetectedObjectsForMedia(10L).size)
        assertEquals("car", dao.observeObjectSummaries().first().first().normalizedLabel)

        // Protected folders CRUD
        dao.upsertProtectedFolder(AiProtectedFolderEntity(99L, "Work Scans", excludeFromIndexing = true))
        assertEquals(1, dao.getProtectedFolders().size)
        assertTrue(dao.getProtectedFolders().first().excludeFromIndexing)
        dao.removeProtectedFolder(99L)
        assertTrue(dao.getProtectedFolders().isEmpty())

        // Dismissed label must not be overwritten by insertLabelsIgnore
        dao.insertLabelsIgnore(listOf(AiPhotoLabelEntity(10L, "dog", "Dog", 0.9f)))
        dao.setLabelDismissed(10L, "dog", true)
        dao.insertLabelsIgnore(listOf(AiPhotoLabelEntity(10L, "dog", "Dog", 0.95f, isDismissed = false)))
        assertTrue(dao.getLabelsForMedia(10L).first().isDismissed)

        // People merge, split, and clear
        val p1 = dao.insertPersonGroup(AiPersonGroupEntity(displayName = "Alice", coverMediaId = 1L))
        val p2 = dao.insertPersonGroup(AiPersonGroupEntity(displayName = "Bob", coverMediaId = 2L))
        val f1 = dao.insertFace(
            AiFaceEntity(
                mediaId = 1L, personId = p1,
                leftNorm = 0.1f, topNorm = 0.1f, rightNorm = 0.5f, bottomNorm = 0.5f,
                embeddingIv = ByteArray(12), encryptedEmbedding = ByteArray(16), modelId = "test"
            )
        )
        dao.insertFace(
            AiFaceEntity(
                mediaId = 2L, personId = p2,
                leftNorm = 0.1f, topNorm = 0.1f, rightNorm = 0.5f, bottomNorm = 0.5f,
                embeddingIv = ByteArray(12), encryptedEmbedding = ByteArray(16), modelId = "test"
            )
        )

        dao.mergePersonGroups(p2, p1)
        assertNull(dao.getPersonGroup(p2))
        assertEquals(2, dao.observePersonGroupsWithStats().first().first { it.personId == p1 }.faceCount)

        val splitId = dao.splitFaceIntoNewGroup(f1, "Split Person", 1L)
        assertNotNull(dao.getPersonGroup(splitId))
        assertEquals(1, dao.observePersonGroupsWithStats().first().first { it.personId == splitId }.faceCount)

        dao.clearAllFaceRecognitionData()
        assertTrue(dao.getAllFaces().isEmpty())
        assertTrue(dao.observePersonGroupsWithStats().first().isEmpty())
    }

    @Test
    fun `migration 2 to 3 to 4 preserves existing rows and creates v4 AI schema`() {
        val dbName = "migration_2_3_4_test.db"
        context.deleteDatabase(dbName)
        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `hidden_media` (`media_id` INTEGER NOT NULL, `reason` TEXT NOT NULL, `hidden_at` INTEGER NOT NULL, `encrypted_path` TEXT, `original_uri` TEXT, PRIMARY KEY(`media_id`))"
                        )
                        db.execSQL(
                            "INSERT INTO `hidden_media` (`media_id`, `reason`, `hidden_at`, `encrypted_path`, `original_uri`) VALUES (42, 'PRIVATE', 1234, '/vault/42.enc', 'content://42')"
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val sqlite = helper.writableDatabase
        GalleryDatabase.MIGRATION_2_3.migrate(sqlite)
        // Seed a v3 OCR row to confirm MIGRATION_3_4 preserves it.
        sqlite.execSQL("INSERT INTO `ai_ocr_text` (`media_id`, `recognized_text`, `normalized_text`, `language_hint`, `word_count`, `updated_at`) VALUES (7, 'Hello', 'hello', 'en', 1, 999)")
        GalleryDatabase.MIGRATION_3_4.migrate(sqlite)

        val hiddenCursor = sqlite.query("SELECT media_id, encrypted_path FROM hidden_media WHERE media_id = 42")
        assertTrue(hiddenCursor.moveToFirst())
        assertEquals(42L, hiddenCursor.getLong(0))
        assertEquals("/vault/42.enc", hiddenCursor.getString(1))
        hiddenCursor.close()

        val ocrCursor = sqlite.query("SELECT media_id, recognized_text, detected_scripts, model_id FROM ai_ocr_text WHERE media_id = 7")
        assertTrue(ocrCursor.moveToFirst())
        assertEquals("Hello", ocrCursor.getString(1))
        ocrCursor.close()

        val tables = listOf(
            "ai_index_state", "ai_ocr_text", "ai_photo_labels", "ai_detected_objects",
            "ai_embeddings", "ai_person_groups", "ai_faces",
            "ai_cleaner_metrics", "ai_models", "ai_protected_folders"
        )
        for (table in tables) {
            val c = sqlite.query("SELECT COUNT(*) FROM `$table`")
            assertTrue("Table $table missing", c.moveToFirst())
            c.close()
        }
        helper.close()
        context.deleteDatabase(dbName)
    }
}
