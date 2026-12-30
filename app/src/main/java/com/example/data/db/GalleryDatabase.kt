package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    version = 1,
    exportSchema = false
)
abstract class GalleryDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun tagDao(): TagDao
    abstract fun albumDao(): AlbumDao
    abstract fun preferenceDao(): PreferenceDao

    companion object {
        const val DB_NAME = "tagvault_gallery.db"

        @Volatile
        private var INSTANCE: GalleryDatabase? = null

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    DB_NAME
                )
                    // Never erase user tags, albums, favorites, or vault metadata on a schema change.
                    // Add an explicit Room Migration before increasing the database version.
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
