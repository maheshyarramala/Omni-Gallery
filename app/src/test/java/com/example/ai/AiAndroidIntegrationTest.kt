package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AiFaceEntity
import com.example.data.db.AiModelEntity
import com.example.data.db.AiOcrTextEntity
import com.example.data.db.AiPersonGroupEntity
import com.example.data.db.AiPhotoLabelEntity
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
    fun `model manager verifies sha256, rejects mismatch, flags corruption and deletes`() = runBlocking {
        val manager = AiModelManager(context, db.aiDao())
        val spec = AiModelsCatalog.findById(AiModelsCatalog.PADDLE_OCR_V4)!!
        val payload = "onnx-test-payload-bytes".toByteArray()
        val goodSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }

        val badResult = runCatching {
            manager.importModelStream(spec, ByteArrayInputStream(payload), expectedSha256 = "0".repeat(64))
        }
        assertTrue(badResult.isFailure)
        assertFalse(manager.isModelFilePresent(spec.modelId))

        val installed = manager.importModelStream(spec, ByteArrayInputStream(payload), expectedSha256 = goodSha)
        assertEquals(AiModelEntity.STATUS_INSTALLED, installed.status)
        assertTrue(manager.verifyInstalledModel(spec.modelId))

        // Simulate on-disk corruption
        manager.modelFileFor(spec.modelId).writeText("corrupted!")
        assertFalse(manager.verifyInstalledModel(spec.modelId))
        assertEquals(AiModelEntity.STATUS_CORRUPTED, db.aiDao().getModel(spec.modelId)?.status)

        manager.deleteModel(spec.modelId)
        assertFalse(manager.isModelFilePresent(spec.modelId))
        assertNull(db.aiDao().getModel(spec.modelId))
    }

    @Test
    fun `background removal composites transparent, solid and blurred modes accurately`() {
        val src = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                src.setPixel(x, y, Color.rgb(220, 40, 60))
            }
        }
        // Left half background (0f), right half subject (1f)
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

        src.recycle()
        transparent.recycle()
        solidWhite.recycle()
        blurred.recycle()
    }

    @Test
    fun `ai dao protects dismissed labels, searches OCR, merges, splits and clears people`() = runBlocking {
        val dao = db.aiDao()

        // OCR search
        dao.upsertOcrText(AiOcrTextEntity(10L, "Boarding Pass NYC", "boarding pass nyc", wordCount = 3))
        assertEquals(listOf(10L), dao.searchMediaIdsByOcrText("boarding"))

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
    fun `migration 2 to 3 creates all AI tables and preserves existing v2 hidden media`() {
        val dbName = "migration_2_3_test.db"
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

        val hiddenCursor = sqlite.query("SELECT media_id, encrypted_path FROM hidden_media WHERE media_id = 42")
        assertTrue(hiddenCursor.moveToFirst())
        assertEquals(42L, hiddenCursor.getLong(0))
        assertEquals("/vault/42.enc", hiddenCursor.getString(1))
        hiddenCursor.close()

        val tables = listOf(
            "ai_index_state", "ai_ocr_text", "ai_photo_labels",
            "ai_embeddings", "ai_person_groups", "ai_faces",
            "ai_cleaner_metrics", "ai_models"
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
