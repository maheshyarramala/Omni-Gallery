package com.example.ui

import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.TagVaultApplication
import com.example.data.db.AlbumEntity
import com.example.data.db.AlbumWithStats
import com.example.data.db.PhotoMetadataEntity
import com.example.data.db.RecycleBinEntity
import com.example.data.db.TagEntity
import com.example.data.db.TagWithCount
import com.example.data.media.MediaAccessLevel
import com.example.data.model.DateGroup
import com.example.data.model.GalleryFilterState
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaTypeFilter
import com.example.data.model.TagMatchMode
import com.example.data.model.TagPalette
import com.example.data.model.TagSortOrder
import com.example.data.model.sortMediaItems
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.GallerySettings
import com.example.data.prefs.LockMethod
import com.example.data.prefs.MediaSortOrder
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ThumbnailSize
import com.example.data.prefs.VideoPlaybackStore
import com.example.data.repository.GalleryRepository
import com.example.security.AppLockManager
import com.example.ui.player.BackgroundAudioController
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TagVaultApplication
    val repository: GalleryRepository = app.repository
    private val prefs = repository.settingsDataStore
    val playbackStore = VideoPlaybackStore(application)
    private var lastSyncCheckElapsedMs = 0L

    private val _mediaAccess = MutableStateFlow(repository.checkMediaAccess())
    val mediaAccess: StateFlow<MediaAccessLevel> = _mediaAccess.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    private val isSyncInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isAppUnlocked = MutableStateFlow(false)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _galleryFilter = MutableStateFlow(GalleryFilterState())
    val galleryFilter: StateFlow<GalleryFilterState> = _galleryFilter.asStateFlow()

    private val _searchFilter = MutableStateFlow(GalleryFilterState())
    val searchFilter: StateFlow<GalleryFilterState> = _searchFilter.asStateFlow()

    private val _tagSortOrder = MutableStateFlow(TagSortOrder.COUNT_DESC)
    val tagSortOrder: StateFlow<TagSortOrder> = _tagSortOrder.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private val _pendingDeleteSender = MutableSharedFlow<IntentSender>(extraBufferCapacity = 2)
    val pendingDeleteSender: SharedFlow<IntentSender> = _pendingDeleteSender.asSharedFlow()

    sealed interface PendingDeleteAction {
        data object VaultOriginal : PendingDeleteAction
        data class MoveOriginal(val mediaIds: List<Long>) : PendingDeleteAction
        data class PermanentDelete(val mediaIds: List<Long>, val removeFromBin: Boolean) : PendingDeleteAction
    }

    @Volatile private var activePendingDeleteAction: PendingDeleteAction? = null
    @Volatile private var suppressNextBackgroundLock = false

    val settings: StateFlow<GallerySettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        GallerySettings()
    )

    val allEnrichedMedia: StateFlow<List<MediaItemUi>> = repository.allEnrichedMedia.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val allAlbumsRaw: StateFlow<List<AlbumEntity>> = repository.allAlbums.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val tagsWithCounts: StateFlow<List<TagWithCount>> = repository.tagsWithCounts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val sortedTags: StateFlow<List<TagWithCount>> = combine(
        tagsWithCounts,
        tagSortOrder
    ) { tags, order ->
        when (order) {
            TagSortOrder.ALPHABETICAL -> tags.sortedBy { it.name.lowercase(Locale.ROOT) }
            TagSortOrder.COUNT_DESC -> tags.sortedWith(
                compareByDescending<TagWithCount> { it.itemCount }.thenBy { it.name.lowercase(Locale.ROOT) }
            )
            TagSortOrder.RECENT -> tags.sortedByDescending { it.lastUsedAt }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTags: StateFlow<List<TagEntity>> = repository.recentTags.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val recycleBinItems: StateFlow<List<RecycleBinEntity>> = repository.recycleBinItems.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val albumsWithStats: StateFlow<List<AlbumWithStats>> = combine(
        repository.albumsWithStats,
        settings
    ) { albums, s ->
        albums.filter { album ->
            !album.isExcluded && (s.showHiddenFolders || !album.isHidden)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAlbumsIncludingHidden: StateFlow<List<AlbumWithStats>> = repository.albumsWithStats.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val mainGalleryItems: StateFlow<List<MediaItemUi>> = combine(
        allEnrichedMedia,
        galleryFilter,
        tagsWithCounts,
        allAlbumsRaw,
        settings
    ) { items, filter, tags, albums, s ->
        val hiddenIds = albums.filter { it.isHidden }.mapTo(HashSet()) { it.bucketId }
        val excludedIds = albums.filter { it.isExcluded }.mapTo(HashSet()) { it.bucketId }
        val baseFilter = if (!s.showVideosInMainGrid && filter.mediaType == MediaTypeFilter.ALL) {
            filter.copy(mediaType = MediaTypeFilter.PHOTOS)
        } else {
            filter
        }
        val filtered = GalleryRepository.applyFilters(
            items = items,
            filter = baseFilter,
            allTags = tags,
            hiddenAlbumIds = hiddenIds,
            excludedAlbumIds = excludedIds,
            showHiddenFolders = s.showHiddenFolders
        )
        sortMediaItems(filtered, s.sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mainGalleryGrouped: StateFlow<List<DateGroup>> = combine(
        mainGalleryItems,
        settings
    ) { items, s ->
        if (s.groupByDate) groupItemsByDate(items) else emptyList()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videoItems: StateFlow<List<MediaItemUi>> = combine(
        allEnrichedMedia,
        allAlbumsRaw,
        settings
    ) { items, albums, s ->
        val hiddenIds = albums.filter { it.isHidden }.mapTo(HashSet()) { it.bucketId }
        val excludedIds = albums.filter { it.isExcluded }.mapTo(HashSet()) { it.bucketId }
        val videos = items.filter {
            it.isVideo && !it.isPrivate &&
                it.bucketId !in excludedIds &&
                (s.showHiddenFolders || it.bucketId !in hiddenIds)
        }
        sortMediaItems(videos, s.sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteItems: StateFlow<List<MediaItemUi>> = combine(
        allEnrichedMedia,
        settings
    ) { items, s ->
        sortMediaItems(items.filter { it.isFavorite && !it.isPrivate }, s.sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val privateVaultItems: StateFlow<List<MediaItemUi>> = combine(
        allEnrichedMedia,
        settings
    ) { items, s ->
        sortMediaItems(items.filter { it.isPrivate }, s.sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchResults: StateFlow<List<MediaItemUi>> = combine(
        allEnrichedMedia,
        searchFilter,
        tagsWithCounts,
        allAlbumsRaw,
        settings
    ) { items, filter, tags, albums, s ->
        val hiddenIds = albums.filter { it.isHidden }.mapTo(HashSet()) { it.bucketId }
        val excludedIds = albums.filter { it.isExcluded }.mapTo(HashSet()) { it.bucketId }
        val filtered = GalleryRepository.applyFilters(
            items = items,
            filter = filter,
            allTags = tags,
            hiddenAlbumIds = hiddenIds,
            excludedAlbumIds = excludedIds,
            showHiddenFolders = s.showHiddenFolders
        )
        sortMediaItems(filtered, s.sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshMediaAccessAndScan()
    }

    fun refreshMediaAccessAndScan() {
        val previousAccess = _mediaAccess.value
        val access = repository.checkMediaAccess()
        _mediaAccess.value = access

        if (access == MediaAccessLevel.NONE) {
            return
        }

        // Only show a loading bar on the very first empty-database index or when permission scope changes.
        // On normal opens and resumes, silently check in the background and only sync if media changed.
        if (access != previousAccess) {
            rescanMedia(showIndicator = true)
        } else {
            syncMediaIfChanged(showIndicatorIfEmpty = true)
        }
    }

    fun syncMediaIfChanged(showIndicatorIfEmpty: Boolean = false, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && lastSyncCheckElapsedMs > 0L && now - lastSyncCheckElapsedMs < 3_000L) {
            return
        }
        if (!isSyncInProgress.compareAndSet(false, true)) return
        lastSyncCheckElapsedMs = now
        viewModelScope.launch {
            var showedSpinner = false
            try {
                if (showIndicatorIfEmpty && repository.getDeviceMediaCount() == 0) {
                    _isScanning.value = true
                    showedSpinner = true
                }
                repository.syncMediaIfChanged()
            } catch (_: Throwable) {
                // Silent background check failures should not disturb cached browsing.
            } finally {
                if (showedSpinner) _isScanning.value = false
                isSyncInProgress.set(false)
            }
        }
    }

    fun rescanMedia(showIndicator: Boolean = true) {
        if (!isSyncInProgress.compareAndSet(false, true)) return
        viewModelScope.launch {
            if (showIndicator) _isScanning.value = true
            try {
                repository.rescanMedia()
            } catch (err: Throwable) {
                _snackbar.emit("Scan error: ${err.message ?: "Unknown"}")
            } finally {
                if (showIndicator) _isScanning.value = false
                isSyncInProgress.set(false)
            }
        }
    }

    fun importPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = repository.importPickedUris(uris)
            _snackbar.emit("Added $count selected item${if (count == 1) "" else "s"}")
        }
    }

    fun getMediaItemById(id: Long): MediaItemUi? = allEnrichedMedia.value.find { it.id == id }

    fun getItemsForAlbum(bucketId: Long): List<MediaItemUi> {
        val items = allEnrichedMedia.value.filter { it.bucketId == bucketId && !it.isPrivate }
        return sortMediaItems(items, settings.value.sortOrder)
    }

    fun getItemsForTag(tagId: Long): List<MediaItemUi> {
        val items = allEnrichedMedia.value.filter { !it.isPrivate && it.tags.any { t -> t.tagId == tagId } }
        return sortMediaItems(items, settings.value.sortOrder)
    }

    // ---- Selection ----
    fun toggleSelection(mediaId: Long) {
        _selectedIds.update { current ->
            if (mediaId in current) current - mediaId else current + mediaId
        }
    }

    fun selectAll(ids: Collection<Long>) {
        _selectedIds.value = ids.toSet()
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun getSelectedEntities(): List<PhotoMetadataEntity> {
        val ids = _selectedIds.value
        return allEnrichedMedia.value.filter { it.id in ids }.map { it.entity }
    }

    // ---- Filters & Search ----
    fun updateGalleryFilter(transform: (GalleryFilterState) -> GalleryFilterState) {
        _galleryFilter.update(transform)
    }

    fun toggleGalleryTagFilter(tagId: Long) {
        _galleryFilter.update { f ->
            val updated = if (tagId in f.selectedTagIds) f.selectedTagIds - tagId else f.selectedTagIds + tagId
            f.copy(selectedTagIds = updated)
        }
    }

    fun clearGalleryFilters() {
        _galleryFilter.value = GalleryFilterState()
    }

    fun updateSearchFilter(transform: (GalleryFilterState) -> GalleryFilterState) {
        _searchFilter.update(transform)
    }

    fun toggleSearchTag(tagId: Long) {
        _searchFilter.update { f ->
            val updated = if (tagId in f.selectedTagIds) f.selectedTagIds - tagId else f.selectedTagIds + tagId
            f.copy(selectedTagIds = updated)
        }
    }

    fun setTagMatchMode(mode: TagMatchMode, forSearch: Boolean) {
        if (forSearch) {
            _searchFilter.update { it.copy(tagMatchMode = mode) }
        } else {
            _galleryFilter.update { it.copy(tagMatchMode = mode) }
        }
    }

    fun setTagSortOrder(order: TagSortOrder) {
        _tagSortOrder.value = order
    }

    // ---- Smart Tags Actions ----
    fun createTag(name: String, colorHex: String = TagPalette.Colors.first(), description: String = "", onCreated: (TagEntity) -> Unit = {}) {
        viewModelScope.launch {
            repository.createOrGetTag(name, colorHex, description)
                .onSuccess { tag ->
                    _snackbar.emit("Tag \"${tag.name}\" ready")
                    onCreated(tag)
                }
                .onFailure { err ->
                    _snackbar.emit(err.message ?: "Could not create tag")
                }
        }
    }

    fun updateTag(tagId: Long, newName: String, colorHex: String, description: String) {
        viewModelScope.launch {
            repository.updateTag(tagId, newName, colorHex, description)
                .onSuccess { _snackbar.emit("Updated tag \"$newName\"") }
                .onFailure { _snackbar.emit(it.message ?: "Could not update tag") }
        }
    }

    fun deleteTag(tagId: Long, name: String) {
        viewModelScope.launch {
            repository.deleteTag(tagId)
            _galleryFilter.update { it.copy(selectedTagIds = it.selectedTagIds - tagId) }
            _searchFilter.update { it.copy(selectedTagIds = it.selectedTagIds - tagId) }
            _snackbar.emit("Deleted tag \"$name\"")
        }
    }

    fun applyTagsToSingleMedia(mediaId: Long, tagIds: Set<Long>) {
        viewModelScope.launch {
            repository.setTagsForMedia(mediaId, tagIds)
            _snackbar.emit("Tags updated")
        }
    }

    fun assignTagsToBatch(mediaIds: List<Long>, tagIds: List<Long>) {
        if (mediaIds.isEmpty() || tagIds.isEmpty()) return
        viewModelScope.launch {
            repository.assignTagsToMedia(mediaIds, tagIds)
            _snackbar.emit("Tagged ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"}")
        }
    }

    fun removeTagsFromBatch(mediaIds: List<Long>, tagIds: List<Long>) {
        if (mediaIds.isEmpty() || tagIds.isEmpty()) return
        viewModelScope.launch {
            repository.removeTagsFromMedia(mediaIds, tagIds)
            _snackbar.emit("Removed tags from ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"}")
        }
    }

    // ---- Media Actions ----
    fun toggleFavorite(mediaId: Long) {
        viewModelScope.launch { repository.toggleFavorite(mediaId) }
    }

    fun setFavoriteBatch(mediaIds: List<Long>, favorite: Boolean) {
        viewModelScope.launch {
            repository.setFavoriteBatch(mediaIds, favorite)
            _snackbar.emit(if (favorite) "Added to favorites" else "Removed from favorites")
            clearSelection()
        }
    }

    fun renameMedia(media: PhotoMetadataEntity, newName: String) {
        viewModelScope.launch {
            repository.renameMedia(media, newName)
                .onSuccess { _snackbar.emit("Renamed to $it") }
                .onFailure { _snackbar.emit(it.message ?: "Rename failed (permission required)") }
        }
    }

    fun moveOrCopyMedia(items: List<PhotoMetadataEntity>, album: AlbumEntity, isCopy: Boolean) {
        viewModelScope.launch {
            repository.moveOrCopyMedia(items, album, isCopy)
                .onSuccess { result ->
                    if (!isCopy && result.deleteOriginalSender != null && result.pendingDeleteIds.isNotEmpty()) {
                        activePendingDeleteAction = PendingDeleteAction.MoveOriginal(result.pendingDeleteIds)
                        _snackbar.emit("Copied to ${album.name} — confirm removing original")
                        _pendingDeleteSender.emit(result.deleteOriginalSender)
                    } else {
                        val verb = if (isCopy) "Copied" else "Moved"
                        _snackbar.emit("$verb ${result.processedCount} item${if (result.processedCount == 1) "" else "s"} to ${album.name}")
                    }
                    clearSelection()
                }
                .onFailure { _snackbar.emit(it.message ?: "Operation failed") }
        }
    }

    fun deleteMedia(items: List<PhotoMetadataEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            if (settings.value.recycleBinEnabled) {
                repository.moveToRecycleBin(items)
                playbackStore.removeResumePositions(items.map { it.id })
                _snackbar.emit("Moved ${items.size} item${if (items.size == 1) "" else "s"} to Recycle Bin")
            } else {
                val result = repository.permanentlyDeleteMediaDirectly(items)
                if (result.deleteOriginalSender != null && result.pendingDeleteIds.isNotEmpty()) {
                    activePendingDeleteAction = PendingDeleteAction.PermanentDelete(
                        mediaIds = result.pendingDeleteIds,
                        removeFromBin = false
                    )
                    _pendingDeleteSender.emit(result.deleteOriginalSender)
                } else {
                    playbackStore.removeResumePositions(items.map { it.id })
                    _snackbar.emit("Deleted ${result.deletedCount} item${if (result.deletedCount == 1) "" else "s"}")
                }
            }
            clearSelection()
        }
    }

    fun restoreFromRecycleBin(mediaIds: List<Long>) {
        viewModelScope.launch {
            repository.restoreFromRecycleBin(mediaIds)
            _snackbar.emit("Restored ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"}")
        }
    }

    fun permanentlyDeleteRecycled(items: List<RecycleBinEntity>) {
        viewModelScope.launch {
            val result = repository.permanentlyDelete(items)
            if (result.deleteOriginalSender != null && result.pendingDeleteIds.isNotEmpty()) {
                activePendingDeleteAction = PendingDeleteAction.PermanentDelete(
                    mediaIds = result.pendingDeleteIds,
                    removeFromBin = true
                )
                _pendingDeleteSender.emit(result.deleteOriginalSender)
            } else {
                _snackbar.emit("Permanently deleted ${result.deletedCount} item${if (result.deletedCount == 1) "" else "s"}")
            }
        }
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            val all = recycleBinItems.value
            val result = repository.emptyRecycleBin(all)
            if (result.deleteOriginalSender != null && result.pendingDeleteIds.isNotEmpty()) {
                activePendingDeleteAction = PendingDeleteAction.PermanentDelete(
                    mediaIds = result.pendingDeleteIds,
                    removeFromBin = true
                )
                _pendingDeleteSender.emit(result.deleteOriginalSender)
            } else {
                _snackbar.emit("Recycle bin emptied")
            }
        }
    }

    fun onDeleteConsentResult(approved: Boolean) {
        val action = activePendingDeleteAction ?: PendingDeleteAction.VaultOriginal
        activePendingDeleteAction = null
        viewModelScope.launch {
            when (action) {
                PendingDeleteAction.VaultOriginal -> {
                    _snackbar.emit(
                        if (approved) "Original removed from public gallery"
                        else "Encrypted copy saved; original kept in gallery"
                    )
                }
                is PendingDeleteAction.MoveOriginal -> {
                    if (approved) {
                        repository.finalizePendingDelete(action.mediaIds, removeFromBin = true)
                        _snackbar.emit("Moved ${action.mediaIds.size} item${if (action.mediaIds.size == 1) "" else "s"}")
                    } else {
                        _snackbar.emit("Copy saved; original kept in gallery")
                    }
                }
                is PendingDeleteAction.PermanentDelete -> {
                    if (approved) {
                        repository.finalizePendingDelete(action.mediaIds, removeFromBin = action.removeFromBin)
                        playbackStore.removeResumePositions(action.mediaIds)
                        _snackbar.emit("Permanently deleted ${action.mediaIds.size} item${if (action.mediaIds.size == 1) "" else "s"}")
                    } else {
                        _snackbar.emit("Delete canceled — original kept")
                    }
                }
            }
        }
    }

    fun setMediaPrivate(mediaIds: List<Long>, isPrivate: Boolean) {
        viewModelScope.launch {
            val result = repository.setMediaPrivate(mediaIds, isPrivate)
            val msg = when {
                isPrivate && result.failedCount > 0 ->
                    "Encrypted ${result.processedCount} item(s); ${result.failedCount} failed"
                isPrivate && result.deleteOriginalSender != null ->
                    "Encrypted in Private Vault — confirm removing original"
                isPrivate ->
                    "Encrypted & moved ${result.processedCount} item(s) to Private Vault"
                result.failedCount > 0 ->
                    "Restored ${result.processedCount} item(s); ${result.failedCount} failed"
                else ->
                    "Decrypted & restored ${result.processedCount} item(s) to Gallery"
            }
            _snackbar.emit(msg)
            result.deleteOriginalSender?.let {
                activePendingDeleteAction = PendingDeleteAction.VaultOriginal
                _pendingDeleteSender.emit(it)
            }
            clearSelection()
        }
    }

    fun shareMedia(items: List<PhotoMetadataEntity>, stripExif: Boolean, onIntent: (Intent) -> Unit) {
        viewModelScope.launch {
            val intent = repository.fileOps.prepareShareIntent(items, stripExif)
            if (intent != null) {
                suppressNextBackgroundLock()
                onIntent(Intent.createChooser(intent, if (stripExif) "Share (EXIF removed)" else "Share"))
            } else {
                _snackbar.emit("Nothing to share")
            }
        }
    }

    fun setAsWallpaper(media: PhotoMetadataEntity) {
        viewModelScope.launch {
            repository.fileOps.setAsWallpaper(media)
                .onSuccess { _snackbar.emit("Wallpaper updated") }
                .onFailure { _snackbar.emit(it.message ?: "Failed to set wallpaper") }
        }
    }

    // ---- Albums ----
    fun createAlbum(name: String) {
        viewModelScope.launch {
            repository.createCustomAlbum(name)
                .onSuccess { _snackbar.emit("Album \"${it.name}\" created") }
                .onFailure { _snackbar.emit(it.message ?: "Failed to create album") }
        }
    }

    fun renameAlbum(bucketId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameAlbum(bucketId, newName)
            _snackbar.emit("Album renamed")
        }
    }

    fun setAlbumHidden(bucketId: Long, hidden: Boolean) {
        viewModelScope.launch {
            repository.setAlbumHidden(bucketId, hidden)
            _snackbar.emit(if (hidden) "Folder hidden" else "Folder unhidden")
        }
    }

    fun setAlbumExcluded(bucketId: Long, excluded: Boolean) {
        viewModelScope.launch {
            repository.setAlbumExcluded(bucketId, excluded)
            _snackbar.emit(if (excluded) "Folder excluded from gallery" else "Folder included in gallery")
        }
    }

    // ---- Security / App Lock ----
    fun unlockApp() { _isAppUnlocked.value = true }
    fun unlockVault() { _isVaultUnlocked.value = true }
    fun lockVault() {
        _isVaultUnlocked.value = false
        if (!BackgroundAudioController.isSessionActive.value) {
            repository.vaultStorage.clearStreamCache()
        }
    }

    fun suppressNextBackgroundLock() {
        suppressNextBackgroundLock = true
    }

    fun onAppBackgrounded() {
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        lockVault()
        val current = settings.value
        if (current.appLockEnabled && current.lockMethod != LockMethod.NONE) {
            _isAppUnlocked.value = false
        }
    }

    fun configureLock(method: LockMethod, secret: String, enableBiometric: Boolean) {
        viewModelScope.launch {
            if (method == LockMethod.NONE) {
                prefs.setSecurityConfig(false, LockMethod.NONE, "", "", false)
                _isAppUnlocked.value = true
                _isVaultUnlocked.value = true
                _snackbar.emit("App lock disabled")
            } else {
                val salt = AppLockManager.generateSalt()
                val hash = AppLockManager.hashSecret(secret, salt)
                prefs.setSecurityConfig(true, method, hash, salt, enableBiometric)
                _isAppUnlocked.value = true
                _isVaultUnlocked.value = true
                _snackbar.emit("Security lock enabled")
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setBiometricEnabled(enabled) }
    }

    // ---- Settings ----
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
    fun setDynamicColors(enabled: Boolean) = viewModelScope.launch { prefs.setDynamicColors(enabled) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { prefs.setAccentPreset(preset) }
    fun setGridColumns(cols: Int) = viewModelScope.launch { prefs.setGridColumns(cols) }
    fun setThumbnailSize(size: ThumbnailSize) = viewModelScope.launch { prefs.setThumbnailSize(size) }
    fun setSortOrder(order: MediaSortOrder) = viewModelScope.launch { prefs.setSortOrder(order) }
    fun setGroupByDate(enabled: Boolean) = viewModelScope.launch { prefs.setGroupByDate(enabled) }
    fun setShowHiddenFolders(show: Boolean) = viewModelScope.launch { prefs.setShowHiddenFolders(show) }
    fun setShowVideosInMainGrid(show: Boolean) = viewModelScope.launch { prefs.setShowVideosInMainGrid(show) }
    fun setVideosListMode(enabled: Boolean) = viewModelScope.launch { prefs.setVideosListMode(enabled) }
    fun setStripExifOnShare(strip: Boolean) = viewModelScope.launch { prefs.setStripExifOnShare(strip) }
    fun setRecycleBinEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setRecycleBinEnabled(enabled) }
    fun setEditorQuality(quality: Int) = viewModelScope.launch { prefs.setEditorQuality(quality) }
    fun setEditorFormat(format: String) = viewModelScope.launch { prefs.setEditorFormat(format) }
    fun setSmartTagSuggestions(enabled: Boolean) = viewModelScope.launch { prefs.setSmartTagSuggestions(enabled) }

    fun emitMessage(msg: String) {
        viewModelScope.launch { _snackbar.emit(msg) }
    }

    companion object {
        fun groupItemsByDate(items: List<MediaItemUi>): List<DateGroup> {
            val todayCal = Calendar.getInstance()
            val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            val monthDayYearFmt = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault())
            val monthDayFmt = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
            val thisYear = todayCal.get(Calendar.YEAR)

            val itemCal = Calendar.getInstance()
            return items.groupBy { item ->
                itemCal.timeInMillis = item.dateTaken
                when {
                    isSameDay(itemCal, todayCal) -> "Today"
                    isSameDay(itemCal, yesterdayCal) -> "Yesterday"
                    itemCal.get(Calendar.YEAR) == thisYear -> monthDayFmt.format(Date(item.dateTaken))
                    else -> monthDayYearFmt.format(Date(item.dateTaken))
                }
            }.map { (header, groupItems) -> DateGroup(header, groupItems) }
        }

        private fun isSameDay(a: Calendar, b: Calendar): Boolean =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
                a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
