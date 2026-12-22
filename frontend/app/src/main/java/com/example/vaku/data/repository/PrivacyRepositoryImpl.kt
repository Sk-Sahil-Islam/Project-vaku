package com.example.vaku.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import com.example.vaku.domain.model.CustomCollection
import com.example.vaku.domain.repository.PrivacyRepository

private val Context.vakuDataStore by preferencesDataStore(name = "vaku_prefs")

/** Persists privacy choices (hidden albums / photos), collections, sync progress and recent searches on the device. */
@Singleton
class PrivacyRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
) : PrivacyRepository {
    private val store = context.vakuDataStore

    private val data = store.data.catch { emit(emptyPreferences()) }

    override val excludedAlbumIds: Flow<Set<Long>> = data
        .map { p -> (p[EXCLUDED_ALBUMS] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    override val hiddenPhotoIds: Flow<Set<Long>> = data
        .map { p -> (p[HIDDEN_PHOTOS] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    /**
     * Ids of the photos the backend currently has. Your future sync job is the only writer:
     *  - after a successful upload batch      -> markSynced(ids)
     *  - after the backend deletes photos     -> markUnsynced(ids)   (e.g. the user hid them)
     * The Collections screen compares this set with the photos that are allowed to be shared.
     */
    override val syncedPhotoIds: Flow<Set<Long>> = data
        .map { p -> (p[SYNCED_PHOTOS] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    override val recentSearches: Flow<List<String>> = data
        .map { p -> p[RECENT]?.split("\n")?.filter { it.isNotBlank() }.orEmpty() }
        .distinctUntilChanged()

    // ---- User collections ----

    /** Collections in creation order. */
    override val customCollections: Flow<List<CustomCollection>> = data
        .map { p -> parseCollections(p[COLLECTIONS]) }
        .distinctUntilChanged()

    /** collectionId -> ids of the photos in it. */
    override val collectionItems: Flow<Map<Long, Set<Long>>> = data
        .map { p ->
            (p[COLLECTION_ITEMS] ?: emptySet())
                .mapNotNull { entry ->
                    val i = entry.indexOf(':')
                    if (i < 0) null
                    else {
                        val c = entry.substring(0, i).toLongOrNull()
                        val ph = entry.substring(i + 1).toLongOrNull()
                        if (c != null && ph != null) c to ph else null
                    }
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { it.value.toSet() }
        }
        .distinctUntilChanged()

    // ---- Pinned albums / custom covers ----

    /**
     * Ids of the pinned albums / collections / smart lists, in the order they were pinned.
     * null = the user never touched pins, so the screen falls back to its defaults (Favorites, Screenshots).
     * An empty list = the user unpinned everything on purpose.
     */
    override val pinnedIds: Flow<List<Long>?> = data
        .map { p -> p[PINNED]?.split(',')?.mapNotNull { it.toLongOrNull() } }
        .distinctUntilChanged()

    /** albumId -> id of the photo the user picked as its cover. */
    override val albumCovers: Flow<Map<Long, Long>> = data
        .map { p ->
            (p[COVERS] ?: emptySet()).mapNotNull { entry ->
                val i = entry.indexOf(':')
                if (i < 0) null
                else {
                    val album = entry.substring(0, i).toLongOrNull()
                    val photo = entry.substring(i + 1).toLongOrNull()
                    if (album != null && photo != null) album to photo else null
                }
            }.toMap()
        }
        .distinctUntilChanged()

    /** [defaults] is what "never touched" means, so the first pin / unpin starts from it. */
    override suspend fun setPinned(id: Long, pinned: Boolean, defaults: List<Long>) {
        store.edit { p ->
            val current = p[PINNED]?.split(',')?.mapNotNull { it.toLongOrNull() } ?: defaults
            val updated = if (pinned) (current.filterNot { it == id } + id) else current.filterNot { it == id }
            p[PINNED] = updated.joinToString(",")
        }
    }

    /** [photoId] = null goes back to the automatic cover. */
    override suspend fun setAlbumCover(albumId: Long, photoId: Long?) {
        store.edit { p ->
            val kept = (p[COVERS] ?: emptySet()).filterNot { it.startsWith("$albumId:") }.toSet()
            p[COVERS] = if (photoId == null) kept else kept + "$albumId:$photoId"
        }
    }

    /** Returns the new collection's id. Ids are timestamps, so they never clash with MediaStore bucket ids (32-bit). */
    override suspend fun createCollection(name: String): Long {
        val id = System.currentTimeMillis()
        store.edit { p ->
            val list = parseCollections(p[COLLECTIONS]) + CustomCollection(id, cleanName(name))
            p[COLLECTIONS] = serializeCollections(list)
        }
        return id
    }

    override suspend fun renameCollection(id: Long, name: String) {
        store.edit { p ->
            val list = parseCollections(p[COLLECTIONS]).map { if (it.id == id) it.copy(name = cleanName(name)) else it }
            p[COLLECTIONS] = serializeCollections(list)
        }
    }

    override suspend fun deleteCollection(id: Long) {
        store.edit { p ->
            p[COLLECTIONS] = serializeCollections(parseCollections(p[COLLECTIONS]).filterNot { it.id == id })
            p[COLLECTION_ITEMS] = (p[COLLECTION_ITEMS] ?: emptySet()).filterNot { it.startsWith("$id:") }.toSet()
            p[COVERS] = (p[COVERS] ?: emptySet()).filterNot { it.startsWith("$id:") }.toSet()
            p[PINNED]?.let { raw -> p[PINNED] = raw.split(',').filterNot { it == id.toString() }.joinToString(",") }
        }
    }

    override suspend fun addToCollection(collectionId: Long, photoIds: Set<Long>) {
        if (photoIds.isEmpty()) return
        val entries = photoIds.map { "$collectionId:$it" }.toSet()
        store.edit { p -> p[COLLECTION_ITEMS] = (p[COLLECTION_ITEMS] ?: emptySet()) + entries }
    }

    override suspend fun removeFromCollection(collectionId: Long, photoIds: Set<Long>) {
        if (photoIds.isEmpty()) return
        val entries = photoIds.map { "$collectionId:$it" }.toSet()
        store.edit { p -> p[COLLECTION_ITEMS] = (p[COLLECTION_ITEMS] ?: emptySet()) - entries }
    }

    // ---- Albums / hidden photos ----

    override suspend fun setAlbumIncluded(albumId: Long, included: Boolean) {
        store.edit { p ->
            val current = p[EXCLUDED_ALBUMS] ?: emptySet()
            p[EXCLUDED_ALBUMS] = if (included) current - albumId.toString() else current + albumId.toString()
        }
    }

    override suspend fun setPhotoHidden(photoId: Long, hidden: Boolean) {
        store.edit { p ->
            val current = p[HIDDEN_PHOTOS] ?: emptySet()
            p[HIDDEN_PHOTOS] = if (hidden) current + photoId.toString() else current - photoId.toString()
        }
    }

    override suspend fun setAlbumsIncluded(albumIds: Set<Long>, included: Boolean) {
        if (albumIds.isEmpty()) return
        val ids = albumIds.map { it.toString() }.toSet()
        store.edit { p ->
            val current = p[EXCLUDED_ALBUMS] ?: emptySet()
            p[EXCLUDED_ALBUMS] = if (included) current - ids else current + ids
        }
    }

    override suspend fun setPhotosHidden(photoIds: Set<Long>, hidden: Boolean) {
        if (photoIds.isEmpty()) return
        val ids = photoIds.map { it.toString() }.toSet()
        store.edit { p ->
            val current = p[HIDDEN_PHOTOS] ?: emptySet()
            p[HIDDEN_PHOTOS] = if (hidden) current + ids else current - ids
        }
    }

    override suspend fun clearHiddenPhotos() {
        store.edit { it[HIDDEN_PHOTOS] = emptySet() }
    }

    // ---- Sync bookkeeping (called by your sync job once the backend exists) ----

    override suspend fun markSynced(photoIds: Set<Long>) {
        if (photoIds.isEmpty()) return
        val ids = photoIds.map { it.toString() }.toSet()
        store.edit { p -> p[SYNCED_PHOTOS] = (p[SYNCED_PHOTOS] ?: emptySet()) + ids }
    }

    override suspend fun markUnsynced(photoIds: Set<Long>) {
        if (photoIds.isEmpty()) return
        val ids = photoIds.map { it.toString() }.toSet()
        store.edit { p -> p[SYNCED_PHOTOS] = (p[SYNCED_PHOTOS] ?: emptySet()) - ids }
    }

    override suspend fun clearSynced() {
        store.edit { it.remove(SYNCED_PHOTOS) }
    }

    // ---- Recent searches ----

    override suspend fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        store.edit { p ->
            val current = p[RECENT]?.split("\n").orEmpty()
            val updated = (listOf(q) + current.filterNot { it.equals(q, ignoreCase = true) }).take(8)
            p[RECENT] = updated.joinToString("\n")
        }
    }

    override suspend fun removeRecentSearch(query: String) {
        store.edit { p ->
            val current = p[RECENT]?.split("\n").orEmpty()
            p[RECENT] = current.filterNot { it == query }.joinToString("\n")
        }
    }

    override suspend fun clearRecentSearches() {
        store.edit { it.remove(RECENT) }
    }

    // ---- helpers ----

    /** Stored as one line per collection: "<id>\t<name>". Tabs/newlines are stripped from names. */
    private fun cleanName(name: String) = name.replace('\t', ' ').replace('\n', ' ').trim().take(40)

    private fun parseCollections(raw: String?): List<CustomCollection> =
        raw?.lineSequence()?.mapNotNull { line ->
            val i = line.indexOf('\t')
            if (i < 0) null
            else line.substring(0, i).toLongOrNull()?.let { CustomCollection(it, line.substring(i + 1)) }
        }?.toList().orEmpty()

    private fun serializeCollections(list: List<CustomCollection>) =
        list.joinToString("\n") { "${it.id}\t${it.name}" }

    private companion object {
        val EXCLUDED_ALBUMS = stringSetPreferencesKey("excluded_albums")
        val HIDDEN_PHOTOS = stringSetPreferencesKey("hidden_photos")
        val SYNCED_PHOTOS = stringSetPreferencesKey("synced_photos")
        val RECENT = stringPreferencesKey("recent_searches")
        val COLLECTIONS = stringPreferencesKey("custom_collections")
        val PINNED = stringPreferencesKey("pinned_albums")                // "id,id,id" in pin order
        val COVERS = stringSetPreferencesKey("album_covers")              // "albumId:photoId"
        val COLLECTION_ITEMS = stringSetPreferencesKey("custom_collection_items") // "collectionId:photoId"
    }
}