package com.example.vaku.domain.repository

import com.example.vaku.domain.model.GeoPoint
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.PlaceGroup
import com.example.vaku.domain.model.PlaceScan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Builds the "Places" collections from the GPS position stored in each photo's EXIF.
 *
 *  1. every photo that hasn't been read yet gets its EXIF read once (cached in places.db),
 *  2. positions are snapped to a ~20 km grid, so a trip becomes one place instead of hundreds,
 *  3. one geocoder lookup per grid cell turns the position into a name ("Goa", "Mumbai"),
 *  4. cells that got the same name are merged.
 *
 * Nothing leaves the phone except the geocoder lookup (one coordinate per cell, never a photo).
 */
interface PlaceRepository {
    val scan: StateFlow<PlaceScan>

    /** Android 10+ hides the GPS tags of photos unless this permission is granted. */
    fun hasLocationAccess(): Boolean

    /** Call once the permission was granted: reads the photos that were skipped before. */
    fun rescan()

    /** Places, biggest first. Photos that are deleted from the phone are filtered out by the caller. */
    val places: Flow<List<PlaceGroup>>

    /** Photo id -> where it was taken, for every photo that has a GPS position. Used by the Map smart list. */
    val photoLocations: Flow<Map<Long, GeoPoint>>

    /** Start the background work. [images] is the gallery; call from the app once. */
    fun start(images: Flow<List<MediaImage>>)
}