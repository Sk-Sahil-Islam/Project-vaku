package com.example.vaku.ui.components

import androidx.compose.ui.draw.drawWithContent
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.example.vaku.feature.splash.AnimatedVakuLogo
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.example.vaku.core.media.THUMB_PARAM
import com.example.vaku.core.media.THUMB_TIERED_PARAM
import com.example.vaku.feature.viewer.LocalHeroRegistry

/**
 * Decode sizes for the photo grid. Every zoom level maps to ONE tier, and every tier has its own memory-cache key per
 * photo, so a photo that has been shown at a tier is always found again at that tier (nothing depends on the exact
 * pixel size of a tile, which is what used to cause cache misses -> placeholders while zooming).
 */
object ThumbTier {
    const val Small = 192    // 5+ columns
    const val Medium = 320   // 2-4 columns
    const val Large = 720    // 1 column

    fun forColumns(cols: Int): Int = when {
        cols >= 5 -> Small
        cols >= 2 -> Medium
        else -> Large
    }
}

private fun thumbKey(uri: Uri, sizePx: Int) = "vaku_thumb:$uri:$sizePx"

/**
 * Request for one grid tile at a fixed tier. [fallbackPx] is another tier of the same photo that is probably already in
 * memory (the layout we are zooming away from): it is drawn, softly, while the sharper version loads, so a tile never
 * flashes to the empty placeholder.
 */
fun thumbnailRequest(context: Context, uri: Uri, sizePx: Int, fallbackPx: Int = 0): ImageRequest =
    ImageRequest.Builder(context)
        .data(uri)
        .size(sizePx)
        .memoryCacheKey(thumbKey(uri, sizePx))
        .apply {
            if (fallbackPx > 0 && fallbackPx != sizePx) placeholderMemoryCacheKey(thumbKey(uri, fallbackPx))
            if (sizePx < ThumbTier.Large) {
                // memoryCacheKey = null keeps these flags OUT of the cache key. By default Coil appends every parameter to
                // the key, and placeholderMemoryCacheKey(String) builds a key WITHOUT them, so the fallback below could
                // never find the tile that was cached at the other tier (-> empty tile while zooming).
                setParameter(THUMB_PARAM, true, memoryCacheKey = null)
                setParameter(THUMB_TIERED_PARAM, true, memoryCacheKey = null)
            } else {
                allowRgb565(true) // the one-column picture is decoded from the photo itself: half the memory, no visible loss
            }
        }
        .crossfade(false) // a fade on every tile costs frames during a fling
        .build()

/** A picture of one photo that is already in memory, and the tier it was decoded at. */
private class CachedThumb(val bitmap: ImageBitmap, val px: Int)

/**
 * The best picture of this photo that is already in memory, found synchronously. Order: the tile's own tier, then bigger
 * tiers (a bigger picture is as good as the right one, just scaled down), then the fallback tier, then any smaller one.
 */
private fun lookupCached(cache: MemoryCache?, uri: Uri, sizePx: Int, fallbackPx: Int): CachedThumb? {
    if (cache == null) return null
    fun at(px: Int): CachedThumb? =
        cache[MemoryCache.Key(thumbKey(uri, px))]?.bitmap?.let { CachedThumb(it.asImageBitmap(), px) }

    at(sizePx)?.let { return it }
    for (px in intArrayOf(ThumbTier.Medium, ThumbTier.Large)) if (px > sizePx) at(px)?.let { return it }
    if (fallbackPx in 1 until sizePx) at(fallbackPx)?.let { return it }
    for (px in intArrayOf(ThumbTier.Medium, ThumbTier.Small)) if (px < sizePx) at(px)?.let { return it }
    return null
}

/**
 * Loads thumbnails into the memory cache ahead of time (no view needs them yet), so that the next zoom level finds its
 * pictures already there instead of loading them while the layers are moving. Photos that already have this tier, or a
 * bigger one, are skipped. Several load at once; the list is worked through in order, so put the likeliest first.
 * Cancel the coroutine to stop.
 */
suspend fun prefetchThumbnails(context: Context, uris: List<Uri>, sizePx: Int) {
    val loader = context.imageLoader
    val cache = loader.memoryCache
    val todo = uris.filter { uri ->
        val have = lookupCached(cache, uri, sizePx, 0)
        have == null || have.px < sizePx
    }
    kotlinx.coroutines.coroutineScope {
        for (chunk in todo.chunked(6)) {
            chunk.map { uri -> async { loader.execute(thumbnailRequest(context, uri, sizePx)) } }.awaitAll()
        }
    }
}

/** Marks these pictures as recently used, so the memory cache drops other ones first when it is full. */
fun touchThumbnails(context: Context, uris: List<Uri>, sizePx: Int) {
    val cache = context.imageLoader.memoryCache ?: return
    for (uri in uris) cache.get(MemoryCache.Key(thumbKey(uri, sizePx)))
}

/**
 * A real photo from the device, loaded asynchronously. Set [asThumbnail] = false where full quality matters (the viewer).
 * Pass [sizePx] (a [ThumbTier] value) for photo-grid tiles; leave it 0 everywhere else.
 */
@Composable
fun MediaThumbnail(
    uri: Uri,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    asThumbnail: Boolean = true,
    sizePx: Int = 0,
    fallbackPx: Int = 0,
    /** Corner radius of this tile when it is one the photo viewer should grow out of (and shrink back into); null = not one. */
    hero: Dp? = null,
    /** Fade the picture in when it arrives, instead of popping in. Used for the first load only (a fade on every tile costs frames in a fling). */
    fade: Boolean = false,
) {
    val context = LocalContext.current
    // Tells the photo viewer where this tile is, so opening a photo starts from here
    val registry = LocalHeroRegistry.current
    val heroCoords = remember(uri) { arrayOfNulls<LayoutCoordinates>(1) }
    if (hero != null) {
        DisposableEffect(uri) { onDispose { registry.release(uri, heroCoords[0]) } }
    }
    val request = remember(uri, asThumbnail, sizePx, fallbackPx, fade) {
        val built = if (sizePx > 0) {
            thumbnailRequest(context, uri, sizePx, fallbackPx)
        } else {
            ImageRequest.Builder(context)
                .data(uri)
                .crossfade(false) // a fade on every tile costs frames during a fling
                .apply { if (asThumbnail) setParameter(THUMB_PARAM, true) }
                .build()
        }
        if (fade) built.newBuilder().crossfade(180).build() else built
    }
    fun heroModifier(cachedPx: Int) = if (hero == null) Modifier
    else Modifier.onGloballyPositioned {
        heroCoords[0] = it
        registry.register(uri, it, hero, if (sizePx > 0) thumbKey(uri, cachedPx) else null, cachedPx)
    }

    if (sizePx > 0) {
        // Grid tile. Whatever is in memory is drawn on the very first frame (Coil 2's AsyncImage does not draw a
        // memory-cache hit until a frame later). If that picture is as big as this tile needs, it is final: no request is
        // made at all, so the tile never reloads or swaps pictures when the column count changes. Otherwise the smaller
        // picture stands in until the right one has loaded.
        val cached = remember(uri, sizePx, fallbackPx) {
            lookupCached(context.imageLoader.memoryCache, uri, sizePx, fallbackPx)
        }
        // Behind Coil's cache there is a tiny preview of every photo ever shown: better than an empty tile
        val micro = remember(uri) { MicroThumbs.get(uri) }
        val standIn = cached?.bitmap ?: micro
        if (cached != null && cached.px >= sizePx) {
            Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant).then(heroModifier(cached.px))) {
                Image(
                    bitmap = cached.bitmap,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            // This tile has to load: the picture fades in over the stand-in (or the empty colour) instead of popping in
            var loaded by remember(request) { mutableStateOf(false) }
            val fadeIn = animateFloatAsState(if (loaded) 1f else 0f, tween(160), label = "thumbFade")
            Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant).then(heroModifier(sizePx))) {
                if (standIn != null) {
                    Image(
                        bitmap = standIn,
                        contentDescription = null,
                        contentScale = contentScale,
                        // The stand-in is a small picture stretched a long way: the default filter shows it as blocky
                        // pixels, the high-quality one as a smooth blur
                        filterQuality = FilterQuality.High,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fadeIn.value },
                    onSuccess = { loaded = true },
                )
            }
        }
    } else {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(heroModifier(0)),
        )
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { AnimatedVakuLogo(Modifier.size(88.dp)) }
}

/**
 * An empty / "nothing found" state. Give it [actionLabel] + [onAction] when there is something the person can do
 * right here (clear a filter, add photos ...): a dead end with a way out is much better than a dead end with a hint.
 */
@Composable
fun CenteredMessage(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    art: EmptyArt? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (art != null) {
            EmptyArtCanvas(art)
            Spacer(Modifier.height(12.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onAction, shape = CircleShape) { Text(actionLabel) }
        }
    }
}