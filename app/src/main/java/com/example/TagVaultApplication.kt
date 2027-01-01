package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ai.AiCoordinator
import com.example.ai.AiModelManager
import com.example.ai.FaceEmbeddingCipher
import com.example.ai.OnnxInferenceEngine
import com.example.data.db.GalleryDatabase
import com.example.data.prefs.AiSettingsDataStore
import com.example.data.prefs.SettingsDataStore
import com.example.data.repository.GalleryRepository
import com.example.security.PrivateVaultStorage
import com.example.security.VaultEncryptedImageFetcher

class TagVaultApplication : Application(), ImageLoaderFactory {

    lateinit var database: GalleryDatabase
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var aiSettingsDataStore: AiSettingsDataStore
        private set
    lateinit var vaultStorage: PrivateVaultStorage
        private set
    lateinit var repository: GalleryRepository
        private set
    lateinit var aiModelManager: AiModelManager
        private set
    lateinit var faceEmbeddingCipher: FaceEmbeddingCipher
        private set
    lateinit var onnxEngine: OnnxInferenceEngine
        private set
    lateinit var aiCoordinator: AiCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        database = GalleryDatabase.getInstance(this)
        settingsDataStore = SettingsDataStore(this)
        aiSettingsDataStore = AiSettingsDataStore(this)
        vaultStorage = PrivateVaultStorage(this)
        vaultStorage.clearStreamCache()
        repository = GalleryRepository(this, database, settingsDataStore, vaultStorage)
        aiModelManager = AiModelManager(this, database.aiDao())
        faceEmbeddingCipher = FaceEmbeddingCipher()
        onnxEngine = OnnxInferenceEngine()
        aiCoordinator = AiCoordinator(
            context = this,
            repository = repository,
            aiDao = database.aiDao(),
            aiSettingsDataStore = aiSettingsDataStore,
            faceCipher = faceEmbeddingCipher,
            modelManager = aiModelManager,
            onnxEngine = onnxEngine
        )
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VaultEncryptedImageFetcher.Factory(vaultStorage))
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_thumb_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
