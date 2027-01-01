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
        UserPreferencesEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class GalleryDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun tagDao(): TagDao
    abstract fun albumDao(): AlbumDao
    abstract fun preferenceDao(): PreferenceDao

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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_detected_objects` (
                        `object_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `media_id` INTEGER NOT NULL,
                        `label` TEXT NOT NULL,
                        `normalized_label` TEXT NOT NULL,
                        `confidence` REAL NOT NULL,
                        `left_norm` REAL NOT NULL,
                        `top_norm` REAL NOT NULL,
                        `right_norm` REAL NOT NULL,
                        `bottom_norm` REAL NOT NULL,
                        `source` TEXT NOT NULL,
                        `model_id` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_detected_objects_media_id` ON `ai_detected_objects` (`media_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_detected_objects_normalized_label` ON `ai_detected_objects` (`normalized_label`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_detected_objects_source` ON `ai_detected_objects` (`source`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_protected_folders` (
                        `bucket_id` INTEGER PRIMARY KEY NOT NULL,
                        `folder_name` TEXT NOT NULL,
                        `exclude_from_indexing` INTEGER NOT NULL,
                        `added_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL("ALTER TABLE `ai_index_state` ADD COLUMN `objects_version` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `ai_index_state` ADD COLUMN `ocr_model_id` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ai_index_state` ADD COLUMN `embedding_model_id` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ai_index_state` ADD COLUMN `faces_model_id` TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE `ai_ocr_text` ADD COLUMN `detected_scripts` TEXT NOT NULL DEFAULT 'en'")
                db.execSQL("ALTER TABLE `ai_ocr_text` ADD COLUMN `model_id` TEXT NOT NULL DEFAULT 'mlkit_latin_v1'")

                db.execSQL("ALTER TABLE `ai_cleaner_metrics` ADD COLUMN `quality_score` REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `ai_cleaner_metrics` ADD COLUMN `explanation` TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE `ai_models` ADD COLUMN `inference_validated` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `ai_models` ADD COLUMN `input_shape_info` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ai_models` ADD COLUMN `output_shape_info` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `ai_models` ADD COLUMN `aux_file_name` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `ai_index_state`")
                db.execSQL("DROP TABLE IF EXISTS `ai_ocr_text`")
                db.execSQL("DROP TABLE IF EXISTS `ai_photo_labels`")
                db.execSQL("DROP TABLE IF EXISTS `ai_detected_objects`")
                db.execSQL("DROP TABLE IF EXISTS `ai_embeddings`")
                db.execSQL("DROP TABLE IF EXISTS `ai_person_groups`")
                db.execSQL("DROP TABLE IF EXISTS `ai_faces`")
                db.execSQL("DROP TABLE IF EXISTS `ai_cleaner_metrics`")
                db.execSQL("DROP TABLE IF EXISTS `ai_protected_folders`")
                db.execSQL("DROP TABLE IF EXISTS `ai_models`")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    // Never erase user tags, albums, favorites, or vault metadata on a schema change.
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
