package com.example.vaku.ui.presentation.privacy_screen

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.ActivityRepository
import com.example.vaku.data.CustomCollection
import com.example.vaku.data.MediaImage
import com.example.vaku.data.MediaRepository
import com.example.vaku.data.PrivacyRepository
import com.example.vaku.data.Stamped
import com.example.vaku.data.UploadManager
import com.example.vaku.data.UploadState
import com.example.vaku.data.toAlbums
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Id of the virtual "Hidden" album. MediaStore bucket ids are 32-bit hashes, so this can never clash. */
const val HIDDEN_ALBUM_ID = Long.MIN_VALUE

const val TRASH_RETENTION_DAYS = 30

/** Smart lists. Declared in the order they appear on screen. */
enum class Utility(val id: Long, val title: String) {
    CapturedByMe(Long.MIN_VALUE + 1, "Captured by Me"),
    Screenshots(Long.MIN_VALUE + 2, "Screenshots"),
    Imports(Long.MIN_VALUE + 3, "Imports"),
    Favorites(Long.MIN_VALUE + 4, "Favorites"),
    RecentlyViewed(Long.MIN_VALUE + 5, "Recently Viewed"),
    RecentlyShared(Long.MIN_VALUE + 6, "Recently Shared"),
    NotUploaded(Long.MIN_VALUE + 7, "Not Uploaded"),
    Hidden(HIDDEN_ALBUM_ID, "Hidden"),
    RecentlyDeleted(Long.MIN_VALUE + 8, "Recently Deleted");

    /** Quiet utilities: shown at the very bottom, without counts. */
    val isPrivate: Boolean get() = this == Hidden || this == RecentlyDeleted

    companion object {
        fun fromId(id: Long): Utility? = entries.firstOrNull { it.id == id }
    }
}

@Immutable
data class AlbumUi(
    val id: Long,
    val name: String,
    /** Photos that are still in the album / collection (photos moved to Hidden are not counted). */
    val count: Int,
    val cover: Uri?,
    /** false = the album is "not included": none of its photos are uploaded or used in search. */
    val included: Boolean,
    /** How many photos from this album were moved to Hidden. */
    val hiddenPhotoCount: Int,
    /** Non-null for the smart lists (Hidden, Recently Deleted, Favorites ...). */
    val utility: Utility? = null,
    /** True for collections the user created. They only group photos; they have no include switch. */
    val isCustom: Boolean = false,
    /** Photos here that can be uploaded (not hidden, album included) and aren't uploaded yet. */
    val pendingCount: Int = 0,
) {
    val isHiddenAlbum: Boolean get() = utility == Utility.Hidden
    val isTrash: Boolean get() = utility == Utility.RecentlyDeleted

    /** Real device albums are the only ones that can be bulk included / not included. */
    val selectable: Boolean get() = !isCustom && utility == null
}

@Immutable
data class AlbumDetailUi(
    val album: AlbumUi,
    val photos: List<MediaImage>,
    val selectedIds: Set<Long>,
    val pendingIds: Set<Long> = emptySet(),
    val uploadedIds: Set<Long> = emptySet(),
    /** Only filled in Recently Deleted: photo id -> when it was deleted. */
    val trashedAt: Map<Long, Long> = emptyMap(),
)

@Immutable
data class CollectionsUiState(
    val isLoading: Boolean = true,
    /** Order: user collections, device albums, utilities. The screen splits them into sections. */
    val albums: List<AlbumUi> = emptyList(),
    val totalPhotos: Int = 0,
    val shareablePhotos: Int = 0,
    val syncedPhotos: Int = 0,
    val notIncludedPhotos: Int = 0,
    val hiddenPhotos: Int = 0,
    val albumSelectionMode: Boolean = false,
    val selectedAlbumIds: Set<Long> = emptySet(),
    val detail: AlbumDetailUi? = null,
    val upload: UploadState = UploadState(),
) {
    val pendingPhotos: Int get() = (shareablePhotos - syncedPhotos).coerceAtLeast(0)
    val syncFraction: Float get() = if (shareablePhotos == 0) 1f else syncedPhotos / shareablePhotos.toFloat()
}

private data class LocalState(
    val openAlbumId: Long? = null,
    val albumSelectionMode: Boolean = false,
    val selectedAlbumIds: Set<Long> = emptySet(),
    val selectedPhotoIds: Set<Long> = emptySet(),
)

private data class ActivityData(
    val trashed: Map<Long, Long>,
    val favorites: Set<Long>,
    val viewed: List<Stamped>,
    val shared: List<Stamped>,
)

private data class Snapshot(
    /** Photos that are NOT in Recently Deleted. */
    val images: List<MediaImage>,
    val excludedAlbums: Set<Long>,
    val hiddenPhotos: Set<Long>,
    val syncedPhotos: Set<Long>,
    val loaded: Boolean,
    val collections: List<CustomCollection> = emptyList(),
    val collectionItems: Map<Long, Set<Long>> = emptyMap(),
    val trashedImages: List<MediaImage> = emptyList(),
    val trashedAt: Map<Long, Long> = emptyMap(),
    val favorites: Set<Long> = emptySet(),
    val viewed: List<Stamped> = emptyList(),
    val shared: List<Stamped> = emptyList(),
)

/** A photo may leave the phone only if it isn't hidden, isn't deleted and its album is included. */
private fun Snapshot.canUpload(img: MediaImage) = img.id !in hiddenPhotos && img.albumId !in excludedAlbums

private fun Snapshot.pendingImages() = images.filter { canUpload(it) && it.id !in syncedPhotos }

// Name based heuristics. Adjust the lists to taste.
private val IMPORT_FOLDERS = listOf(
    "download", "whatsapp", "telegram", "instagram", "messenger", "snapchat", "signal", "viber", "pinterest", "twitter",
)

private fun MediaImage.isScreenshot() =
    albumName.contains("screenshot", ignoreCase = true) || name.startsWith("Screenshot", ignoreCase = true)

private fun MediaImage.isCaptured() = !isScreenshot() && albumName.equals("Camera", ignoreCase = true)

private fun MediaImage.isImport() =
    !isScreenshot() && IMPORT_FOLDERS.any { albumName.startsWith(it, ignoreCase = true) }

@HiltViewModel
class CollectionsViewModel @Inject constructor(
    private val media: MediaRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
    private val uploads: UploadManager,
) : ViewModel() {

    private val local = MutableStateFlow(LocalState())

    private val baseSnapshot = combine(
        media.images,
        privacy.excludedAlbumIds,
        privacy.hiddenPhotoIds,
        privacy.syncedPhotoIds,
        media.isLoaded,
    ) { images, excluded, hidden, synced, loaded -> Snapshot(images, excluded, hidden, synced, loaded) }

    private val activityData = combine(
        activity.trashed,
        activity.favorites,
        activity.recentlyViewed,
        activity.recentlyShared,
    ) { t, f, v, sh -> ActivityData(t, f, v, sh) }

    private val snapshot = combine(
        baseSnapshot,
        privacy.customCollections,
        privacy.collectionItems,
        activityData,
    ) { s, collections, items, a ->
        val (gone, live) = s.images.partition { it.id in a.trashed }
        s.copy(
            images = live,
            collections = collections,
            collectionItems = items,
            trashedImages = gone.sortedByDescending { a.trashed[it.id] ?: 0L },
            trashedAt = a.trashed,
            favorites = a.favorites,
            viewed = a.viewed,
            shared = a.shared,
        )
    }

    val uiState: StateFlow<CollectionsUiState> = combine(snapshot, local, uploads.state) { s, l, u ->
        build(s, l).copy(upload = u)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionsUiState())

    val uploadEvents: SharedFlow<String> = uploads.events

    private fun build(s: Snapshot, l: LocalState): CollectionsUiState {
        val hiddenPerAlbum = HashMap<Long, Int>()
        val visibleCover = HashMap<Long, Uri>()
        val pendingPerAlbum = HashMap<Long, Int>()
        val visible = ArrayList<MediaImage>(s.images.size)
        var hiddenTotal = 0
        var shareable = 0
        var synced = 0

        for (img in s.images) {
            if (img.id in s.hiddenPhotos) {
                hiddenTotal++
                hiddenPerAlbum[img.albumId] = (hiddenPerAlbum[img.albumId] ?: 0) + 1
                continue
            }
            visible.add(img)
            if (img.albumId !in visibleCover) visibleCover[img.albumId] = img.uri
            if (img.albumId !in s.excludedAlbums) {
                shareable++
                if (img.id in s.syncedPhotos) synced++
                else pendingPerAlbum[img.albumId] = (pendingPerAlbum[img.albumId] ?: 0) + 1
            }
        }

        val realAlbums = s.images.toAlbums().mapNotNull { a ->
            val hiddenIn = hiddenPerAlbum[a.id] ?: 0
            val remaining = a.count - hiddenIn
            if (remaining <= 0) null
            else AlbumUi(a.id, a.name, remaining, visibleCover[a.id], a.id !in s.excludedAlbums, hiddenIn, pendingCount = pendingPerAlbum[a.id] ?: 0)
        }

        fun collectionPhotos(id: Long): List<MediaImage> {
            val ids = s.collectionItems[id].orEmpty()
            return if (ids.isEmpty()) emptyList() else visible.filter { it.id in ids }
        }

        val customAlbums = s.collections.map { c ->
            val photos = collectionPhotos(c.id)
            AlbumUi(
                c.id, c.name, photos.size, photos.firstOrNull()?.uri,
                included = true, hiddenPhotoCount = 0, isCustom = true,
                pendingCount = photos.count { s.canUpload(it) && it.id !in s.syncedPhotos },
            )
        }

        // ── Smart lists ──
        val byId = visible.associateBy { it.id }
        fun ordered(stamps: List<Stamped>) = stamps.mapNotNull { byId[it.id] }

        val utilityPhotos: Map<Utility, List<MediaImage>> = mapOf(
            Utility.CapturedByMe to visible.filter { it.isCaptured() },
            Utility.Screenshots to visible.filter { it.isScreenshot() },
            Utility.Imports to visible.filter { it.isImport() },
            Utility.Favorites to visible.filter { it.id in s.favorites },
            Utility.RecentlyViewed to ordered(s.viewed),
            Utility.RecentlyShared to ordered(s.shared),
            Utility.NotUploaded to visible.filter { s.canUpload(it) && it.id !in s.syncedPhotos },
            Utility.Hidden to s.images.filter { it.id in s.hiddenPhotos },
            Utility.RecentlyDeleted to s.trashedImages,
        )

        val utilityAlbums = Utility.entries.map { u ->
            val list = utilityPhotos.getValue(u)
            AlbumUi(
                u.id, u.title, list.size, cover = null,
                included = true, hiddenPhotoCount = 0, utility = u,
                pendingCount = if (u == Utility.NotUploaded) list.size else 0,
            )
        }

        val albums = customAlbums + realAlbums + utilityAlbums

        val detail = l.openAlbumId?.let { id ->
            albums.firstOrNull { it.id == id }?.let { album ->
                val u = album.utility
                val photos = when {
                    u != null -> utilityPhotos.getValue(u)
                    album.isCustom -> collectionPhotos(id)
                    else -> visible.filter { it.albumId == id }
                }
                val uploadable = if (album.isTrash) emptyList() else photos.filter { s.canUpload(it) }
                AlbumDetailUi(
                    album = album,
                    photos = photos,
                    selectedIds = l.selectedPhotoIds,
                    pendingIds = uploadable.filter { it.id !in s.syncedPhotos }.map { it.id }.toSet(),
                    uploadedIds = uploadable.filter { it.id in s.syncedPhotos }.map { it.id }.toSet(),
                    trashedAt = if (album.isTrash) s.trashedAt else emptyMap(),
                )
            }
        }

        return CollectionsUiState(
            isLoading = !s.loaded,
            albums = albums,
            totalPhotos = s.images.size,
            shareablePhotos = shareable,
            syncedPhotos = synced,
            notIncludedPhotos = realAlbums.filter { !it.included }.sumOf { it.count },
            hiddenPhotos = hiddenTotal,
            albumSelectionMode = l.albumSelectionMode,
            selectedAlbumIds = l.selectedAlbumIds,
            detail = detail,
        )
    }

    // ---- Album selection (overview) ----
    fun startAlbumSelection(firstId: Long? = null) {
        if (firstId != null && Utility.fromId(firstId) != null) return
        local.update { it.copy(albumSelectionMode = true, selectedAlbumIds = firstId?.let(::setOf) ?: emptySet()) }
    }

    fun toggleAlbumSelected(id: Long) {
        if (Utility.fromId(id) != null) return
        local.update {
            if (!it.albumSelectionMode) it
            else it.copy(selectedAlbumIds = if (id in it.selectedAlbumIds) it.selectedAlbumIds - id else it.selectedAlbumIds + id)
        }
    }

    fun selectAllAlbums() = local.update {
        it.copy(selectedAlbumIds = uiState.value.albums.filter { a -> a.selectable }.map { a -> a.id }.toSet())
    }

    fun clearAlbumSelection() = local.update { it.copy(albumSelectionMode = false, selectedAlbumIds = emptySet()) }

    fun setAlbumsIncluded(ids: Set<Long>, included: Boolean) {
        viewModelScope.launch { privacy.setAlbumsIncluded(ids.filter { Utility.fromId(it) == null }.toSet(), included) }
    }

    // ---- Album detail ----
    fun openAlbum(id: Long) = local.update {
        it.copy(openAlbumId = id, selectedPhotoIds = emptySet(), albumSelectionMode = false, selectedAlbumIds = emptySet())
    }

    fun closeAlbum() = local.update { it.copy(openAlbumId = null, selectedPhotoIds = emptySet()) }

    fun togglePhotoSelected(id: Long) = local.update {
        it.copy(selectedPhotoIds = if (id in it.selectedPhotoIds) it.selectedPhotoIds - id else it.selectedPhotoIds + id)
    }

    fun selectPhotos(ids: Collection<Long>) = local.update { it.copy(selectedPhotoIds = ids.toSet()) }

    fun selectNotUploaded() {
        val ids = uiState.value.detail?.pendingIds ?: return
        local.update { it.copy(selectedPhotoIds = ids) }
    }

    fun clearPhotoSelection() = local.update { it.copy(selectedPhotoIds = emptySet()) }

    fun setPhotosHidden(ids: Set<Long>, hidden: Boolean) {
        viewModelScope.launch { privacy.setPhotosHidden(ids, hidden) }
    }

    // ---- Recently Deleted / Favorites ----
    fun trash(ids: Set<Long>) {
        viewModelScope.launch { activity.moveToTrash(ids) }
    }

    fun restore(ids: Set<Long>) {
        viewModelScope.launch { activity.restore(ids) }
    }

    fun setFavorite(ids: Set<Long>, favorite: Boolean) {
        viewModelScope.launch { activity.setFavorite(ids, favorite) }
    }

    /** Call after the photos were really deleted from the device. */
    fun onPurged(ids: Set<Long>) {
        viewModelScope.launch { activity.forget(ids) }
        media.refresh()
    }

    // ---- Uploads ----
    fun uploadPending() {
        viewModelScope.launch { uploads.start(snapshot.first().pendingImages()) }
    }

    fun uploadPhotos(ids: Set<Long>) {
        viewModelScope.launch {
            val s = snapshot.first()
            val toUpload = s.images.filter { it.id in ids && s.canUpload(it) && it.id !in s.syncedPhotos }
            if (toUpload.isEmpty()) uploads.announce("Nothing to upload. These photos are already uploaded or not allowed to be sent.")
            else uploads.start(toUpload)
        }
    }

    fun uploadAlbums(albumIds: Set<Long>) {
        viewModelScope.launch {
            val s = snapshot.first()
            val toUpload = s.images.filter { it.albumId in albumIds && s.canUpload(it) && it.id !in s.syncedPhotos }
            if (toUpload.isEmpty()) uploads.announce("Everything in the selected albums is already uploaded")
            else uploads.start(toUpload)
        }
    }

    fun cancelUpload() = uploads.cancel()

    // ---- User collections ----
    fun createCollection(name: String, initialPhotos: Set<Long> = emptySet()) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = privacy.createCollection(clean)
            if (initialPhotos.isNotEmpty()) privacy.addToCollection(id, initialPhotos)
        }
    }

    fun renameCollection(id: Long, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { privacy.renameCollection(id, clean) }
    }

    fun deleteCollection(id: Long) {
        closeAlbum()
        viewModelScope.launch { privacy.deleteCollection(id) }
    }

    fun addToCollection(collectionId: Long, photoIds: Set<Long>) {
        viewModelScope.launch { privacy.addToCollection(collectionId, photoIds) }
    }

    fun removeFromCollection(collectionId: Long, photoIds: Set<Long>) {
        viewModelScope.launch { privacy.removeFromCollection(collectionId, photoIds) }
    }

    fun refresh() = media.refresh()
}