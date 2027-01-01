package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PhotoMetadataEntity::class,
        TagEntity::class,
        PhotoTagCrossRef::class,
        AlbumEntity::class,
        FavoriteEntity::class,
        HiddenMediaEntity::class,
        RecycleBinEntity::class,
        UserPreferencesEntity::class,
        AiIndexStateEntity::class,
        AiOcrTextEntity::class,
        AiPhotoLabelEntity::class,
        AiEmbeddingEntity::class,
        AiPersonGroupEntity::class,
        AiFaceEntity::class,
        AiCleanerMetricsEntity::class,
        AiModelEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class GalleryDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun tagDao(): TagDao
    abstract fun albumDao(): AlbumDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun aiDao(): AiDao

    companion object {
        const val DB_NAME = "tagvault_gallery.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE hidden_media ADD COLUMN encrypted_path TEXT")
                db.execSQL("ALTER TABLE hidden_media ADD COLUMN original_uri TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_index_state` (
                        `media_id` INTEGER NOT NULL,
                        `date_modified` INTEGER NOT NULL,
                        `size_bytes` INTEGER NOT NULL,
                        `ocr_version` INTEGER NOT NULL,
                        `labels_version` INTEGER NOT NULL,
                        `embedding_version` INTEGER NOT NULL,
                        `faces_version` INTEGER NOT NULL,
                        `cleaner_version` INTEGER NOT NULL,
                        `last_error` TEXT,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`media_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_index_state_date_modified` ON `ai_index_state` (`date_modified`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_index_state_ocr_version` ON `ai_index_state` (`ocr_version`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_index_state_labels_version` ON `ai_index_state` (`labels_version`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_index_state_embedding_version` ON `ai_index_state` (`embedding_version`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_index_state_faces_version` ON `ai_index_state` (`faces_version`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_index_state_cleaner_version` ON `ai_index_state` (`cleaner_version`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_ocr_text` (
                        `media_id` INTEGER NOT NULL,
                        `recognized_text` TEXT NOT NULL,
                        `normalized_text` TEXT NOT NULL,
                        `language_hint` TEXT NOT NULL,
                        `word_count` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`media_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_ocr_text_normalized_text` ON `ai_ocr_text` (`normalized_text`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_ocr_text_word_count` ON `ai_ocr_text` (`word_count`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_photo_labels` (
                        `media_id` INTEGER NOT NULL,
                        `normalized_label` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `confidence` REAL NOT NULL,
                        `source` TEXT NOT NULL,
                        `is_dismissed` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`media_id`, `normalized_label`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_photo_labels_media_id` ON `ai_photo_labels` (`media_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_photo_labels_normalized_label` ON `ai_photo_labels` (`normalized_label`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_photo_labels_is_dismissed` ON `ai_photo_labels` (`is_dismissed`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_embeddings` (
                        `media_id` INTEGER NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `dimension` INTEGER NOT NULL,
                        `vector_bytes` BLOB NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`media_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_embeddings_model_id` ON `ai_embeddings` (`model_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_person_groups` (
                        `person_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `cover_media_id` INTEGER,
                        `is_named_by_user` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_person_groups_display_name` ON `ai_person_groups` (`display_name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_faces` (
                        `face_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `media_id` INTEGER NOT NULL,
                        `person_id` INTEGER,
                        `left_norm` REAL NOT NULL,
                        `top_norm` REAL NOT NULL,
                        `right_norm` REAL NOT NULL,
                        `bottom_norm` REAL NOT NULL,
                        `embedding_iv` BLOB NOT NULL,
                        `encrypted_embedding` BLOB NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `quality_score` REAL NOT NULL,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_faces_media_id` ON `ai_faces` (`media_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_faces_person_id` ON `ai_faces` (`person_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_faces_model_id` ON `ai_faces` (`model_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_cleaner_metrics` (
                        `media_id` INTEGER NOT NULL,
                        `sha256_hash` TEXT,
                        `dhash_64` INTEGER,
                        `sharpness_score` REAL NOT NULL,
                        `is_blurry` INTEGER NOT NULL,
                        `is_screenshot` INTEGER NOT NULL,
                        `is_document` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`media_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_cleaner_metrics_sha256_hash` ON `ai_cleaner_metrics` (`sha256_hash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_cleaner_metrics_dhash_64` ON `ai_cleaner_metrics` (`dhash_64`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_cleaner_metrics_is_blurry` ON `ai_cleaner_metrics` (`is_blurry`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_cleaner_metrics_is_screenshot` ON `ai_cleaner_metrics` (`is_screenshot`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_cleaner_metrics_is_document` ON `ai_cleaner_metrics` (`is_document`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_models` (
                        `model_id` TEXT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `version` TEXT NOT NULL,
                        `local_file_name` TEXT,
                        `expected_sha256` TEXT NOT NULL,
                        `actual_sha256` TEXT,
                        `size_bytes` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`model_id`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: GalleryDatabase? = null

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    // Never erase user tags, albums, favorites, AI indexes, or vault metadata on a schema change.
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
