package com.example.security

import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer

/**
 * Coil Fetcher that decrypts `omni-vault://media/<id>` items directly in memory so
 * plaintext private media never touches the disk cache.
 */
class VaultEncryptedImageFetcher(
    private val mediaId: Long,
    private val vaultStorage: PrivateVaultStorage,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val bytes = vaultStorage.decryptToBytes(mediaId) ?: return@withContext null
        val buffer = Buffer().write(bytes)
        SourceResult(
            source = ImageSource(source = buffer, context = options.context),
            mimeType = null,
            dataSource = DataSource.DISK
        )
    }

    class Factory(private val vaultStorage: PrivateVaultStorage) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val mediaId = PrivateVaultStorage.parseMediaId(data) ?: return null
            return VaultEncryptedImageFetcher(mediaId, vaultStorage, options)
        }
    }
}
