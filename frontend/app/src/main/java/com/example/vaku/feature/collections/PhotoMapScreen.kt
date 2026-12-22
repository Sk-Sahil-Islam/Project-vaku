package com.example.vaku.feature.collections

import androidx.compose.foundation.shape.CircleShape
import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.ui.components.HeaderContainer
import com.example.vaku.ui.components.rememberHeaderEstimatePx
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.vaku.R
import com.example.vaku.domain.model.GeoPoint
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.PlaceScan
import com.example.vaku.feature.viewer.LibraryPhotoViewer
import com.example.vaku.ui.components.EmptyArt
import com.example.vaku.ui.components.EmptyArtCanvas
import com.example.vaku.ui.components.GlassIconButton
import com.example.vaku.ui.components.MediaThumbnail
import com.example.vaku.ui.selection.HideBottomBarWhile
import com.example.vaku.ui.theme.Mint
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/** Same free OpenStreetMap tiles as the "Set location" map (see LocationMapPicker). No account or key needed. */
private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/** Credit text OpenFreeMap and OpenStreetMap ask to be shown with the map. */
private const val MAP_CREDIT_TEXT = "OpenFreeMap © OpenMapTiles Data from OpenStreetMap"

/** The world is 512 dp wide at zoom 0 and doubles with every zoom step. */
private const val WORLD_DP = 512.0

/** Photos closer together than this (on screen) share one bubble. */
private const val CLUSTER_CELL_DP = 76.0

private const val MIN_ZOOM = 1.0
private const val MAX_ZOOM = 19.0

/** Space kept around the country when the map first frames it. */
private const val FRAME_PADDING_DP = 16.0

// ───────────────────────────── The screen ─────────────────────────────

/**
 * The "Map" smart list: every photo that has a GPS position, on a map.
 *
 * Photos taken close together are grouped into one bubble (a thumbnail of the newest one, with the number of photos).
 * Zoom in and a bubble falls apart into smaller ones. Tapping a bubble opens all of its photos in the photo viewer,
 * the same way a day in the Home calendar does.
 *
 * The map first opens on the country the person is in (phone network, then the last known position, then the SIM and
 * language), so someone in Mumbai starts on India.
 */
@Composable
internal fun PhotoMapScreen(
    hazeState: HazeState,
    dark: Boolean,
    bottomInset: Dp,
    photos: List<MediaImage>,
    locations: Map<Long, GeoPoint>,
    scan: PlaceScan,
    locationAccess: Boolean,
    onAllowLocation: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    // The map is full screen: the tab bar stays out of the way for as long as it is open
    HideBottomBarWhile(true)

    // Only photos that have a position, with their spot on the flat world map worked out once
    val points = remember(photos, locations) {
        photos.mapNotNull { p -> locations[p.id]?.let { MapPhoto(p, it.lat, it.lon) } }
    }
    var openPhotos by remember { mutableStateOf<List<MediaImage>?>(null) }

    val headerEstimate = rememberHeaderEstimatePx()
    var headerPx by remember { mutableIntStateOf(headerEstimate) }
    val headerHeight = with(density) { headerPx.toDp() }
    // The map runs under the header and to the bottom edge. The tab bar is hidden here, so only the system navigation
    // bar is left at the bottom (using it rather than [bottomInset] means nothing shifts while the tab bar slides away).
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val navBottom = with(density) { navBottomPx.toDp() }

    // ── the map ──
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableDoubleStateOf(2.0) }
    var cameraTick by remember { mutableIntStateOf(0) }   // bumps whenever the camera moves
    var userMoved by remember { mutableStateOf(false) }

    // Same background as the Home screen, also shown while the map tiles are still loading (no black flash)
    val backgroundArgb = MaterialTheme.colorScheme.background.toArgb()
    val mapView = remember {
        MapLibre.getInstance(context)
        // textureMode: draw the map as a normal view, so the bubbles and panels are always drawn on top of it
        MapView(
            context,
            MapLibreMapOptions.createFromAttributes(context)
                .textureMode(true)
                .foregroundLoadColor(backgroundArgb),
        ).apply {
            setBackgroundColor(backgroundArgb)
            onCreate(null)
        }
    }

    DisposableEffect(mapView) {
        mapView.getMapAsync { m ->
            m.setStyle(MAP_STYLE_URL)
            m.setMinZoomPreference(MIN_ZOOM)
            m.setMaxZoomPreference(MAX_ZOOM)
            m.uiSettings.apply {
                isLogoEnabled = false          // the credit is drawn by this screen instead
                isAttributionEnabled = false
                isCompassEnabled = false
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
            }
            m.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) userMoved = true
            }
            m.addOnCameraMoveListener { zoom = m.cameraPosition.zoom; cameraTick++ }
            m.addOnCameraIdleListener { zoom = m.cameraPosition.zoom; cameraTick++ }
            map = m
        }
        onDispose { map = null }
    }

    // MapView needs to be told about the screen's lifecycle
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(mapView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        if (lifecycleOwner != null) {
            // an observer added to a running screen is caught up (start, resume) straight away
            lifecycleOwner.lifecycle.addObserver(observer)
        } else {
            mapView.onStart(); mapView.onResume()
        }
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    // First frame: the person's country. It is framed at once from the phone network / SIM / language, then, if the
    // last known position says the person is somewhere else, the camera glides there (unless they already moved it).
    var framed by remember { mutableStateOf(false) }
    LaunchedEffect(map, mapSize) {
        val m = map ?: return@LaunchedEffect
        if (framed || mapSize.width == 0 || mapSize.height == 0) return@LaunchedEffect
        framed = true
        // The map fills the whole screen, so tell it where the visible part is: the header and the nav bar cover the rest
        m.setPadding(0, headerPx, 0, navBottomPx)
        val visible = IntSize(mapSize.width, (mapSize.height - headerPx - navBottomPx).coerceAtLeast(1))
        val quick = quickCountryCode(context)
        m.cameraPosition = cameraFor(quick, visible, density.density)
        zoom = m.cameraPosition.zoom
        cameraTick++

        val real = detectCountryCode(context)
        if (real != null && real != quick && !userMoved) {
            m.animateCamera(CameraUpdateFactory.newCameraPosition(cameraFor(real, visible, density.density)), 700)
        }
    }

    // ── bubbles ──
    // Groups are rebuilt when the zoom crosses a whole step. The old groups stay up until the new ones are ready.
    val bucket by remember { derivedStateOf { floor(zoom + 0.5).toInt().coerceIn(0, MAX_ZOOM.toInt()) } }
    val clusters by produceState(emptyList<MapCluster>(), points, bucket) {
        value = withContext(Dispatchers.Default) { buildClusters(points, bucket) }
    }
    // Only the bubbles that are on screen are placed (a few dozen at most), every time the camera moves
    val placed = remember(clusters, cameraTick, map, mapSize) {
        val m = map
        if (m == null || mapSize.width == 0 || clusters.isEmpty()) emptyList() else projectVisible(m, clusters, mapSize)
    }

    Box(Modifier.fillMaxSize()) {
        // Plain screen background like the Home screen (no colour glow). The map is drawn INSIDE the haze source, so
        // the header blurs the map exactly the way Home's header blurs the photos.
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .background(MaterialTheme.colorScheme.background)
                .onSizeChanged { mapSize = it },
        ) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            for (p in placed) {
                key(p.cluster.id) {
                    MapBubble(p.cluster, p.x, p.y) { openPhotos = p.cluster.photos }
                }
            }

            // Everything that must not hide under the header or the nav bar lives in the visible area
            Box(Modifier.fillMaxSize().padding(top = headerHeight, bottom = navBottom)) {
                if (scan.running) {
                    MapPill(
                        "Finding where your photos were taken… ${scan.done}/${scan.total}",
                        Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    )
                }

                if (points.isEmpty() && !scan.running) {
                    EmptyMapCard(locationAccess, onAllowLocation, Modifier.align(Alignment.Center))
                }

                Text(
                    MAP_CREDIT_TEXT,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .background(Color.White.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }

        // Sibling of the haze source, NOT a child: the very same header (and blur) as Home and Collections
        HeaderContainer(
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { headerPx = it.height },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(R.drawable.rounded_arrow_back_ios_24, "Back", dark, onBack)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Map",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        if (points.size == 1) "1 photo" else "%,d photos".format(points.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }

    // All the photos of the tapped bubble, newest first, with the strip of thumbnails like a day in the calendar
    openPhotos?.let { list ->
        LibraryPhotoViewer(
            photos = list,
            startIndex = 0,
            filmstrip = true,
            onDismiss = { openPhotos = null },
        )
    }
}

// ───────────────────────────── Pieces of the screen ─────────────────────────────

/** One bubble: a thumbnail of the newest photo and, when there are several, how many. */
@Composable
private fun MapBubble(cluster: MapCluster, x: Float, y: Float, onClick: () -> Unit) {
    val single = cluster.count == 1
    val size = if (single) 46.dp else 60.dp
    val shape = RoundedCornerShape(if (single) 14.dp else 18.dp)
    val sizePx = with(LocalDensity.current) { size.roundToPx() }

    Box(
        Modifier
            .offset { IntOffset((x - sizePx / 2f).roundToInt(), (y - sizePx / 2f).roundToInt()) }
            .size(size)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .shadow(6.dp, shape)
                .clip(shape)
                .border(2.dp, Color.White, shape),
        ) {
            MediaThumbnail(uri = cluster.cover.uri, modifier = Modifier.fillMaxSize())
        }
        if (!single) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = (-8).dp)
                    .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                    .shadow(3.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .background(Mint)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    countLabel(cluster.count),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun countLabel(n: Int): String = if (n < 1000) n.toString() else "%.1fk".format(n / 1000.0)

@Composable
private fun MapPill(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun EmptyMapCard(locationAccess: Boolean, onAllowLocation: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(horizontal = 32.dp),
        shape = VakuShape.Card,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            Modifier.padding(PaddingValues(horizontal = 20.dp, vertical = 18.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EmptyArtCanvas(if (locationAccess) EmptyArt.Places else EmptyArt.Location, width = 150.dp)
            Spacer(Modifier.size(4.dp))
            Text(
                if (locationAccess) "No photos with a location yet" else "Allow location access",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(6.dp))
            Text(
                if (locationAccess) "Photos taken with location turned on in your camera will show up on this map."
                else "Your photos keep the place where they were taken. Allow access so Vaku can show them on the map. Nothing leaves your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!locationAccess) {
                Spacer(Modifier.size(14.dp))
                Button(onClick = onAllowLocation, shape = CircleShape) { Text("Allow") }
            }
        }
    }
}

// ───────────────────────────── Grouping photos into bubbles ─────────────────────────────

/** A photo and where it sits on the flat world map: x and y run from 0 to 1 (Web Mercator, like the map tiles). */
private class MapPhoto(val image: MediaImage, val lat: Double, val lon: Double) {
    val x: Double = lonToX(lon)
    val y: Double = latToY(lat)
}

/** Photos that are close together at the current zoom. [photos] is newest first. */
private class MapCluster(val id: Long, val lat: Double, val lon: Double, val photos: List<MediaImage>) {
    val count: Int get() = photos.size
    val cover: MediaImage get() = photos.first()
}

private class PlacedCluster(val cluster: MapCluster, val x: Float, val y: Float)

/** Snaps photos to a grid whose squares are about [CLUSTER_CELL_DP] wide on screen at zoom [bucket]. */
private fun buildClusters(points: List<MapPhoto>, bucket: Int): List<MapCluster> {
    if (points.isEmpty()) return emptyList()
    val cell = CLUSTER_CELL_DP / (WORLD_DP * 2.0.pow(bucket))
    val cells = HashMap<Long, ArrayList<MapPhoto>>()
    for (p in points) {
        val ix = floor(p.x / cell).toLong()
        val iy = floor(p.y / cell).toLong()
        cells.getOrPut((ix shl 32) xor (iy and 0xffffffffL)) { ArrayList(2) }.add(p)
    }
    return cells.map { (key, members) ->
        var sx = 0.0
        var sy = 0.0
        for (m in members) { sx += m.x; sy += m.y }
        MapCluster(
            id = key,
            lat = yToLat(sy / members.size),
            lon = xToLon(sx / members.size),
            photos = members.map { it.image }.sortedByDescending { it.takenAt },
        )
    }
}

/** The bubbles that are on screen right now, with where to draw each. The biggest ones are drawn last (on top). */
private fun projectVisible(m: MapLibreMap, clusters: List<MapCluster>, size: IntSize): List<PlacedCluster> {
    val region = m.projection.visibleRegion.latLngBounds
    val south = region.latitudeSouth
    val north = region.latitudeNorth
    val west = region.longitudeWest
    val east = region.longitudeEast
    val latPad = (north - south) * 0.15
    val lonPad = (east - west) * 0.15
    // When the view runs across the date line the longitudes wrap: skip that quick check and rely on the screen check
    val checkLon = west < east && west >= -180.0 && east <= 180.0
    val margin = 120f

    val out = ArrayList<PlacedCluster>()
    for (c in clusters) {
        if (c.lat < south - latPad || c.lat > north + latPad) continue
        if (checkLon && (c.lon < west - lonPad || c.lon > east + lonPad)) continue
        val pt = m.projection.toScreenLocation(LatLng(c.lat, c.lon))
        if (pt.x < -margin || pt.x > size.width + margin || pt.y < -margin || pt.y > size.height + margin) continue
        out += PlacedCluster(c, pt.x, pt.y)
    }
    out.sortBy { it.cluster.count }
    return out
}

// ───────────────────────────── Which country, and how far to zoom ─────────────────────────────

/** The camera that fits [code]'s country in the map (the whole world when the country is not known). */
private fun cameraFor(code: String?, size: IntSize, density: Float): CameraPosition {
    val box = CountryBounds.of(code) ?: CountryBounds.World
    val west = box[0]; val south = box[1]; val east = box[2]; val north = box[3]
    val xSpan = (east - west) / 360.0
    val yTop = latToY(north)
    val yBottom = latToY(south)
    val ySpan = yBottom - yTop

    val viewW = size.width / density - 2 * FRAME_PADDING_DP
    val viewH = size.height / density - 2 * FRAME_PADDING_DP
    val fit = minOf(log2(viewW / (WORLD_DP * xSpan)), log2(viewH / (WORLD_DP * ySpan)))
    val zoom = if (fit.isNaN()) 3.0 else fit.coerceIn(MIN_ZOOM, 9.0)

    return CameraPosition.Builder()
        .target(LatLng(yToLat((yTop + yBottom) / 2), (west + east) / 2))
        .zoom(zoom)
        .build()
}

/**
 * A fast guess that needs no permission and no network: the country of the phone network the phone is on right now,
 * else the SIM's country, else the language's region.
 */
private fun quickCountryCode(context: Context): String? {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val fromPhone = listOf(tm?.networkCountryIso, tm?.simCountryIso).firstOrNull { !it.isNullOrBlank() && it.length == 2 }
    return (fromPhone ?: Locale.getDefault().country.takeIf { it.length == 2 })?.uppercase()
}

/**
 * The better answer: the phone network if there is one, then the country of the last known position (only when the app
 * already has location permission: this screen never asks for it), then the same fallbacks as [quickCountryCode].
 */
private suspend fun detectCountryCode(context: Context): String? = withContext(Dispatchers.IO) {
    val network = (context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)
        ?.networkCountryIso?.takeIf { it.length == 2 }?.uppercase()
    network ?: runCatching { lastKnownCountry(context) }.getOrNull() ?: quickCountryCode(context)
}

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION") // the blocking Geocoder call is fine here: we are on Dispatchers.IO
private fun lastKnownCountry(context: Context): String? {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!granted || !Geocoder.isPresent()) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val fix = lm.getProviders(true)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time } ?: return null
    val address = Geocoder(context, Locale.getDefault()).getFromLocation(fix.latitude, fix.longitude, 1)?.firstOrNull()
    return address?.countryCode?.takeIf { it.length == 2 }?.uppercase()
}

// ───────────────────────────── Web Mercator ─────────────────────────────

private fun lonToX(lon: Double) = (lon + 180.0) / 360.0

private fun latToY(lat: Double): Double {
    val r = Math.toRadians(lat.coerceIn(-85.05, 85.05))
    return 0.5 - ln(tan(PI / 4 + r / 2)) / (2 * PI)
}

private fun xToLon(x: Double) = x * 360.0 - 180.0

private fun yToLat(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))