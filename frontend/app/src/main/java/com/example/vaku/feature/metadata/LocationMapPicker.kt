package com.example.vaku.feature.metadata

import com.example.vaku.ui.theme.VakuShape
import com.example.vaku.ui.theme.DangerRed
import com.example.vaku.ui.theme.DarkPanel
import com.example.vaku.ui.theme.MapDotBlue
import androidx.compose.foundation.layout.requiredSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.core.util.Consumer
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import org.maplibre.android.maps.MapLibreMapOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.vaku.R
import com.example.vaku.feature.metadata.ImageMetadata
import com.example.vaku.data.repository.PlaceSearch
import com.example.vaku.data.repository.PlaceSuggestion
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import com.example.vaku.ui.components.rememberReduceMotion
import com.example.vaku.ui.components.VakuSnackbarHost
import com.example.vaku.ui.components.rememberNotifier
import androidx.compose.material3.SnackbarHostState


/** Roughly the middle of India, zoomed out: where the map opens when there is nothing to start from. */
private const val DEFAULT_LATITUDE = 21.0
private const val DEFAULT_LONGITUDE = 78.0
private const val DEFAULT_ZOOM = 4.0
private const val PLACE_ZOOM = 15.0

/**
 * Sent with every tile request. Put a real way to reach you in the brackets (email or website): OSM asks for it so
 * they can contact you instead of blocking you.
 */
/**
 * OpenFreeMap: free vector tiles of OpenStreetMap data. No API key, no sign-up, no request limits, commercial use
 * allowed. Other styles: bright, positron (light grey), dark. It is donation-funded, so there is no SLA.
 */
private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/** Credit text OpenFreeMap and OpenStreetMap ask to be shown with the map. */
private const val MAP_CREDIT = "OpenFreeMap © OpenMapTiles Data from OpenStreetMap"

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** One fresh fix from the best enabled provider, falling back to the last known one. Null if none within ~12 s. */
@SuppressLint("MissingPermission")
private suspend fun currentLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    if (providers.isEmpty()) return null

    val fresh = withTimeoutOrNull(12_000) {
        suspendCancellableCoroutine<Location?> { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            // network is quicker indoors; GPS is the fallback when it is the only one on
            val provider = if (LocationManager.NETWORK_PROVIDER in providers) LocationManager.NETWORK_PROVIDER else providers.first()
            LocationManagerCompat.getCurrentLocation(
                lm, provider, signal, ContextCompat.getMainExecutor(context),
                Consumer<Location?> { if (cont.isActive) cont.resumeWith(Result.success(it)) },
            )
        }
    }
    return fresh ?: providers.firstNotNullOfOrNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
}

/** A blue dot with a white rim and a soft ring that keeps pulsing outwards. [point] is its centre, in screen pixels. */
@Composable
private fun MyLocationDot(point: Offset) {
    val reduce = rememberReduceMotion()
    val pulse by rememberInfiniteTransition(label = "myLocation").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "myLocationPulse",
    )
    val blue = MapDotBlue
    Canvas(
        Modifier
            .offset { IntOffset((point.x - 24.dp.toPx()).roundToInt(), (point.y - 24.dp.toPx()).roundToInt()) }
            .size(48.dp),
    ) {
        if (!reduce) {
            drawCircle(
                color = blue.copy(alpha = 0.28f * (1f - pulse)),
                radius = 10.dp.toPx() + 14.dp.toPx() * pulse,
                center = center,
            )
        }
        drawCircle(Color.White, radius = 9.dp.toPx(), center = center)
        drawCircle(blue, radius = 6.5.dp.toPx(), center = center)
    }
}

/**
 * Pick a spot by moving a map under a fixed pin, for photos taken somewhere that has no name worth typing (a beach, a
 * trail, a roadside view). Opens on [startLatitude]/[startLongitude] when given. The map is OpenStreetMap data from
 * OpenFreeMap, drawn with MapLibre: no account or key is needed.
 */
@Composable
fun LocationMapPickerDialog(
    startLatitude: Double?,
    startLongitude: Double?,
    places: PlaceSearch,
    onPick: (PlaceSuggestion) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    val start: Pair<Double, Double>? =
        if (startLatitude != null && startLongitude != null) startLatitude to startLongitude else null

    // The spot under the pin
    var center by remember { mutableStateOf(start ?: (DEFAULT_LATITUDE to DEFAULT_LONGITUDE)) }
    var placeName by remember { mutableStateOf<String?>(null) }
    var lookingUp by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The map is a full-screen dialog, so it needs its own snackbar host
    val snackbar = remember { SnackbarHostState() }
    val notify = rememberNotifier(snackbar)

    var map by remember { mutableStateOf<MapLibreMap?>(null) }

    // Where the person is (shown as a blue dot on the map) and where that is on screen right now
    var myLocation by remember { mutableStateOf<LatLng?>(null) }
    var myPoint by remember { mutableStateOf<Offset?>(null) }
    var centeredOnMe by remember { mutableStateOf(false) }

    val mapView = remember {
        MapLibre.getInstance(context)
        // textureMode: draw the map as a normal view, so the pin, buttons and panels are always drawn on top of it
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply { onCreate(null) }
    }

    // Set the map up once it is ready, and follow it as it is moved
    DisposableEffect(mapView) {
        mapView.getMapAsync { m ->
            m.setStyle(STYLE_URL)
            m.setMinZoomPreference(3.0)
            m.setMaxZoomPreference(19.0)
            m.uiSettings.apply {
                isLogoEnabled = false          // the credit is drawn by this screen instead
                isAttributionEnabled = false
                isCompassEnabled = false
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
            }
            val (lat, lon) = start ?: (DEFAULT_LATITUDE to DEFAULT_LONGITUDE)
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(lat, lon))
                .zoom(if (start != null) PLACE_ZOOM else DEFAULT_ZOOM)
                .build()
            fun update() {
                val t = m.cameraPosition.target ?: return
                // the map repeats sideways, so the longitude can run past ±180: bring it back
                val lon2 = ((t.longitude + 540.0) % 360.0) - 180.0
                center = t.latitude.coerceIn(-90.0, 90.0) to lon2
                myLocation?.let { me -> m.projection.toScreenLocation(me).let { p -> myPoint = Offset(p.x, p.y) } }
            }
            m.addOnCameraMoveListener { update() }
            m.addOnCameraIdleListener { update() }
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
        // the dialog opens while the screen is already running
        mapView.onStart(); mapView.onResume()
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    // The dot lands in the right place as soon as both the map and a position exist
    LaunchedEffect(map, myLocation) {
        val m = map
        val me = myLocation
        if (m != null && me != null) {
            m.projection.toScreenLocation(me).let { p -> myPoint = Offset(p.x, p.y) }
            // Nothing to start from (the photo has no location): open on the person instead of zoomed out over India
            if (start == null && !centeredOnMe) {
                centeredOnMe = true
                m.animateCamera(CameraUpdateFactory.newLatLngZoom(me, PLACE_ZOOM))
            }
        }
    }
    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            currentLocation(context)?.let { loc -> myLocation = LatLng(loc.latitude, loc.longitude) }
        }
    }

    fun goToMyLocation() {
        if (locating) return
        locating = true
        scope.launch {
            val loc = currentLocation(context)
            locating = false
            if (loc == null) {
                notify("Couldn't get your location. Check that location is turned on.")
            } else {
                myLocation = LatLng(loc.latitude, loc.longitude)
                centeredOnMe = true
                map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), PLACE_ZOOM))
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) goToMyLocation()
        else notify("Location permission is needed to use your current location.")
    }

    // Search box: type a place, tap a result, and the map jumps there
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // The whole screen can hold focus, so the search field has somewhere to hand it to
    val rootFocus = remember { FocusRequester() }
    fun endSearch() {
        keyboard?.hide()
        focusManager.clearFocus(force = true)
        rootFocus.requestFocus()
    }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 3) { results = emptyList(); searched = false; searchFailed = false; searching = false; return@LaunchedEffect }
        searching = true
        delay(500) // wait until typing pauses
        val r = places.search(q)
        results = r.places
        searchFailed = r.failed
        searched = true
        searching = false
    }

    fun goTo(p: PlaceSuggestion) {
        endSearch()
        query = ""
        results = emptyList()
        searched = false
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.latitude, p.longitude), PLACE_ZOOM))
    }

    // Name the spot once the map has been still for a moment
    LaunchedEffect(center) {
        lookingUp = true
        placeName = null
        delay(600)
        placeName = places.nameFor(center.first, center.second)
        lookingUp = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(rootFocus).focusable()) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            // "You are here": drawn between the map and the pin
            myPoint?.let { MyLocationDot(it) }

            // The pin stays put; the map moves under it. The pin's tip is the chosen spot.
            Icon(
                painterResource(R.drawable.rounded_location_on_24), null,
                Modifier
                    .align(Alignment.Center)
                    .offset(y = (-22).dp)
                    .size(44.dp),
                tint = DangerRed,
            )

            // Top: close + search, with the results listed underneath
            Column(
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .fillMaxWidth()
                    .clip(VakuShape.Dialog)
                    .background(DarkPanel.copy(alpha = 0.94f)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.rounded_close_24), "Close", Modifier.size(22.dp), tint = Color.White)
                    }
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Search a place", color = Color.White.copy(alpha = 0.55f)) },
                        textStyle = MaterialTheme.typography.bodyLarge,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { endSearch() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
                        ),
                    )
                    when {
                        searching -> CircularProgressIndicator(Modifier.padding(end = 16.dp).size(18.dp), color = Color.White.copy(alpha = 0.7f), strokeWidth = 2.dp)
                        query.isNotEmpty() -> IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.rounded_close_24), "Clear search", Modifier.size(18.dp), tint = Color.White.copy(alpha = 0.7f))
                        }
                        else -> Icon(painterResource(R.drawable.rounded_search_24), null, Modifier.padding(end = 16.dp).size(20.dp), tint = Color.White.copy(alpha = 0.7f))
                    }
                }
                if (results.isNotEmpty()) {
                    results.take(6).forEach { p ->
                        Column(
                            Modifier.fillMaxWidth().clickable { goTo(p) }.padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(p.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.subtitle.isNotBlank()) Text(p.subtitle, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else if (searched && !searching) {
                    Text(
                        if (searchFailed) "Search isn't available right now. Check your connection." else "No places found.",
                        Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // Bottom: "use my location" button, then what is under the pin + confirm
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth(),
                horizontalAlignment = Alignment.End,
            ) {
                // Sits above the location button and the bottom panel, so it covers neither
                VakuSnackbarHost(snackbar)

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // The credit takes only the room that is left: the button is measured first and keeps its full size
                    Text(
                        MAP_CREDIT,
                        Modifier
                            .weight(1f, fill = false)
                            .padding(end = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkPanel.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        Modifier
                            .requiredSize(48.dp)
                            .clip(CircleShape)
                            .background(DarkPanel.copy(alpha = 0.96f))
                            .clickable {
                                if (hasLocationPermission(context)) goToMyLocation()
                                else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (locating) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(painterResource(R.drawable.rounded_my_location_24), "Use current location", Modifier.size(24.dp), tint = Color.White)
                    }
                }
                Column(
                    Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(DarkPanel.copy(alpha = 0.96f))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val coordinates = ImageMetadata.formatLatLong(center.first, center.second)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (lookingUp) CircularProgressIndicator(Modifier.size(14.dp), color = Color.White.copy(alpha = 0.7f), strokeWidth = 2.dp)
                        Text(
                            text = when {
                                lookingUp -> "Looking up this spot…"
                                !placeName.isNullOrBlank() -> placeName!!
                                else -> "Selected spot"
                            },
                            color = Color.White, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(coordinates, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val title = placeName?.takeIf { it.isNotBlank() } ?: coordinates
                            onPick(PlaceSuggestion(title, "", center.first, center.second))
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text("Use this location", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}