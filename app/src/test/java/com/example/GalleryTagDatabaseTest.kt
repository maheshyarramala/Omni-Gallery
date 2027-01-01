package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AlbumEntity
import com.example.data.db.FavoriteEntity
import com.example.data.db.GalleryDatabase
import com.example.data.db.HiddenMediaEntity
import com.example.data.db.PhotoMetadataEntity
import com.example.data.db.RecycleBinEntity
import com.example.data.db.TagEntity
import com.example.data.model.GalleryFilterState
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaTypeFilter
import com.example.data.model.TagChipInfo
import com.example.data.model.TagMatchMode
import com.example.data.repository.GalleryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GalleryTagDatabaseTest {

    private lateinit var db: GalleryDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun makePhoto(id: Long, name: String = "IMG_$id.jpg", bucketId: Long = 1L, bucketName: String = "Camera") =
        PhotoMetadataEntity(
            id = id,
            contentUri = "content://media/external/images/media/$id",
            displayName = name,
            relativePath = "DCIM/$bucketName/",
            bucketId = bucketId,
            bucketName = bucketName,
            mimeType = "image/jpeg",
            isVideo = false,
            width = 4000,
            height = 3000,
            sizeBytes = 2_500_000L,
            dateAdded = 1700000000000L + id,
            dateModified = 1700000000000L + id,
            dateTaken = 1700000000000L + id
        )

    @Test
    fun `create tags, prevent duplicates, assign multiple tags to one image`() = runBlocking {
        val photo = makePhoto(101)
        db.mediaDao().upsert(photo)

        val familyId = db.tagDao().insertTag(TagEntity(name = "Family", normalizedName = "family", colorHex = "#1B6E53"))
        val dupId = db.tagDao().insertTag(TagEntity(name = "FAMILY", normalizedName = "family", colorHex = "#1D5E96"))
        val birthdayId = db.tagDao().insertTag(TagEntity(name = "Birthday", normalizedName = "birthday", colorHex = "#A62D4C"))
        assertTrue(familyId > 0L)
        assertEquals(-1L, dupId) // duplicate prevented by unique normalized_name index

        db.tagDao().assignTagsToMediaBatch(listOf(101L), listOf(familyId, birthdayId))

        val assigned = db.tagDao().getTagIdsForMedia(101L).toSet()
        assertEquals(setOf(familyId, birthdayId), assigned)
    }

    @Test
    fun `bulk assign one tag to 100 images in transaction and verify exact count`() = runBlocking {
        val photos = (1L..100L).map { makePhoto(it) }
        db.mediaDao().upsertAll(photos)

        val travelId = db.tagDao().insertTag(TagEntity(name = "Travel", normalizedName = "travel", colorHex = "#0E7490"))
        db.tagDao().assignTagsToMediaBatch(photos.map { it.id }, listOf(travelId))

        val counts = db.tagDao().observeTagsWithCounts().first()
        val travel = counts.first { it.tagId == travelId }
        assertEquals(100, travel.itemCount)
    }

    @Test
    fun `SQL AND and OR tag searches return exact matching photos`() = runBlocking {
        db.mediaDao().upsertAll(listOf(makePhoto(1), makePhoto(2), makePhoto(3)))
        val familyId = db.tagDao().insertTag(TagEntity(name = "Family", normalizedName = "family", colorHex = "#1B6E53"))
        val birthdayId = db.tagDao().insertTag(TagEntity(name = "Birthday", normalizedName = "birthday", colorHex = "#A62D4C"))

        db.tagDao().assignTagsToMediaBatch(listOf(1L, 2L), listOf(familyId))
        db.tagDao().assignTagsToMediaBatch(listOf(2L, 3L), listOf(birthdayId))

        val andMatches = db.tagDao().findMediaMatchingAllTags(listOf(familyId, birthdayId), 2)
        assertEquals(listOf(2L), andMatches.map { it.id })

        val orMatches = db.tagDao().findMediaMatchingAnyTag(listOf(familyId, birthdayId))
        assertEquals(setOf(1L, 2L, 3L), orMatches.map { it.id }.toSet())
    }

    @Test
    fun `rename tag preserves all image associations`() = runBlocking {
        db.mediaDao().upsertAll(listOf(makePhoto(10), makePhoto(11)))
        val tagId = db.tagDao().insertTag(TagEntity(name = "Work", normalizedName = "work", colorHex = "#1D5E96"))
        db.tagDao().assignTagsToMediaBatch(listOf(10L, 11L), listOf(tagId))

        db.tagDao().updateTagDetails(tagId, "Business", "business", "#1D5E96", "Receipts and invoices")

        val updated = db.tagDao().observeTagsWithCounts().first().first { it.tagId == tagId }
        assertEquals("Business", updated.name)
        assertEquals(2, updated.itemCount)
    }

    @Test
    fun `rename photo preserves all assigned tags via stable mediaId`() = runBlocking {
        db.mediaDao().upsert(makePhoto(55, "DSC_0055.jpg"))
        val tagId = db.tagDao().insertTag(TagEntity(name = "Documents", normalizedName = "documents", colorHex = "#9C5B12"))
        db.tagDao().assignTagsToMediaBatch(listOf(55L), listOf(tagId))

        db.mediaDao().renameMedia(55L, "Passport_Scan.jpg")

        val renamed = db.mediaDao().getMediaById(55L)!!
        assertEquals("Passport_Scan.jpg", renamed.displayName)
        assertEquals(listOf(tagId), db.tagDao().getTagIdsForMedia(55L))
    }

    @Test
    fun `recycle bin soft delete hides item from counts and restore recovers it`() = runBlocking {
        val p = makePhoto(77)
        db.mediaDao().upsert(p)
        val tagId = db.tagDao().insertTag(TagEntity(name = "Receipts", normalizedName = "receipts", colorHex = "#4D7C0F"))
        db.tagDao().assignTagsToMediaBatch(listOf(77L), listOf(tagId))

        db.mediaDao().insertRecycleBinItems(
            listOf(
                RecycleBinEntity(
                    mediaId = p.id,
                    originalUri = p.contentUri,
                    originalBucketId = p.bucketId,
                    originalRelativePath = p.relativePath,
                    displayName = p.displayName,
                    mimeType = p.mimeType,
                    isVideo = false,
                    sizeBytes = p.sizeBytes
                )
            )
        )
        assertEquals(0, db.tagDao().observeTagsWithCounts().first().first { it.tagId == tagId }.itemCount)
        assertEquals(0, db.tagDao().findMediaMatchingAnyTag(listOf(tagId)).size)

        db.mediaDao().deleteRecycleBinItems(listOf(77L))
        assertEquals(1, db.tagDao().observeTagsWithCounts().first().first { it.tagId == tagId }.itemCount)
    }

    @Test
    fun `favorites, hidden folders, and private vault work accurately`() = runBlocking {
        db.mediaDao().upsertAll(listOf(makePhoto(1, bucketId = 10), makePhoto(2, bucketId = 20)))
        db.albumDao().upsertAlbum(AlbumEntity(bucketId = 20, name = "SecretFolder", relativePath = "Pictures/Secret/", isHidden = true))
        db.mediaDao().insertFavorite(FavoriteEntity(1L))
        db.mediaDao().insertHiddenMedia(
            listOf(
                HiddenMediaEntity(
                    mediaId = 2L,
                    reason = HiddenMediaEntity.REASON_PRIVATE,
                    encryptedPath = "vault_2.enc",
                    originalUri = "content://media/external/images/media/2"
                )
            )
        )

        assertTrue(db.mediaDao().isFavorite(1L))
        assertFalse(db.mediaDao().isFavorite(2L))
        assertEquals(listOf(2L), db.mediaDao().observeHiddenMediaIdsByReason(HiddenMediaEntity.REASON_PRIVATE).first())
        // Rescan pruning and upsert queries must protect rows backed by Private Vault storage.
        assertEquals(listOf(1L), db.mediaDao().getAllDeviceMediaIds())
        assertEquals(listOf(2L), db.mediaDao().getAllHiddenMediaIds())
        val hiddenEntry = db.mediaDao().getHiddenMediaById(2L)!!
        assertEquals("vault_2.enc", hiddenEntry.encryptedPath)
        assertEquals("content://media/external/images/media/2", hiddenEntry.originalUri)
        assertTrue(db.albumDao().getAlbumById(20L)!!.isHidden)
    }

    @Test
    fun `remapRestoredVaultEntity moves tags and favorites to new MediaStore ID without duplicates`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = GalleryRepository(context, db, com.example.data.prefs.SettingsDataStore(context))

        val oldPhoto = makePhoto(10L, "secret.jpg").copy(contentUri = "omni-vault://media/10")
        db.mediaDao().upsert(oldPhoto)
        val tagId = db.tagDao().insertTag(TagEntity(name = "PrivateDocs", normalizedName = "privatedocs", colorHex = "#1B6E53"))
        db.tagDao().assignTagsToMediaBatch(listOf(10L), listOf(tagId))
        db.mediaDao().insertFavorite(FavoriteEntity(10L))
        db.mediaDao().insertHiddenMedia(
            listOf(
                HiddenMediaEntity(
                    mediaId = 10L,
                    reason = HiddenMediaEntity.REASON_PRIVATE,
                    encryptedPath = "vault_10.enc",
                    originalUri = "content://media/external/images/media/10"
                )
            )
        )

        val restored = oldPhoto.copy(
            id = 99L,
            contentUri = "content://media/external/images/media/99"
        )
        repo.remapRestoredVaultEntity(oldId = 10L, restoredEntity = restored)

        assertEquals(null, db.mediaDao().getMediaById(10L))
        assertEquals("content://media/external/images/media/99", db.mediaDao().getMediaById(99L)?.contentUri)
        assertEquals(listOf(tagId), db.tagDao().getTagIdsForMedia(99L))
        assertTrue(db.tagDao().getTagIdsForMedia(10L).isEmpty())
        assertTrue(db.mediaDao().isFavorite(99L))
        assertFalse(db.mediaDao().isFavorite(10L))
        assertTrue(db.mediaDao().getAllHiddenMediaIds().isEmpty())
        assertEquals(listOf(99L), db.mediaDao().observeAllMedia().first().map { it.id })
    }

    @Test
    fun `combined filter engine supports multi-token tag text search with AND and OR`() {
        val tFamily = TagChipInfo(1, "Family", "#1B6E53")
        val tBirthday = TagChipInfo(2, "Birthday", "#A62D4C")
        val tWork = TagChipInfo(3, "Business", "#1D5E96")

        val items = listOf(
            MediaItemUi(makePhoto(1, "party_2026.jpg"), isFavorite = true, isPrivate = false, tags = listOf(tFamily, tBirthday)),
            MediaItemUi(makePhoto(2, "dinner.jpg"), isFavorite = false, isPrivate = false, tags = listOf(tFamily)),
            MediaItemUi(makePhoto(3, "invoice.jpg"), isFavorite = false, isPrivate = false, tags = listOf(tWork))
        )
        val tags = listOf(
            com.example.data.db.TagWithCount(1, "Family", "family", "#1B6E53", "", 0, 0, 2),
            com.example.data.db.TagWithCount(2, "Birthday", "birthday", "#A62D4C", "", 0, 0, 1),
            com.example.data.db.TagWithCount(3, "Business", "business", "#1D5E96", "", 0, 0, 1)
        )

        val andResult = GalleryRepository.applyFilters(
            items = items,
            filter = GalleryFilterState(searchQuery = "Family Birthday", tagMatchMode = TagMatchMode.AND),
            allTags = tags,
            hiddenAlbumIds = emptySet(),
            excludedAlbumIds = emptySet(),
            showHiddenFolders = false
        )
        assertEquals(listOf(1L), andResult.map { it.id })

        val orResult = GalleryRepository.applyFilters(
            items = items,
            filter = GalleryFilterState(searchQuery = "Birthday Business", tagMatchMode = TagMatchMode.OR),
            allTags = tags,
            hiddenAlbumIds = emptySet(),
            excludedAlbumIds = emptySet(),
            showHiddenFolders = false
        )
        assertEquals(setOf(1L, 3L), orResult.map { it.id }.toSet())

        val favPhotoResult = GalleryRepository.applyFilters(
            items = items,
            filter = GalleryFilterState(favoritesOnly = true, mediaType = MediaTypeFilter.PHOTOS),
            allTags = tags,
            hiddenAlbumIds = emptySet(),
            excludedAlbumIds = emptySet(),
            showHiddenFolders = false
        )
        assertEquals(listOf(1L), favPhotoResult.map { it.id })
    }
}
