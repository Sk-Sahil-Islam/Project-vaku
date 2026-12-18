package com.example.vaku.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.example.vaku.data.local.PhotoPlaceEntity
import com.example.vaku.data.local.PlaceDao
import com.example.vaku.data.local.PlaceNameEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.floor
import com.example.vaku.domain.model.GeoPoint
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.PlaceGroup
import com.example.vaku.domain.model.PlaceScan
import com.example.vaku.domain.model.placeId
import com.example.vaku.domain.repository.PlaceRepository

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
@Singleton
class PlaceRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: PlaceDao,
) : PlaceRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    private val _scan = MutableStateFlow(PlaceScan())
    override val scan: StateFlow<PlaceScan> = _scan.asStateFlow()

    private val _trigger = MutableStateFlow(0)

    /** Android 10+ hides the GPS tags of photos unless this permission is granted. */
    override fun hasLocationAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    /** Call once the permission was granted: reads the photos that were skipped before. */
    override fun rescan() { _trigger.value++ }

    /** Places, biggest first. Photos that are deleted from the phone are filtered out by the caller. */
    override val places: Flow<List<PlaceGroup>> = combine(dao.photosWithPlace(), dao.names()) { photos, names ->
        val nameByCell = names.associate { it.cell to it.name }
        photos
            .groupBy { nameByCell[it.cell]?.takeIf { n -> n.isNotBlank() } ?: UNNAMED }
            .map { (name, list) -> PlaceGroup(placeId(name), name, list.mapTo(HashSet()) { it.mediaId }) }
            .sortedByDescending { it.photoIds.size }
    }.distinctUntilChanged()

    /** Every photo with a GPS position and where it is. Photos deleted from the phone are filtered out by the caller. */
    override val photoLocations: Flow<Map<Long, GeoPoint>> = dao.photosWithPlace().map { rows ->
        val out = HashMap<Long, GeoPoint>(rows.size * 2)
        for (r in rows) {
            val lat = r.lat
            val lon = r.lon
            if (lat != null && lon != null) out[r.mediaId] = GeoPoint(lat, lon)
        }
        out as Map<Long, GeoPoint>
    }.distinctUntilChanged()

    /** Start the background work. [images] is the gallery; call from the app once. */
    @Synchronized
    override fun start(images: Flow<List<MediaImage>>) {
        if (started) return
        started = true
        scope.launch {
            combine(images, _trigger) { list, _ -> list }.collectLatest { list ->
                if (list.isEmpty()) return@collectLatest
                runCatching { reconcile(list) }
                runCatching { resolveNames() }
            }
        }
    }

    private suspend fun reconcile(images: List<MediaImage>) = coroutineScope {
        val known = dao.allMeta().associate { it.mediaId to it.dateModified }
        val live = images.mapTo(HashSet()) { it.id }
        val gone = known.keys.filter { it !in live }
        gone.chunked(500).forEach { dao.deletePhotos(it) }

        if (!hasLocationAccess()) return@coroutineScope
        val todo = images.filter { known[it.id] != it.dateModified }
        if (todo.isEmpty()) {
            _scan.value = PlaceScan()
            return@coroutineScope
        }

        _scan.value = PlaceScan(0, todo.size)
        var done = 0
        for (chunk in todo.chunked(64)) {
            ensureActive()
            val rows = chunk.chunked(16).map { part -> async { part.map(::readPosition) } }.awaitAll().flatten()
            dao.upsertPhotos(rows)

            val have = dao.knownCells().toHashSet()
            val fresh = rows
                .filter { it.cell != null && it.cell !in have }
                .distinctBy { it.cell }
                .map { PlaceNameEntity(it.cell!!, null, it.lat!!, it.lon!!, resolved = false) }
            if (fresh.isNotEmpty()) dao.insertNames(fresh)

            done += chunk.size
            _scan.value = PlaceScan(done, todo.size)
        }
        _scan.value = PlaceScan()
    }

    private fun readPosition(img: MediaImage): PhotoPlaceEntity {
        val latLon = runCatching {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.setRequireOriginal(img.uri) else img.uri
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).latLong }
        }.getOrNull()
        // (0,0) is what many cameras write when they had no fix: not a real place
        val ok = latLon != null && !(latLon[0] == 0.0 && latLon[1] == 0.0)
        return PhotoPlaceEntity(
            mediaId = img.id,
            dateModified = img.dateModified,
            cell = if (ok) cellOf(latLon!![0], latLon[1]) else null,
            lat = if (ok) latLon!![0] else null,
            lon = if (ok) latLon!![1] else null,
        )
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveNames() {
        if (!Geocoder.isPresent()) return
        val geocoder = Geocoder(context, Locale.getDefault())
        for (cell in dao.unresolved()) {
            val result = runCatching { geocoder.getFromLocation(cell.lat, cell.lon, 1)?.firstOrNull() }
            val address = result.getOrNull()
            if (result.isFailure) {
                // offline or the service is busy: try again on the next pass
                dao.upsertName(cell.copy(attempts = cell.attempts + 1))
                continue
            }
            val name = address?.let {
                it.locality ?: it.subAdminArea ?: it.adminArea ?: it.countryName
            }?.trim()?.takeIf { it.isNotEmpty() }
            dao.upsertName(cell.copy(name = name, resolved = true, attempts = cell.attempts + 1))
        }
    }

    private companion object {
        const val UNNAMED = "Unnamed place"
        const val CELL_DEGREES = 0.2   // ≈ 22 km

        fun cellOf(lat: Double, lon: Double) =
            "${floor(lat / CELL_DEGREES).toInt()}:${floor(lon / CELL_DEGREES).toInt()}"
    }
}