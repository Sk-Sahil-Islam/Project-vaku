package com.example.vaku.data.repository

import android.content.Context
import android.location.Address
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One place a person can pick: "Gateway of India" + "Colaba, Mumbai, Maharashtra, India" and where it is. */
data class PlaceSuggestion(
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
) {
    /** What the search field shows once this place is picked. */
    val label: String get() = if (subtitle.isBlank()) title else "$title, $subtitle"
}

/** [failed] = the search itself could not run (no connection ...), as opposed to simply finding nothing. */
class PlaceSearchResult(val places: List<PlaceSuggestion>, val failed: Boolean)

/**
 * Turns what a person types ("gateway of india", "cubbon park bangalore") into places with coordinates, so nobody has
 * to know a latitude and longitude. No account or key is needed:
 *
 *  1. the phone's own geocoder (android.location.Geocoder, backed by Google on most phones), then
 *  2. if that finds nothing or is missing on this phone, the open Photon service (photon.komoot.io, OpenStreetMap
 *     data), which is built for search-as-you-type.
 *
 * Only the text that was typed is sent, never a photo or anything about the person. Photon's public server is meant
 * for light use: for a large user base, host Photon yourself or switch the fallback to a paid geocoder.
 */
class PlaceSearch(context: Context) {
    private val appContext = context.applicationContext

    suspend fun search(query: String): PlaceSearchResult = withContext(Dispatchers.IO) {
        val q = query.trim()
        val fromPhone = try {
            phoneSearch(q)
        } catch (_: Exception) {
            emptyList() // geocoder service missing / unreachable on this phone: use the online one
        }
        if (fromPhone.isNotEmpty()) return@withContext PlaceSearchResult(fromPhone, failed = false)

        try {
            PlaceSearchResult(photonSearch(q), failed = false)
        } catch (_: Exception) {
            PlaceSearchResult(emptyList(), failed = true)
        }
    }

    /** A readable name for coordinates (shown for a photo that already has a location), or null. */
    suspend fun nameFor(latitude: Double, longitude: Double): String? = withContext(Dispatchers.IO) {
        val fromPhone = runCatching { phoneReverse(latitude, longitude) }.getOrNull()
        if (!fromPhone.isNullOrBlank()) return@withContext fromPhone
        runCatching { photonReverse(latitude, longitude) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    // ───────────────────────────── the phone's geocoder ─────────────────────────────

    @Suppress("DEPRECATION") // the blocking call is fine here: we are on Dispatchers.IO
    private fun phoneSearch(query: String): List<PlaceSuggestion> {
        if (!Geocoder.isPresent()) return emptyList()
        val found = Geocoder(appContext, Locale.getDefault()).getFromLocationName(query, MAX_RESULTS) ?: return emptyList()
        return found.mapNotNull { it.toSuggestion() }.distinctBy { it.label }
    }

    @Suppress("DEPRECATION")
    private fun phoneReverse(latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        val a = Geocoder(appContext, Locale.getDefault()).getFromLocation(latitude, longitude, 1)?.firstOrNull() ?: return null
        return listOfNotNull(a.subLocality, a.locality, a.adminArea, a.countryName).distinct().joinToString(", ")
    }

    private fun Address.toSuggestion(): PlaceSuggestion? {
        if (!hasLatitude() || !hasLongitude()) return null
        // featureName is often just a house number: only use it when it holds a real name
        val named = featureName?.takeIf { n -> n.any { it.isLetter() } }
        val title = listOfNotNull(named, thoroughfare, subLocality, locality, adminArea, countryName).firstOrNull() ?: return null
        val subtitle = listOfNotNull(subLocality, locality, adminArea, countryName)
            .filter { !it.equals(title, ignoreCase = true) }
            .distinct()
            .joinToString(", ")
        return PlaceSuggestion(title, subtitle, latitude, longitude)
    }

    // ───────────────────────────── Photon (OpenStreetMap) ─────────────────────────────

    private fun photonSearch(query: String): List<PlaceSuggestion> {
        val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", MAX_RESULTS.toString())
            .build()
        return parsePhoton(get(url.toString())).distinctBy { it.label }
    }

    private fun photonReverse(latitude: Double, longitude: Double): String? {
        val url = "https://photon.komoot.io/reverse".toHttpUrl().newBuilder()
            .addQueryParameter("lat", latitude.toString())
            .addQueryParameter("lon", longitude.toString())
            .addQueryParameter("limit", "1")
            .build()
        return parsePhoton(get(url.toString())).firstOrNull()?.label
    }

    private fun parsePhoton(json: String): List<PlaceSuggestion> {
        val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
        val out = ArrayList<PlaceSuggestion>(features.length())
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coordinates.length() < 2) continue
            val lon = coordinates.optDouble(0, Double.NaN)   // GeoJSON order is [longitude, latitude]
            val lat = coordinates.optDouble(1, Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue

            val p = feature.optJSONObject("properties") ?: continue
            fun text(key: String) = p.optString(key, "").trim().takeIf { it.isNotEmpty() }

            val street = text("street")?.let { s -> listOfNotNull(text("housenumber"), s).joinToString(" ") }
            val title = text("name") ?: street ?: text("district") ?: text("city") ?: text("state") ?: continue
            val subtitle = listOfNotNull(
                street.takeIf { text("name") != null },
                text("district"), text("city"), text("state"), text("country"),
            ).filter { !it.equals(title, ignoreCase = true) }.distinct().joinToString(", ")
            out += PlaceSuggestion(title, subtitle, lat, lon)
        }
        return out
    }

    private fun get(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    private companion object {
        const val MAX_RESULTS = 6
        const val USER_AGENT = "Vaku/1.0 (Android; place search)"

        // A plain client on purpose: the app's own client adds the login token to every request, and that token must
        // never be sent to a third party.
        val http: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        }
    }
}