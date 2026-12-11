package com.example.vaku.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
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
import com.example.vaku.core.util.cleanTags
import com.example.vaku.domain.model.Stamped
import com.example.vaku.domain.model.TagSnapshot
import com.example.vaku.domain.repository.ActivityRepository

private val Context.activityStore by preferencesDataStore(name = "vaku_activity")

/** Viewed / shared history, favorites and the Recently Deleted bin. */
@Singleton
class ActivityRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
) : ActivityRepository {
    private val store = context.activityStore
    private val data = store.data.catch { emit(emptyPreferences()) }

    /** Newest first. */
    override val recentlyViewed: Flow<List<Stamped>> = data.map { parseList(it[VIEWED]) }.distinctUntilChanged()
    override val recentlyShared: Flow<List<Stamped>> = data.map { parseList(it[SHARED]) }.distinctUntilChanged()

    /** photo id -> time it was moved to Recently Deleted. */
    override val trashed: Flow<Map<Long, Long>> = data
        .map { p -> (p[TRASHED] ?: emptySet()).mapNotNull { parseEntry(it) }.associate { it.id to it.at } }
        .distinctUntilChanged()

    override val favorites: Flow<Set<Long>> = data
        .map { p -> (p[FAVORITES] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    /** photo id -> 1..5 stars. Photos without a rating are simply absent. */
    override val ratings: Flow<Map<Long, Int>> = data
        .map { p -> (p[RATINGS] ?: emptySet()).mapNotNull { parseRating(it) }.toMap() }
        .distinctUntilChanged()

    /** photo id -> its tags, A to Z. Photos without tags are absent. */
    override val tags: Flow<Map<Long, List<String>>> = data
        .map { p -> readTags(p[TAGS]) }
        .distinctUntilChanged()

    /** Photos whose tags changed on this phone and are not saved to the account yet (see TagSyncManager). */
    override val tagsDirty: Flow<Set<Long>> = data
        .map { p -> (p[TAG_DIRTY] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    override suspend fun recordViewed(id: Long) = push(VIEWED, listOf(id), 60)

    override suspend fun recordShared(ids: Collection<Long>) = push(SHARED, ids, 100)

    override suspend fun moveToTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        store.edit { p ->
            val now = System.currentTimeMillis()
            val current = p[TRASHED] ?: emptySet()
            val already = current.mapNotNull { parseEntry(it)?.id }.toSet()
            p[TRASHED] = current + ids.filter { it !in already }.map { "$it:$now" }
        }
    }

    override suspend fun restore(ids: Set<Long>) {
        if (ids.isEmpty()) return
        store.edit { p ->
            p[TRASHED] = (p[TRASHED] ?: emptySet())
                .filter { (parseEntry(it)?.id ?: Long.MIN_VALUE) !in ids }
                .toSet()
        }
    }

    override suspend fun setFavorite(ids: Set<Long>, favorite: Boolean) {
        if (ids.isEmpty()) return
        val s = ids.map { it.toString() }.toSet()
        store.edit { p ->
            val current = p[FAVORITES] ?: emptySet()
            p[FAVORITES] = if (favorite) current + s else current - s
        }
    }

    /** [stars] 1..5 sets the rating, 0 clears it. */
    override suspend fun setRating(id: Long, stars: Int) {
        store.edit { p ->
            val others = (p[RATINGS] ?: emptySet()).filter { parseRating(it)?.first != id }.toSet()
            p[RATINGS] = if (stars in 1..5) others + "$id:$stars" else others
        }
    }

    /** Replaces all tags of one photo. Remembers when it was edited: the newest edit wins when the account is synced. */
    override suspend fun setTags(id: Long, tags: List<String>) {
        val clean = cleanTags(tags)
        store.edit { p ->
            val st = TagState.load(p)
            if ((st.tags[id] ?: emptyList()) == clean) return@edit
            st.put(id, clean, System.currentTimeMillis(), dirty = true)
            st.save(p)
        }
    }

    /** Renames a tag on every photo. If a photo already had the new name the two merge. */
    override suspend fun renameTag(old: String, new: String) {
        val target = cleanTags(listOf(new)).firstOrNull() ?: return
        store.edit { p ->
            val st = TagState.load(p)
            val now = System.currentTimeMillis()
            for ((id, list) in st.tags.toMap()) {
                if (list.none { it.equals(old, ignoreCase = true) }) continue
                st.put(id, cleanTags(list.map { if (it.equals(old, ignoreCase = true)) target else it }), now, dirty = true)
            }
            st.save(p)
        }
    }

    /** Removes a tag from every photo. */
    override suspend fun deleteTag(tag: String) {
        store.edit { p ->
            val st = TagState.load(p)
            val now = System.currentTimeMillis()
            for ((id, list) in st.tags.toMap()) {
                if (list.none { it.equals(tag, ignoreCase = true) }) continue
                st.put(id, list.filterNot { it.equals(tag, ignoreCase = true) }, now, dirty = true)
            }
            st.save(p)
        }
    }

    /** Photos whose tags still have to be sent to the account, with their tags (empty = all tags removed) and edit time. */
    override suspend fun dirtyTagSnapshots(): List<TagSnapshot> {
        val p = data.first()
        val st = TagState.load(p)
        return st.dirty.map { id -> TagSnapshot(id, st.tags[id].orEmpty(), st.stamps[id] ?: 0L) }
    }

    /**
     * Merges what the account has into the phone: for each photo the NEWEST edit wins.
     *  - account newer  -> its tags replace the local ones (nothing left to send for this photo)
     *  - same time      -> already in sync
     *  - phone newer    -> kept, and (still) waiting to be sent
     */
    override suspend fun applyRemoteTags(items: List<TagSnapshot>) {
        if (items.isEmpty()) return
        store.edit { p ->
            val st = TagState.load(p)
            for (r in items) {
                val local = st.stamps[r.id] ?: 0L
                when {
                    r.stamp > local -> st.put(r.id, cleanTags(r.tags), r.stamp, dirty = false)
                    r.stamp == local -> st.dirty.remove(r.id)
                    else -> st.dirty.add(r.id)
                }
            }
            st.save(p)
        }
    }

    /** Everything about the tags of this phone in memory, so one batch of changes is written once. */
    private class TagState(
        val tags: MutableMap<Long, List<String>>,
        val stamps: MutableMap<Long, Long>,
        val dirty: MutableSet<Long>,
    ) {
        fun put(id: Long, list: List<String>, stamp: Long, dirty: Boolean) {
            if (list.isEmpty()) tags.remove(id) else tags[id] = list
            stamps[id] = stamp
            if (dirty) this.dirty.add(id) else this.dirty.remove(id)
        }

        fun save(p: MutablePreferences) {
            p[TAGS] = tags.flatMap { (id, list) -> list.map { "$id:$it" } }.toSet()
            p[TAG_STAMPS] = stamps.map { (id, at) -> "$id:$at" }.toSet()
            p[TAG_DIRTY] = dirty.map { it.toString() }.toSet()
        }

        companion object {
            fun load(p: Preferences) = TagState(
                tags = readTagsOf(p[TAGS]).toMutableMap(),
                stamps = (p[TAG_STAMPS] ?: emptySet()).mapNotNull { e ->
                    val i = e.indexOf(':')
                    val id = e.substring(0, i.coerceAtLeast(0)).toLongOrNull()
                    val at = e.substring(i + 1).toLongOrNull()
                    if (i < 0 || id == null || at == null) null else id to at
                }.toMap().toMutableMap(),
                dirty = (p[TAG_DIRTY] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toMutableSet(),
            )
        }
    }

    /** Call after photos were permanently deleted from the device. */
    override suspend fun forget(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val s = ids.map { it.toString() }.toSet()
        store.edit { p ->
            p[TRASHED] = (p[TRASHED] ?: emptySet())
                .filter { (parseEntry(it)?.id ?: Long.MIN_VALUE) !in ids }
                .toSet()
            p[FAVORITES] = (p[FAVORITES] ?: emptySet()) - s
            p[RATINGS] = (p[RATINGS] ?: emptySet()).filter { parseRating(it)?.first !in ids }.toSet()
            p[TAGS] = (p[TAGS] ?: emptySet()).filter { parseTag(it)?.first !in ids }.toSet()
            p[TAG_STAMPS] = (p[TAG_STAMPS] ?: emptySet()).filter { it.substringBefore(':').toLongOrNull() !in ids }.toSet()
            p[TAG_DIRTY] = (p[TAG_DIRTY] ?: emptySet()) - s
            p[VIEWED] = serialize(parseList(p[VIEWED]).filter { it.id !in ids })
            p[SHARED] = serialize(parseList(p[SHARED]).filter { it.id !in ids })
        }
    }

    private suspend fun push(key: androidx.datastore.preferences.core.Preferences.Key<String>, ids: Collection<Long>, max: Int) {
        if (ids.isEmpty()) return
        store.edit { p ->
            val now = System.currentTimeMillis()
            val fresh = ids.map { Stamped(it, now) }
            val old = parseList(p[key]).filter { it.id !in ids }
            p[key] = serialize((fresh + old).take(max))
        }
    }

    private fun parseEntry(entry: String): Stamped? {
        val i = entry.indexOf(':')
        if (i < 0) return null
        val id = entry.substring(0, i).toLongOrNull() ?: return null
        val at = entry.substring(i + 1).toLongOrNull() ?: return null
        return Stamped(id, at)
    }

    private fun parseTag(entry: String): Pair<Long, String>? {
        val i = entry.indexOf(':')
        if (i < 0) return null
        val id = entry.substring(0, i).toLongOrNull() ?: return null
        val tag = entry.substring(i + 1).takeIf { it.isNotBlank() } ?: return null
        return id to tag
    }

    private fun readTags(raw: Set<String>?): Map<Long, List<String>> = readTagsOf(raw)

    private fun parseRating(entry: String): Pair<Long, Int>? {
        val i = entry.indexOf(':')
        if (i < 0) return null
        val id = entry.substring(0, i).toLongOrNull() ?: return null
        val stars = entry.substring(i + 1).toIntOrNull()?.takeIf { it in 1..5 } ?: return null
        return id to stars
    }

    private fun parseList(raw: String?): List<Stamped> =
        raw?.lineSequence()?.mapNotNull { parseEntry(it) }?.toList().orEmpty()

    private fun serialize(list: List<Stamped>) = list.joinToString("\n") { "${it.id}:${it.at}" }

    private companion object {
        val VIEWED = stringPreferencesKey("recently_viewed")
        val SHARED = stringPreferencesKey("recently_shared")
        val TRASHED = stringSetPreferencesKey("trashed")
        val FAVORITES = stringSetPreferencesKey("favorites")
        val RATINGS = stringSetPreferencesKey("ratings")
        val TAGS = stringSetPreferencesKey("tags")
        /** photo id -> when its tags were last edited (ms), as "id:ms". Kept even when all tags were removed. */
        val TAG_STAMPS = stringSetPreferencesKey("tag_stamps")
        /** Photo ids whose tags still have to be sent to the account. */
        val TAG_DIRTY = stringSetPreferencesKey("tag_dirty")

        private fun readTagsOf(raw: Set<String>?): Map<Long, List<String>> =
            (raw ?: emptySet()).mapNotNull { e ->
                val i = e.indexOf(':')
                val id = if (i < 0) null else e.substring(0, i).toLongOrNull()
                val tag = if (i < 0) null else e.substring(i + 1).takeIf { it.isNotBlank() }
                if (id == null || tag == null) null else id to tag
            }.groupBy({ it.first }, { it.second }).mapValues { (_, list) -> cleanTags(list) }
    }
}