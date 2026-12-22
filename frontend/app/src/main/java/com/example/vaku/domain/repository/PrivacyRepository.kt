package com.example.vaku.domain.repository

import com.example.vaku.domain.model.CustomCollection
import kotlinx.coroutines.flow.Flow

/** Persists privacy choices (hidden albums / photos), collections, sync progress and recent searches on the device. */
interface PrivacyRepository {
    val excludedAlbumIds: Flow<Set<Long>>

    val hiddenPhotoIds: Flow<Set<Long>>

    /**
     * Ids of the photos the backend currently has. Your future sync job is the only writer:
     *  - after a successful upload batch      -> markSynced(ids)
     *  - after the backend deletes photos     -> markUnsynced(ids)   (e.g. the user hid them)
     * The Collections screen compares this set with the photos that are allowed to be shared.
     */
    val syncedPhotoIds: Flow<Set<Long>>

    val recentSearches: Flow<List<String>>

    /** Collections in creation order. */
    val customCollections: Flow<List<CustomCollection>>

    /** collectionId -> ids of the photos in it. */
    val collectionItems: Flow<Map<Long, Set<Long>>>

    /**
     * Ids of the pinned albums / collections / smart lists, in the order they were pinned.
     * null = the user never touched pins, so the screen falls back to its defaults (Favorites, Screenshots).
     * An empty list = the user unpinned everything on purpose.
     */
    val pinnedIds: Flow<List<Long>?>

    /** albumId -> id of the photo the user picked as its cover. */
    val albumCovers: Flow<Map<Long, Long>>

    /** [defaults] is what "never touched" means, so the first pin / unpin starts from it. */
    suspend fun setPinned(id: Long, pinned: Boolean, defaults: List<Long>)

    /** [photoId] = null goes back to the automatic cover. */
    suspend fun setAlbumCover(albumId: Long, photoId: Long?)

    /** Returns the new collection's id. Ids are timestamps, so they never clash with MediaStore bucket ids (32-bit). */
    suspend fun createCollection(name: String): Long

    suspend fun renameCollection(id: Long, name: String)

    suspend fun deleteCollection(id: Long)

    suspend fun addToCollection(collectionId: Long, photoIds: Set<Long>)

    suspend fun removeFromCollection(collectionId: Long, photoIds: Set<Long>)

    suspend fun setAlbumIncluded(albumId: Long, included: Boolean)

    suspend fun setPhotoHidden(photoId: Long, hidden: Boolean)

    suspend fun setAlbumsIncluded(albumIds: Set<Long>, included: Boolean)

    suspend fun setPhotosHidden(photoIds: Set<Long>, hidden: Boolean)

    suspend fun clearHiddenPhotos()

    suspend fun markSynced(photoIds: Set<Long>)

    suspend fun markUnsynced(photoIds: Set<Long>)

    suspend fun clearSynced()

    suspend fun addRecentSearch(query: String)

    suspend fun removeRecentSearch(query: String)

    suspend fun clearRecentSearches()
}