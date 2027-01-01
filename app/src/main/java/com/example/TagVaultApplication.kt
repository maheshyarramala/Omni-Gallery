package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.db.GalleryDatabase
import com.example.data.prefs.SettingsDataStore
import com.example.data.repository.GalleryRepository
import com.example.security.PrivateVaultStorage
import com.example.security.VaultEncryptedImageFetcher

class TagVaultApplication : Application(), ImageLoaderFactory {

    lateinit var database: GalleryDatabase
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var vaultStorage: PrivateVaultStorage
        private set
    lateinit var repository: GalleryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = GalleryDatabase.getInstance(this)
        settingsDataStore = SettingsDataStore(this)
        vaultStorage = PrivateVaultStorage(this)
        vaultStorage.clearStreamCache()
        repository = GalleryRepository(this, database, settingsDataStore, vaultStorage)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VaultEncryptedImageFetcher.Factory(vaultStorage))
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_thumb_cache"))
                    .maxSizeBytes(350L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }
}
