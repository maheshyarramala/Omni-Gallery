package com.example.data.model

import com.example.data.db.AlbumWithStats
import com.example.data.db.PhotoMetadataEntity
import com.example.data.db.TagWithCount
import com.example.data.prefs.MediaSortOrder

enum class TagMatchMode { AND, OR }
enum class MediaTypeFilter { ALL, PHOTOS, VIDEOS }
enum class DateRangeFilter(val label: String) {
    ALL("Any Date"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 Days"),
    LAST_30_DAYS("Last 30 Days"),
    THIS_YEAR("This Year")
}

data class MediaItemUi(
    val entity: PhotoMetadataEntity,
    val isFavorite: Boolean,
    val isPrivate: Boolean,
    val tags: List<TagChipInfo>
) {
    val id: Long get() = entity.id
    val contentUri: String get() = entity.contentUri
    val displayName: String get() = entity.displayName
    val isVideo: Boolean get() = entity.isVideo
    val bucketId: Long get() = entity.bucketId
    val bucketName: String get() = entity.bucketName
    val dateTaken: Long get() = entity.dateTaken
    val dateModified: Long get() = entity.dateModified
    val durationMs: Long get() = entity.durationMs
    val sizeBytes: Long get() = entity.sizeBytes
    val mimeType: String get() = entity.mimeType
    val isVaultEncrypted: Boolean get() = com.example.security.PrivateVaultStorage.isVaultUri(entity.contentUri)
}

data class TagChipInfo(
    val tagId: Long,
    val name: String,
    val colorHex: String
)

data class GalleryFilterState(
    val selectedTagIds: Set<Long> = emptySet(),
    val tagMatchMode: TagMatchMode = TagMatchMode.AND,
    val selectedAlbumId: Long? = null,
    val mediaType: MediaTypeFilter = MediaTypeFilter.ALL,
    val favoritesOnly: Boolean = false,
    val dateRange: DateRangeFilter = DateRangeFilter.ALL,
    val searchQuery: String = ""
) {
    val isActive: Boolean
        get() = selectedTagIds.isNotEmpty() ||
            selectedAlbumId != null ||
            mediaType != MediaTypeFilter.ALL ||
            favoritesOnly ||
            dateRange != DateRangeFilter.ALL ||
            searchQuery.isNotBlank()

    val activeCount: Int
        get() = (if (selectedTagIds.isNotEmpty()) 1 else 0) +
            (if (selectedAlbumId != null) 1 else 0) +
            (if (mediaType != MediaTypeFilter.ALL) 1 else 0) +
            (if (favoritesOnly) 1 else 0) +
            (if (dateRange != DateRangeFilter.ALL) 1 else 0)
}

enum class TagSortOrder(val label: String) {
    ALPHABETICAL("A–Z"),
    COUNT_DESC("Most Used"),
    RECENT("Recently Used")
}

object TagPalette {
    val Colors = listOf(
        "#1B6E53", // Emerald
        "#1D5E96", // Ocean
        "#9C5B12", // Amber
        "#A62D4C", // Crimson
        "#6B3FA0", // Plum
        "#0E7490", // Teal
        "#B45309", // Terracotta
        "#4338CA", // Indigo
        "#4D7C0F", // Olive
        "#BE123C", // Rose
        "#334155", // Slate
        "#7C2D12"  // Espresso
    )
}

data class DateGroup(
    val header: String,
    val items: List<MediaItemUi>
)

data class SearchSnapshot(
    val results: List<MediaItemUi>,
    val matchingTags: List<TagWithCount>
)

data class AlbumDetailState(
    val album: AlbumWithStats?,
    val items: List<MediaItemUi>
)

fun sortMediaItems(items: List<MediaItemUi>, order: MediaSortOrder): List<MediaItemUi> = when (order) {
    MediaSortOrder.NEWEST -> items.sortedByDescending { it.dateTaken }
    MediaSortOrder.OLDEST -> items.sortedBy { it.dateTaken }
    MediaSortOrder.NAME_ASC -> items.sortedBy { it.displayName.lowercase() }
    MediaSortOrder.NAME_DESC -> items.sortedByDescending { it.displayName.lowercase() }
    MediaSortOrder.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
}
