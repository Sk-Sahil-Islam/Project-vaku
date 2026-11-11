package com.example.vaku.data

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

private val Context.activityStore by preferencesDataStore(name = "vaku_activity")

data class Stamped(val id: Long, val at: Long)

/** Viewed / shared history, favorites and the Recently Deleted bin. */
@Singleton
class ActivityRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val store = context.activityStore
    private val data = store.data.catch { emit(emptyPreferences()) }

    /** Newest first. */
    val recentlyViewed: Flow<List<Stamped>> = data.map { parseList(it[VIEWED]) }.distinctUntilChanged()
    val recentlyShared: Flow<List<Stamped>> = data.map { parseList(it[SHARED]) }.distinctUntilChanged()

    /** photo id -> time it was moved to Recently Deleted. */
    val trashed: Flow<Map<Long, Long>> = data
        .map { p -> (p[TRASHED] ?: emptySet()).mapNotNull { parseEntry(it) }.associate { it.id to it.at } }
        .distinctUntilChanged()

    val favorites: Flow<Set<Long>> = data
        .map { p -> (p[FAVORITES] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet() }
        .distinctUntilChanged()

    /** photo id -> 1..5 stars. Photos without a rating are simply absent. */
    val ratings: Flow<Map<Long, Int>> = data
        .map { p -> (p[RATINGS] ?: emptySet()).mapNotNull { parseRating(it) }.toMap() }
        .distinctUntilChanged()

    suspend fun recordViewed(id: Long) = push(VIEWED, listOf(id), 60)

    suspend fun recordShared(ids: Collection<Long>) = push(SHARED, ids, 100)

    suspend fun moveToTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        store.edit { p ->
            val now = System.currentTimeMillis()
            val current = p[TRASHED] ?: emptySet()
            val already = current.mapNotNull { parseEntry(it)?.id }.toSet()
            p[TRASHED] = current + ids.filter { it !in already }.map { "$it:$now" }
        }
    }

    suspend fun restore(ids: Set<Long>) {
        if (ids.isEmpty()) return
        store.edit { p ->
            p[TRASHED] = (p[TRASHED] ?: emptySet())
                .filter { (parseEntry(it)?.id ?: Long.MIN_VALUE) !in ids }
                .toSet()
        }
    }

    suspend fun setFavorite(ids: Set<Long>, favorite: Boolean) {
        if (ids.isEmpty()) return
        val s = ids.map { it.toString() }.toSet()
        store.edit { p ->
            val current = p[FAVORITES] ?: emptySet()
            p[FAVORITES] = if (favorite) current + s else current - s
        }
    }

    /** [stars] 1..5 sets the rating, 0 clears it. */
    suspend fun setRating(id: Long, stars: Int) {
        store.edit { p ->
            val others = (p[RATINGS] ?: emptySet()).filter { parseRating(it)?.first != id }.toSet()
            p[RATINGS] = if (stars in 1..5) others + "$id:$stars" else others
        }
    }

    /** Call after photos were permanently deleted from the device. */
    suspend fun forget(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val s = ids.map { it.toString() }.toSet()
        store.edit { p ->
            p[TRASHED] = (p[TRASHED] ?: emptySet())
                .filter { (parseEntry(it)?.id ?: Long.MIN_VALUE) !in ids }
                .toSet()
            p[FAVORITES] = (p[FAVORITES] ?: emptySet()) - s
            p[RATINGS] = (p[RATINGS] ?: emptySet()).filter { parseRating(it)?.first !in ids }.toSet()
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
    }
}