package com.example.vaku.domain.repository

import com.example.vaku.domain.model.LabelProgress
import com.example.vaku.domain.model.MediaImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * What an on-device model (ML Kit image labeling) sees in each photo: "beach", "dog", "food". Search uses these
 * words, so photos can be found without anybody typing tags.
 *
 * Everything happens on the phone: no photo and no label ever leaves it.
 */
interface PhotoLabelRepository {

    /**
     * photo id -> its labels (the model's, with the user's changes), lower case, best first. Photos that have no label (yet) are absent. Grows while the
     * background work is still going through the gallery.
     */
    val labels: Flow<Map<Long, List<String>>>

    /** Photos whose labels the user has changed (so the app can offer to go back to the automatic ones). */
    val corrected: Flow<Set<Long>>

    /**
     * The user's own labels for one photo: whatever is in [labels] is what the photo shows from now on. A label the
     * model guessed wrong is left out, any other can be added, an empty list means "no label at all". The change
     * survives a new analysis of the photo.
     */
    suspend fun setLabels(mediaId: Long, labels: List<String>)

    /** Forgets the user's changes of one photo: it shows what the model found again. */
    suspend fun resetLabels(mediaId: Long)

    /** Progress of the first pass (and of later passes for new photos), for an "Indexing photos 340/2,000" bar. */
    val progress: StateFlow<LabelProgress>

    /**
     * Analyses every photo that has no up-to-date labels yet and returns when there is nothing left (or the model
     * keeps failing). Called by the WorkManager job, which keeps running while the screen is off; safe to call twice,
     * a second call waits for the first.
     */
    suspend fun labelPending()

    /**
     * Start the background work (only the first call does anything). [images] is the gallery the labels are made
     * for: new and changed photos are labelled newest first, photos that are gone lose their labels.
     */
    fun start(images: Flow<List<MediaImage>>)
}