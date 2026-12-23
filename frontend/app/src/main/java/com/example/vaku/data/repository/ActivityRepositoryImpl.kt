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
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.domain.model.RemoteTags
import com.example.vaku.domain.model.Stamped
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import com.example.vaku.domain.model.TagSnapshot
import com.example.vaku.domain.repository.ActivityRepository

private val Context.activityStore by preferencesDataStore(name = "vaku_activity")

/** Viewed / shared history, favorites and the Recently Deleted bin. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ActivityRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val pref: VakuPref,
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

    /** Whose tags are on screen: the signed-in account, or the guest. */
    private val owner: Flow<String> = pref.observeUserId().map { it ?: GUEST }.distinctUntilChanged()

    private suspend fun currentOwner() = pref.getUserId() ?: GUEST

    /** photo id -> its tags, A to Z. Photos without tags are absent. */
    override val tags: Flow<Map<Long, List<String>>> = owner
        .flatMapLatest { who ->
            editTags(who) {}
            data.map { p -> readTagsOf(p[tagsKey(who)]) }
        }
        .distinctUntilChanged()

    /** Photos whose tags still have to be sent to the account (see TagSyncManager). */
    override val tagsDirty: Flow<Set<Long>> = owner
        .flatMapLatest { who ->
            data.map { p ->
                ((p[dirtyKey(who)] ?: emptySet()) + (p[resendKey(who)] ?: emptySet()))
                    .mapNotNull { it.toLongOrNull() }.toSet()
            }
        }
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

    /** Replaces all tags of one photo and marks it to be sent to the account. */
    override suspend fun setTags(id: Long, tags: List<String>) {
        val clean = cleanTags(tags)
        editTags(currentOwner()) { st ->
            if ((st.tags[id] ?: emptyList()) != clean) st.edit(id, clean)
        }
    }

    /** Renames a tag on every photo. If a photo already had the new name the two merge. */
    override suspend fun renameTag(old: String, new: String) {
        val target = cleanTags(listOf(new)).firstOrNull() ?: return
        editTags(currentOwner()) { st ->
            for ((id, list) in st.tags.toMap()) {
                if (list.none { it.equals(old, ignoreCase = true) }) continue
                st.edit(id, cleanTags(list.map { if (it.equals(old, ignoreCase = true)) target else it }))
            }
        }
    }

    /** Removes a tag from every photo. */
    override suspend fun deleteTag(tag: String) {
        editTags(currentOwner()) { st ->
            for ((id, list) in st.tags.toMap()) {
                if (list.none { it.equals(tag, ignoreCase = true) }) continue
                st.edit(id, list.filterNot { it.equals(tag, ignoreCase = true) })
            }
        }
    }

    override suspend fun pendingTagSnapshots(owner: String): List<TagSnapshot> {
        var pending = emptyList<TagSnapshot>()
        editTags(owner) { st ->
            pending = (st.dirty + st.resend).map { id ->
                TagSnapshot(id, st.tags[id].orEmpty(), st.stamps[id] ?: 0L, onlyIfMissing = id !in st.dirty)
            }
        }
        return pending
    }

    override suspend fun applyRemoteTags(owner: String, items: List<RemoteTags>) {
        if (items.isEmpty()) return
        editTags(owner) { st ->
            for (r in items) {
                val take = if (r.sentStamp != null) {
                    // The answer to our own edit. Edited again while it was on its way: send that one next
                    (st.stamps[r.id] ?: 0L) == r.sentStamp
                } else {
                    r.id !in st.dirty && r.version >= (st.versions[r.id] ?: 0L)
                }
                st.versions[r.id] = maxOf(r.version, st.versions[r.id] ?: 0L)
                if (take) st.put(r.id, cleanTags(r.tags))
            }
        }
    }

    override suspend fun markTagsForResend(id: Long) {
        editTags(currentOwner()) { st ->
            if (id in st.stamps && id !in st.dirty) st.resend.add(id)
        }
    }

    /** Every tag change goes through here, so older data is moved to its owner first. */
    private suspend fun editTags(owner: String, block: (TagState) -> Unit) {
        store.edit { p ->
            moveOldTags(p, owner)
            val st = TagState.load(p, owner)
            if (owner != GUEST) adoptGuestTags(p, st)
            block(st)
            st.save(p, owner)
        }
    }

    /** Tags saved before they were kept per account go to whoever is using the app at the first run after the update. */
    private fun moveOldTags(p: MutablePreferences, owner: String) {
        for ((old, new) in listOf(
            OLD_TAGS to tagsKey(owner), OLD_STAMPS to stampsKey(owner), OLD_DIRTY to dirtyKey(owner),
        )) {
            val value = p[old] ?: continue
            p[new] = (p[new] ?: emptySet()) + value
            p.remove(old)
        }
    }

    /**
     * Tags added while signed out move into the account that signs in. They never replace tags the account already
     * has for a photo, neither here nor on the server.
     */
    private fun adoptGuestTags(p: MutablePreferences, account: TagState) {
        val guest = TagState.load(p, GUEST)
        if (guest.stamps.isEmpty()) return
        for ((id, list) in guest.tags) {
            if (id in account.stamps) continue
            account.put(id, list)
            account.stamps[id] = guest.stamps[id] ?: 0L
            account.resend.add(id)
        }
        for (key in listOf(tagsKey(GUEST), stampsKey(GUEST), dirtyKey(GUEST), resendKey(GUEST), versionsKey(GUEST))) {
            p.remove(key)
        }
    }

    /** The tags of one owner in memory, so one batch of changes is written once. */
    private class TagState(
        val tags: MutableMap<Long, List<String>>,
        val stamps: MutableMap<Long, Long>,
        val versions: MutableMap<Long, Long>,
        val dirty: MutableSet<Long>,
        val resend: MutableSet<Long>,
    ) {
        /** A change made on this phone. */
        fun edit(id: Long, list: List<String>) {
            put(id, list)
            stamps[id] = maxOf(System.currentTimeMillis(), (stamps[id] ?: 0L) + 1)
            dirty.add(id)
        }

        /** Sets the tags, with nothing left to send. */
        fun put(id: Long, list: List<String>) {
            if (list.isEmpty()) tags.remove(id) else tags[id] = list
            if (id !in stamps) stamps[id] = 0L
            dirty.remove(id)
            resend.remove(id)
        }

        fun save(p: MutablePreferences, owner: String) {
            p[tagsKey(owner)] = tags.flatMap { (id, list) -> list.map { "$id:$it" } }.toSet()
            p[stampsKey(owner)] = stamps.map { (id, at) -> "$id:$at" }.toSet()
            p[versionsKey(owner)] = versions.map { (id, v) -> "$id:$v" }.toSet()
            p[dirtyKey(owner)] = dirty.map { it.toString() }.toSet()
            p[resendKey(owner)] = resend.map { it.toString() }.toSet()
        }

        companion object {
            private fun numbers(raw: Set<String>?): MutableMap<Long, Long> = (raw ?: emptySet()).mapNotNull { e ->
                val id = e.substringBefore(':').toLongOrNull()
                val n = e.substringAfter(':', "").toLongOrNull()
                if (id == null || n == null) null else id to n
            }.toMap().toMutableMap()

            private fun ids(raw: Set<String>?): MutableSet<Long> =
                (raw ?: emptySet()).mapNotNull { it.toLongOrNull() }.toMutableSet()

            fun load(p: Preferences, owner: String) = TagState(
                tags = readTagsOf(p[tagsKey(owner)]).toMutableMap(),
                stamps = numbers(p[stampsKey(owner)]),
                versions = numbers(p[versionsKey(owner)]),
                dirty = ids(p[dirtyKey(owner)]),
                resend = ids(p[resendKey(owner)]),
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
            // The files are gone, so drop their tag entries for every account on this phone
            for (key in p.asMap().keys.map { it.name }.filter { it == "tags" || it.startsWith("tags_") || it.startsWith("tag_") }) {
                val k = stringSetPreferencesKey(key)
                p[k] = (p[k] ?: emptySet()).filter { it.substringBefore(':').toLongOrNull() !in ids }.toSet()
            }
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
        // Where tags were kept before they were per account
        val OLD_TAGS = stringSetPreferencesKey("tags")
        val OLD_STAMPS = stringSetPreferencesKey("tag_stamps")
        val OLD_DIRTY = stringSetPreferencesKey("tag_dirty")

        const val GUEST = "guest"

        fun tagsKey(owner: String) = stringSetPreferencesKey("tags_$owner")
        fun stampsKey(owner: String) = stringSetPreferencesKey("tag_stamps_$owner")
        fun versionsKey(owner: String) = stringSetPreferencesKey("tag_versions_$owner")
        fun dirtyKey(owner: String) = stringSetPreferencesKey("tag_dirty_$owner")
        fun resendKey(owner: String) = stringSetPreferencesKey("tag_resend_$owner")

        private fun readTagsOf(raw: Set<String>?): Map<Long, List<String>> =
            (raw ?: emptySet()).mapNotNull { e ->
                val i = e.indexOf(':')
                val id = if (i < 0) null else e.substring(0, i).toLongOrNull()
                val tag = if (i < 0) null else e.substring(i + 1).takeIf { it.isNotBlank() }
                if (id == null || tag == null) null else id to tag
            }.groupBy({ it.first }, { it.second }).mapValues { (_, list) -> cleanTags(list) }
    }
}