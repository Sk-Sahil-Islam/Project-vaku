package com.example.vaku.domain.model

/** A group of photos taken in the same area. [id] is stable, so an open Place survives app restarts. */
data class PlaceGroup(val id: Long, val name: String, val photoIds: Set<Long>)

/** Where one photo was taken. */
data class GeoPoint(val lat: Double, val lon: Double)

/** How far the background read of photo locations has got. */
data class PlaceScan(val done: Int = 0, val total: Int = 0) {
    val running: Boolean get() = done < total
}

/** Places live far away from MediaStore bucket ids (32 bit) and the smart-list ids (near Long.MIN_VALUE). */
const val PLACE_ID_BASE = 1L shl 40

fun placeId(name: String): Long = PLACE_ID_BASE + (name.lowercase().hashCode().toLong() and 0x7fffffffL)

fun isPlaceId(id: Long) = id >= PLACE_ID_BASE && id < PLACE_ID_BASE + (1L shl 31)