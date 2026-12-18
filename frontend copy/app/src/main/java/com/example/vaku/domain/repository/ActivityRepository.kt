package com.example.vaku.domain.repository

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

    /** Replaces all tags of one photo. Remembers when it was edited: the newest edit wins when the account is synced. */
    suspend fun setTags(id: Long, tags: List<String>)

    /** Renames a tag on every photo. If a photo already had the new name the two merge. */
    suspend fun renameTag(old: String, new: String)

    /** Removes a tag from every photo. */
    suspend fun deleteTag(tag: String)

    /** Photos whose tags still have to be sent to the account, with their tags (empty = all tags removed) and edit time. */
    suspend fun dirtyTagSnapshots(): List<TagSnapshot>

    /**
     * Merges what the account has into the phone: for each photo the NEWEST edit wins.
     *  - account newer  -> its tags replace the local ones (nothing left to send for this photo)
     *  - same time      -> already in sync
     *  - phone newer    -> kept, and (still) waiting to be sent
     */
    suspend fun applyRemoteTags(items: List<TagSnapshot>)

    /** Call after photos were permanently deleted from the device. */
    suspend fun forget(ids: Set<Long>)
}
