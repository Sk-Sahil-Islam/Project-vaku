package com.example.vaku.domain.repository

import com.example.vaku.domain.model.RemoteTags
import com.example.vaku.domain.model.Stamped
import com.example.vaku.domain.model.TagSnapshot
import kotlinx.coroutines.flow.Flow

/** Viewed / shared history, favorites and the Recently Deleted bin. */
interface ActivityRepository {
    /** Newest first. */
    val recentlyViewed: Flow<List<Stamped>>

    val recentlyShared: Flow<List<Stamped>>

    /** photo id -> time it was moved to Recently Deleted. */
    val trashed: Flow<Map<Long, Long>>

    val favorites: Flow<Set<Long>>

    /** photo id -> 1..5 stars. Photos without a rating are simply absent. */
    val ratings: Flow<Map<Long, Int>>

    /** photo id -> its tags, A to Z. Photos without tags are absent. */
    val tags: Flow<Map<Long, List<String>>>

    /** Photos whose tags changed on this phone and are not saved to the account yet (see TagSyncManager). */
    val tagsDirty: Flow<Set<Long>>

    suspend fun recordViewed(id: Long)

    suspend fun recordShared(ids: Collection<Long>)

    suspend fun moveToTrash(ids: Set<Long>)

    suspend fun restore(ids: Set<Long>)

    suspend fun setFavorite(ids: Set<Long>, favorite: Boolean)

    /** [stars] 1..5 sets the rating, 0 clears it. */
    suspend fun setRating(id: Long, stars: Int)

    /** Replaces all tags of one photo. Marks the photo to be sent to the account. */
    suspend fun setTags(id: Long, tags: List<String>)

    /** Renames a tag on every photo. If a photo already had the new name the two merge. */
    suspend fun renameTag(old: String, new: String)

    /** Removes a tag from every photo. */
    suspend fun deleteTag(tag: String)

    /** What [owner]'s account still has to receive (empty tags = all tags removed). */
    suspend fun pendingTagSnapshots(owner: String): List<TagSnapshot>

    /** Takes over what [owner]'s account has. An edit made here that is still waiting to be sent is kept. */
    suspend fun applyRemoteTags(owner: String, items: List<RemoteTags>)

    /** The photo's file changed: send its tags again, without replacing any the account already has. */
    suspend fun markTagsForResend(id: Long)

    /** Call after photos were permanently deleted from the device. */
    suspend fun forget(ids: Set<Long>)
}
