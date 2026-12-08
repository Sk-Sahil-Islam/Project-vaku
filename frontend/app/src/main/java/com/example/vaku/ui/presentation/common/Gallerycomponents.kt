package com.example.vaku.ui.presentation.common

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
import com.example.vaku.ui.splash.AnimatedVakuLogo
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
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * Decode sizes for the photo grid. Every zoom level maps to ONE tier, and every tier has its own memory-cache key per
 * photo, so a photo that has been shown at a tier is always found again at that tier (nothing depends on the exact
 * pixel size of a tile, which is what used to cause cache misses -> placeholders while zooming).
 */
object ThumbTier {
    const val Small = 256    // 5+ columns
    const val Medium = 512   // 2-4 columns
    const val Large = 1080   // 1 column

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
                setParameter(THUMB_PARAM, true)
                setParameter(THUMB_TIERED_PARAM, true)
            }
        }
        .crossfade(false) // a fade on every tile costs frames during a fling
        .build()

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
) {
    val context = LocalContext.current
    // Tells the photo viewer where this tile is, so opening a photo starts from here
    val registry = LocalHeroRegistry.current
    val heroCoords = remember(uri) { arrayOfNulls<LayoutCoordinates>(1) }
    if (hero != null) {
        DisposableEffect(uri) { onDispose { registry.release(uri, heroCoords[0]) } }
    }
    val request = remember(uri, asThumbnail, sizePx, fallbackPx) {
        if (sizePx > 0) {
            thumbnailRequest(context, uri, sizePx, fallbackPx)
        } else {
            ImageRequest.Builder(context)
                .data(uri)
                .crossfade(false) // a fade on every tile costs frames during a fling
                .apply { if (asThumbnail) setParameter(THUMB_PARAM, true) }
                .build()
        }
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (hero == null) Modifier
                else Modifier.onGloballyPositioned {
                    heroCoords[0] = it
                    registry.register(uri, it, hero, if (sizePx > 0) thumbKey(uri, sizePx) else null)
                },
            ),
    )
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
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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