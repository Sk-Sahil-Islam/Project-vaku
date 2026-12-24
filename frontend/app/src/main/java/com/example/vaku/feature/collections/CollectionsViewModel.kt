package com.example.vaku.feature.collections

import android.net.Uri
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.model.CustomCollection
import com.example.vaku.domain.model.GeoPoint
import com.example.vaku.feature.hashing.IndexProgress
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.feature.hashing.PhotoHashIndexer
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.model.PlaceGroup
import com.example.vaku.domain.repository.PlaceRepository
import com.example.vaku.domain.model.PlaceScan
import com.example.vaku.domain.repository.PrivacyRepository
import com.example.vaku.domain.model.Stamped
import com.example.vaku.feature.upload.UploadManager
import com.example.vaku.feature.upload.UploadState
import com.example.vaku.domain.model.toAlbums
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import com.example.vaku.data.pref.VakuPref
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
private const val DAY_MS = 24L * 60 * 60 * 1000

/** Smart lists. Declared in the order they appear on screen. */
enum class Utility(val id: Long, val title: String) {
    CapturedByMe(Long.MIN_VALUE + 1, "Captured by Me"),
    Screenshots(Long.MIN_VALUE + 2, "Screenshots"),
    Imports(Long.MIN_VALUE + 3, "Imports"),
    Favorites(Long.MIN_VALUE + 4, "Favorites"),
    RecentlyViewed(Long.MIN_VALUE + 5, "Recently Viewed"),
    RecentlyShared(Long.MIN_VALUE + 6, "Recently Shared"),
    AddedToVaku(Long.MIN_VALUE + 9, "Added to Vaku"),
    NotUploaded(Long.MIN_VALUE + 7, "Not Added"),
    /** Photos on a map, grouped by where they were taken. Sits just above Hidden. */
    Map(Long.MIN_VALUE + 10, "Map"),
    Hidden(HIDDEN_ALBUM_ID, "Hidden"),
    RecentlyDeleted(Long.MIN_VALUE + 8, "Recently Deleted");

    /** Quiet utilities: shown at the very bottom, without counts. */
    val isPrivate: Boolean get() = this == Hidden || this == RecentlyDeleted

    /** Shown in the quiet card at the bottom of Collections: Map, Hidden and Recently Deleted. */
    val isQuiet: Boolean get() = this == Map || isPrivate

    companion object {
        fun fromId(id: Long): Utility? = entries.firstOrNull { it.id == id }
    }
}

/** The "See all" screens reached with the ">" next to a section title on the overview. */
enum class CollectionSection(val title: String, val blurb: String) {
    Collections("My collections", "Group photos your way. They stay in their original albums."),
    Places("Places", "Photos grouped by where they were taken."),
    Albums("Albums", "Your folders, as they are on this phone."),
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
    /** True for the automatic "Places" (photos grouped by where they were taken). Read-only, no include switch. */
    val isPlace: Boolean = false,
    /** Photos here that can be uploaded NOW: allowed, not uploaded yet and not queued / uploading. */
    val pendingCount: Int = 0,
    /** Photos of a device album that are already searchable. */
    val syncedCount: Int = 0,
    /** Shown in the "Pinned" section at the top of Collections. */
    val pinned: Boolean = false,
) {
    /** Hidden, Recently Deleted and Not Uploaded are not meant to be shown on the front page. */
    val pinnable: Boolean get() = utility == null || (!utility.isPrivate && utility != Utility.NotUploaded && utility != Utility.Map)

    /** What to call this in menus: "Pin collection", "Pin smart list", "Pin place", "Pin album". */
    val kindLabel: String get() = when {
        utility != null -> "smart list"
        isCustom -> "collection"
        isPlace -> "place"
        else -> "album"
    }

    val isHiddenAlbum: Boolean get() = utility == Utility.Hidden
    val isTrash: Boolean get() = utility == Utility.RecentlyDeleted

    /** Real device albums are the only ones that can be bulk included / not included. */
    val selectable: Boolean get() = !isCustom && !isPlace && utility == null
}

@Immutable
data class AlbumDetailUi(
    val album: AlbumUi,
    val photos: List<MediaImage>,
    val selectedIds: Set<Long>,
    /** Can be uploaded now (excludes photos that are queued / uploading). */
    val pendingIds: Set<Long> = emptySet(),
    val uploadedIds: Set<Long> = emptySet(),
    /** Queued or uploading right now: dimmed tile + spinner, and not offered for upload again. */
    val uploadingIds: Set<Long> = emptySet(),
    /** Only filled in Recently Deleted: photo id -> when it was deleted. */
    val trashedAt: Map<Long, Long> = emptyMap(),
    /** Hearted photos, for the photo viewer. */
    val favoriteIds: Set<Long> = emptySet(),
    /** In Recently Deleted: the photos that are in the system trash (the rest were trashed by an older version of the app). */
    val systemTrashedIds: Set<Long> = emptySet(),
    /** Only filled in Map: photo id -> where it was taken. */
    val locations: Map<Long, GeoPoint> = emptyMap(),
)

@Immutable
data class CollectionsUiState(
    val isLoading: Boolean = true,
    /** Order: user collections, places, device albums, utilities. The screen splits them into sections. */
    val albums: List<AlbumUi> = emptyList(),
    val totalPhotos: Int = 0,
    val shareablePhotos: Int = 0,
    val syncedPhotos: Int = 0,
    /** Shareable, not synced and not queued / uploading: what "Upload N" would send. */
    val uploadablePhotos: Int = 0,
    val notIncludedPhotos: Int = 0,
    val hiddenPhotos: Int = 0,
    val albumSelectionMode: Boolean = false,
    val selectedAlbumIds: Set<Long> = emptySet(),
    val detail: AlbumDetailUi? = null,
    /** Non-null while a "See all" screen is open (an album can be open on top of it). */
    val openSection: CollectionSection? = null,
    val upload: UploadState = UploadState(),
    val indexing: IndexProgress = IndexProgress(),
    /** Reading photo locations in the background. */
    val placeScan: PlaceScan = PlaceScan(),
    /** The pinned albums, in the order they were pinned. Shown first on the overview. */
    val pinned: List<AlbumUi> = emptyList(),
    /** Non-null while the "change cover" / "add photos" screen is open. */
    val picker: PickerUi? = null,
) {
    val pendingPhotos: Int get() = (shareablePhotos - syncedPhotos).coerceAtLeast(0)
    val syncFraction: Float get() = if (shareablePhotos == 0) 1f else syncedPhotos / shareablePhotos.toFloat()

    /** Hashing / server check in progress: uploading is locked. */
    val uploadLocked: Boolean get() = indexing.running
}

/** The full-screen photo pickers. */
@Immutable
sealed interface PickerUi {
    val album: AlbumUi

    /** Choose any photo of [album] as its cover. [currentCoverId] = the photo picked before (null = automatic). */
    data class Cover(override val album: AlbumUi, val photos: List<MediaImage>, val currentCoverId: Long?) : PickerUi

    /** Choose photos to put into the collection [album]. [alreadyIn] are shown as added. */
    data class AddPhotos(override val album: AlbumUi, val photos: List<MediaImage>, val alreadyIn: Set<Long>) : PickerUi
}

private enum class PickerKind { Cover, AddPhotos }

private data class PickerRequest(val kind: PickerKind, val albumId: Long)

private data class LocalState(
    val openAlbumId: Long? = null,
    val openSection: CollectionSection? = null,
    val albumSelectionMode: Boolean = false,
    val selectedAlbumIds: Set<Long> = emptySet(),
    val selectedPhotoIds: Set<Long> = emptySet(),
    val picker: PickerRequest? = null,
)

/** Places + the user's pin / cover choices, bundled so the snapshot combine stays within 5 flows. */
private data class ExtraData(
    val places: List<PlaceGroup>,
    val locations: Map<Long, GeoPoint>,
    val pinned: List<Long>?,
    val covers: Map<Long, Long>,
    /** The system trash (Android 11+) and when Android deletes each photo in it for good. */
    val systemTrashed: List<MediaImage>,
    val trashExpiresAt: Map<Long, Long>,
)

/** Pinned until the user pins or unpins something. */
private val DEFAULT_PINNED = listOf(Utility.Favorites.id, Utility.Screenshots.id)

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
    val systemTrashedIds: Set<Long> = emptySet(),
    val favorites: Set<Long> = emptySet(),
    val viewed: List<Stamped> = emptyList(),
    val shared: List<Stamped> = emptyList(),
    val places: List<PlaceGroup> = emptyList(),
    /** Photo id -> where it was taken (photos with a GPS position only). */
    val locations: Map<Long, GeoPoint> = emptyMap(),
    /** null = never changed: the defaults apply. */
    val pinned: List<Long>? = null,
    val covers: Map<Long, Long> = emptyMap(),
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

/** Photos taken with this phone's camera. Shared with the Home filter "Captured by Me". */
internal fun MediaImage.isCaptured() = !isScreenshot() && albumName.equals("Camera", ignoreCase = true)

private fun MediaImage.isImport() =
    !isScreenshot() && IMPORT_FOLDERS.any { albumName.startsWith(it, ignoreCase = true) }

/**
 * Things the screen should remember while the person moves around the app: scroll positions and whether the
 * intro animation already played. They live in the ViewModel (not in the composition), so they survive
 * opening an album and coming back, switching bottom-bar tabs, and rotating the phone.
 */
class ScrollMemory {
    private val grids = HashMap<String, LazyGridState>()
    private val lists = HashMap<Long, LazyListState>()

    /** True once the overview's fade-and-rise intro has played. It must not play again on return. */
    var introPlayed: Boolean = false

    fun grid(key: String): LazyGridState = grids.getOrPut(key) { LazyGridState() }

    fun list(albumId: Long): LazyListState = lists.getOrPut(albumId) { LazyListState() }

    /** Closing an album forgets its scroll position, so opening it again starts at the top. */
    fun forgetList(albumId: Long) { lists.remove(albumId) }
}

@HiltViewModel
class CollectionsViewModel @Inject constructor(
    private val media: MediaRepository,
    private val privacy: PrivacyRepository,
    private val activity: ActivityRepository,
    private val uploads: UploadManager,
    private val placeRepo: PlaceRepository,
    pref: VakuPref,
    hashes: PhotoHashRepository,
    indexer: PhotoHashIndexer,
) : ViewModel() {

    private val local = MutableStateFlow(LocalState())

    val scrollMemory = ScrollMemory()

    /** Display name, or the email if none was chosen (null when signed out). Its first letter is the profile avatar. */
    val avatarText: StateFlow<String?> = combine(pref.observeProfileName(), pref.observeUserEmail()) { name, email ->
        name ?: email
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val baseSnapshot = combine(
        media.images,
        privacy.excludedAlbumIds,
        privacy.hiddenPhotoIds,
        hashes.syncedMediaIds,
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
        combine(
            combine(placeRepo.places, placeRepo.photoLocations) { p, l -> p to l },
            privacy.pinnedIds, privacy.albumCovers, media.trashed, media.trashExpiresAt,
        ) { pl, pinned, covers, systemTrashed, trashExpiresAt ->
            ExtraData(pl.first, pl.second, pinned, covers, systemTrashed, trashExpiresAt)
        },
    ) { s, collections, items, a, extra ->
        // Two kinds of trashed photo: those in Android's own trash (Android 11+, emptied by Android after ~30 days),
        // and those an older version of this app, or a phone before Android 11, only marked as deleted.
        val (gone, live) = s.images.partition { it.id in a.trashed }
        val systemAt = extra.trashExpiresAt.mapValues { (_, expires) -> expires - TRASH_RETENTION_DAYS * DAY_MS }
        val trashedAt = a.trashed + systemAt
        s.copy(
            images = live,
            collections = collections,
            collectionItems = items,
            trashedImages = (gone + extra.systemTrashed).sortedByDescending { trashedAt[it.id] ?: 0L },
            trashedAt = trashedAt,
            systemTrashedIds = extra.systemTrashed.mapTo(HashSet()) { it.id },
            favorites = a.favorites,
            viewed = a.viewed,
            shared = a.shared,
            places = extra.places,
            locations = extra.locations,
            pinned = extra.pinned,
            covers = extra.covers,
        )
    }

    init {
        placeRepo.start(media.images)
    }

    /** Whether photo locations can be read (Android 10+ needs the "media location" permission). */
    val locationAccess = MutableStateFlow(placeRepo.hasLocationAccess())

    fun onLocationPermissionResult() {
        locationAccess.value = placeRepo.hasLocationAccess()
        if (locationAccess.value) placeRepo.rescan()
    }

    // The server check is run by PhotoHashIndexer (hash first, then check, with retry), so nothing is started here.
    val uiState: StateFlow<CollectionsUiState> =
        combine(snapshot, local, uploads.state, indexer.progress, placeRepo.scan) { s, l, u, p, ps ->
            build(s, l, u).copy(upload = u, indexing = p, placeScan = ps)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionsUiState())

    val uploadEvents: SharedFlow<String> = uploads.events

    private fun build(raw: Snapshot, l: LocalState, upload: UploadState): CollectionsUiState {
        // Photos the upload manager just finished count as synced right away. They travel with the upload state
        // itself, so there is never a moment where a photo is neither "uploading" nor "synced", however late the
        // Room-derived set reaches this point through the combine chain.
        val s = if (upload.uploadedIds.isEmpty()) raw
        else raw.copy(syncedPhotos = raw.syncedPhotos + upload.uploadedIds)
        val inFlight = upload.inFlightIds

        val hiddenPerAlbum = HashMap<Long, Int>()
        val visibleCover = HashMap<Long, Uri>()
        val pendingPerAlbum = HashMap<Long, Int>()
        val syncedPerAlbum = HashMap<Long, Int>()
        val visible = ArrayList<MediaImage>(s.images.size)
        var hiddenTotal = 0
        var shareable = 0
        var synced = 0
        var uploadable = 0

        for (img in s.images) {
            if (img.id in s.hiddenPhotos) {
                hiddenTotal++
                hiddenPerAlbum[img.albumId] = (hiddenPerAlbum[img.albumId] ?: 0) + 1
                continue
            }
            visible.add(img)
            if (img.id in s.syncedPhotos) syncedPerAlbum[img.albumId] = (syncedPerAlbum[img.albumId] ?: 0) + 1
            if (img.albumId !in visibleCover) visibleCover[img.albumId] = img.uri
            if (img.albumId !in s.excludedAlbums) {
                shareable++
                when {
                    img.id in s.syncedPhotos -> synced++
                    img.id in inFlight -> Unit   // queued / uploading: waiting, but not offered again
                    else -> {
                        uploadable++
                        pendingPerAlbum[img.albumId] = (pendingPerAlbum[img.albumId] ?: 0) + 1
                    }
                }
            }
        }

        val byId = visible.associateBy { it.id }

        /** The photo the user picked as cover, if it is still in this album / collection / list. */
        fun pickedCover(albumId: Long, belongs: (MediaImage) -> Boolean): Uri? =
            s.covers[albumId]?.let { byId[it] }?.takeIf(belongs)?.uri

        val realAlbums = s.images.toAlbums().mapNotNull { a ->
            val hiddenIn = hiddenPerAlbum[a.id] ?: 0
            val remaining = a.count - hiddenIn
            if (remaining <= 0) null
            else AlbumUi(
                a.id, a.name, remaining,
                pickedCover(a.id) { it.albumId == a.id } ?: visibleCover[a.id],
                a.id !in s.excludedAlbums, hiddenIn, pendingCount = pendingPerAlbum[a.id] ?: 0,
                syncedCount = syncedPerAlbum[a.id] ?: 0,
            )
        }

        fun collectionPhotos(id: Long): List<MediaImage> {
            val ids = s.collectionItems[id].orEmpty()
            return if (ids.isEmpty()) emptyList() else visible.filter { it.id in ids }
        }

        val customAlbums = s.collections.map { c ->
            val photos = collectionPhotos(c.id)
            val members = s.collectionItems[c.id].orEmpty()
            AlbumUi(
                c.id, c.name, photos.size, pickedCover(c.id) { it.id in members } ?: photos.firstOrNull()?.uri,
                included = true, hiddenPhotoCount = 0, isCustom = true,
                pendingCount = photos.count { s.canUpload(it) && it.id !in s.syncedPhotos && it.id !in inFlight },
            )
        }

        // ── Places: one pass over the photos, not one per place ──
        val placeOf = HashMap<Long, Long>()
        for (g in s.places) for (pid in g.photoIds) placeOf[pid] = g.id
        val photosByPlace = visible.filter { it.id in placeOf }.groupBy { placeOf.getValue(it.id) }
        val placeAlbums = s.places.mapNotNull { g ->
            val photos = photosByPlace[g.id] ?: return@mapNotNull null
            AlbumUi(
                g.id, g.name, photos.size, pickedCover(g.id) { placeOf[it.id] == g.id } ?: photos.first().uri,
                included = true, hiddenPhotoCount = 0, isPlace = true,
                pendingCount = photos.count { s.canUpload(it) && it.id !in s.syncedPhotos && it.id !in inFlight },
            )
        }

        // ── Smart lists ──
        fun ordered(stamps: List<Stamped>) = stamps.mapNotNull { byId[it.id] }

        val utilityPhotos: Map<Utility, List<MediaImage>> = mapOf(
            Utility.CapturedByMe to visible.filter { it.isCaptured() },
            Utility.Screenshots to visible.filter { it.isScreenshot() },
            Utility.Imports to visible.filter { it.isImport() },
            Utility.Favorites to visible.filter { it.id in s.favorites },
            Utility.RecentlyViewed to ordered(s.viewed),
            Utility.RecentlyShared to ordered(s.shared),
            Utility.AddedToVaku to visible.filter { it.id in s.syncedPhotos },
            Utility.NotUploaded to visible.filter { s.canUpload(it) && it.id !in s.syncedPhotos },
            Utility.Map to visible.filter { it.id in s.locations },
            Utility.Hidden to s.images.filter { it.id in s.hiddenPhotos },
            Utility.RecentlyDeleted to s.trashedImages,
        )

        val utilityAlbums = Utility.entries.map { u ->
            val list = utilityPhotos.getValue(u)
            // Hidden / Recently Deleted never show a photo on the front page
            val cover = if (u.isPrivate) null
            else pickedCover(u.id) { p -> list.any { it.id == p.id } } ?: list.firstOrNull()?.uri
            AlbumUi(
                u.id, u.title, list.size, cover = cover,
                included = true, hiddenPhotoCount = 0, utility = u,
                pendingCount = if (u == Utility.NotUploaded) list.count { it.id !in inFlight } else 0,
            )
        }

        val pinnedOrder = s.pinned ?: DEFAULT_PINNED
        val pinnedSet = pinnedOrder.toHashSet()
        val albums = (customAlbums + placeAlbums + realAlbums + utilityAlbums)
            .map { if (it.id in pinnedSet && it.pinnable) it.copy(pinned = true) else it }
        val albumById = albums.associateBy { it.id }
        val pinnedAlbums = pinnedOrder.mapNotNull { albumById[it] }.filter { it.pinned }

        fun photosOf(album: AlbumUi): List<MediaImage> {
            val u = album.utility
            return when {
                u != null -> utilityPhotos.getValue(u)
                album.isCustom -> collectionPhotos(album.id)
                album.isPlace -> photosByPlace[album.id].orEmpty()
                else -> visible.filter { it.albumId == album.id }
            }
        }

        val picker: PickerUi? = l.picker?.let { req ->
            albumById[req.albumId]?.let { album ->
                when (req.kind) {
                    PickerKind.Cover -> PickerUi.Cover(album, photosOf(album), s.covers[album.id])
                    PickerKind.AddPhotos ->
                        if (album.isCustom) PickerUi.AddPhotos(album, visible, s.collectionItems[album.id].orEmpty()) else null
                }
            }
        }

        val detail = l.openAlbumId?.let { id ->
            albums.firstOrNull { it.id == id }?.let { album ->
                val u = album.utility
                val photos = when {
                    u != null -> utilityPhotos.getValue(u)
                    album.isCustom -> collectionPhotos(id)
                    album.isPlace -> photosByPlace[id].orEmpty()
                    else -> visible.filter { it.albumId == id }
                }
                val uploadable2 = if (album.isTrash) emptyList() else photos.filter { s.canUpload(it) }
                AlbumDetailUi(
                    album = album,
                    photos = photos,
                    selectedIds = l.selectedPhotoIds,
                    pendingIds = uploadable2
                        .filter { it.id !in s.syncedPhotos && it.id !in inFlight }
                        .mapTo(HashSet()) { it.id },
                    uploadedIds = uploadable2.filter { it.id in s.syncedPhotos }.mapTo(HashSet()) { it.id },
                    uploadingIds = if (album.isTrash) emptySet()
                    else photos.filter { it.id in inFlight && it.id !in s.syncedPhotos }.mapTo(HashSet()) { it.id },
                    trashedAt = if (album.isTrash) s.trashedAt else emptyMap(),
                    systemTrashedIds = if (album.isTrash) s.systemTrashedIds else emptySet(),
                    favoriteIds = s.favorites,
                    locations = if (u == Utility.Map) s.locations else emptyMap(),
                )
            }
        }

        return CollectionsUiState(
            isLoading = !s.loaded,
            albums = albums,
            totalPhotos = s.images.size,
            shareablePhotos = shareable,
            syncedPhotos = synced,
            uploadablePhotos = uploadable,
            notIncludedPhotos = realAlbums.filter { !it.included }.sumOf { it.count },
            hiddenPhotos = hiddenTotal,
            albumSelectionMode = l.albumSelectionMode,
            selectedAlbumIds = l.selectedAlbumIds,
            detail = detail,
            openSection = l.openSection,
            pinned = pinnedAlbums,
            picker = picker,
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
        val albumIds = ids.filter { Utility.fromId(it) == null }.toSet()
        // A "not included" album must not send anything any more. Photos of it that are already waiting in the upload
        // queue would otherwise still be uploaded (only the batch that is on the wire right now can't be stopped).
        if (!included && albumIds.isNotEmpty()) {
            uploads.dropFromQueue(media.images.value.filter { it.albumId in albumIds }.mapTo(HashSet()) { it.id })
        }
        viewModelScope.launch { privacy.setAlbumsIncluded(albumIds, included) }
    }

    // ---- Album detail ----
    fun openAlbum(id: Long) = local.update {
        it.copy(openAlbumId = id, selectedPhotoIds = emptySet(), albumSelectionMode = false, selectedAlbumIds = emptySet())
    }

    fun closeAlbum() {
        local.value.openAlbumId?.let { scrollMemory.forgetList(it) }
        local.update { it.copy(openAlbumId = null, selectedPhotoIds = emptySet()) }
    }

    fun openSection(section: CollectionSection) = local.update { it.copy(openSection = section) }

    fun closeSection() = local.update { it.copy(openSection = null) }

    fun recordViewed(id: Long) {
        viewModelScope.launch { activity.recordViewed(id) }
    }

    /** Back to the album list with nothing selected. No longer called when switching tabs (the screen keeps its place). */
    fun resetScreen() = local.update {
        it.copy(openAlbumId = null, openSection = null, selectedPhotoIds = emptySet(), albumSelectionMode = false, selectedAlbumIds = emptySet())
    }

    /** Locks Hidden again: called when the app goes to the background or this screen is left. */
    fun lockHidden() {
        scrollMemory.forgetList(HIDDEN_ALBUM_ID)
        local.update {
            if (it.openAlbumId == HIDDEN_ALBUM_ID) it.copy(openAlbumId = null, selectedPhotoIds = emptySet()) else it
        }
    }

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
        if (hidden) uploads.dropFromQueue(ids)   // a hidden photo must not be uploaded any more
        viewModelScope.launch { privacy.setPhotosHidden(ids, hidden) }
    }

    // ---- Recently Deleted / Favorites ----
    fun trash(ids: Set<Long>) {
        uploads.dropFromQueue(ids)
        viewModelScope.launch { activity.moveToTrash(ids) }
    }

    /** After Android's trash dialog was approved: the photos are already in the system trash, only the app's side is left. */
    fun onMovedToSystemTrash(ids: Set<Long>) {
        uploads.dropFromQueue(ids)
        media.refresh()
    }

    fun recordShared(ids: Set<Long>) {
        viewModelScope.launch { activity.recordShared(ids) }
    }

    fun restore(ids: Set<Long>) {
        viewModelScope.launch { activity.restore(ids) }
    }

    fun setFavorite(ids: Set<Long>, favorite: Boolean) {
        viewModelScope.launch { activity.setFavorite(ids, favorite) }
    }

    /** Call after the photos were really deleted from the device. */
    fun onPurged(ids: Set<Long>) {
        uploads.dropFromQueue(ids)
        viewModelScope.launch { activity.forget(ids) }
        media.refresh()
    }

    // ---- Uploads ----
    /** True (and tells the user) while photos are being hashed / checked with the server. */
    private fun blockedByCheck(): Boolean {
        if (!uploads.isLocked) return false
        uploads.announce(UploadManager.LOCKED_MESSAGE)
        return true
    }

    /** One job with everything that can still be uploaded. Photos already queued / uploading are skipped. */
    fun uploadPending() {
        if (blockedByCheck()) return
        viewModelScope.launch {
            val uploaded = uploads.state.value.uploadedIds
            val list = snapshot.first().pendingImages().filter { it.id !in uploaded }
            if (list.isEmpty()) uploads.announce("Everything is already added")
            else uploads.enqueue("All waiting photos", list)
        }
    }

    /** One job for the selected photos. Photos already queued / uploading are skipped. */
    fun uploadPhotos(ids: Set<Long>) {
        if (blockedByCheck()) return
        viewModelScope.launch {
            val s = snapshot.first()
            val uploaded = uploads.state.value.uploadedIds
            val toUpload = s.images.filter { it.id in ids && s.canUpload(it) && it.id !in s.syncedPhotos && it.id !in uploaded }
            if (toUpload.isEmpty()) {
                uploads.announce("Nothing to add. These photos are already added or left out.")
                return@launch
            }
            val from = uiState.value.detail?.album?.name
            uploads.enqueue(if (from != null) "Selected from $from" else "%,d photos".format(toUpload.size), toUpload)
        }
    }

    /**
     * One job for the selected albums. Only the REMAINING photos are loaded: photos that are already synced,
     * or that are queued / uploading from somewhere else (e.g. Home), are left out.
     */
    fun uploadAlbums(albumIds: Set<Long>) {
        if (blockedByCheck()) return
        viewModelScope.launch {
            val s = snapshot.first()
            val uploaded = uploads.state.value.uploadedIds
            val toUpload = s.images.filter { it.albumId in albumIds && s.canUpload(it) && it.id !in s.syncedPhotos && it.id !in uploaded }
            if (toUpload.isEmpty()) {
                uploads.announce("Everything in the selected albums is already added")
                return@launch
            }
            val names = uiState.value.albums.filter { it.id in albumIds }.map { it.name }
            uploads.enqueue(if (names.size == 1) names.first() else "${names.size} albums", toUpload)
        }
    }

    fun pauseJob(jobId: Long) = uploads.pause(jobId)

    fun resumeJob(jobId: Long) = uploads.resume(jobId)

    fun cancelJob(jobId: Long) = uploads.cancel(jobId)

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

    // ---- Pinned section + covers ----
    fun setPinned(id: Long, pinned: Boolean) {
        viewModelScope.launch { privacy.setPinned(id, pinned, DEFAULT_PINNED) }
    }

    fun openCoverPicker(albumId: Long) = local.update { it.copy(picker = PickerRequest(PickerKind.Cover, albumId)) }

    fun openAddPhotosPicker(albumId: Long) = local.update { it.copy(picker = PickerRequest(PickerKind.AddPhotos, albumId)) }

    fun closePicker() = local.update { it.copy(picker = null) }

    /** [photoId] = null goes back to the automatic cover. */
    fun setAlbumCover(albumId: Long, photoId: Long?) {
        closePicker()
        viewModelScope.launch { privacy.setAlbumCover(albumId, photoId) }
    }

    fun refresh() = media.refresh()
}