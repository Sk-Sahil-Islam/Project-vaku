package com.example.vaku.feature.viewer

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.net.Uri
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp as lerpOffset
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlin.math.max

/**
 * Where each photo tile is on screen right now, so the photo viewer can grow out of the tile that was tapped and
 * shrink back into the one for the photo that is showing when it closes.
 *
 * Tiles only hand over their LayoutCoordinates (no state is written while scrolling); the position is read
 * when the viewer opens or closes. A tile that has scrolled away is no longer attached, so it reports nothing and the
 * viewer falls back to a soft fade.
 */
class HeroRegistry {
    private class Entry(val coords: LayoutCoordinates, val cornerDp: Dp, val cacheKey: String?, val sizePx: Int)

    private val entries = HashMap<Uri, Entry>()

    internal fun register(uri: Uri, coords: LayoutCoordinates, cornerDp: Dp, cacheKey: String?, sizePx: Int = 0) {
        entries[uri] = Entry(coords, cornerDp, cacheKey, sizePx)
    }

    /** Forget a tile that left the screen, unless another tile for the same photo has already taken its place. */
    internal fun release(uri: Uri, coords: LayoutCoordinates?) {
        if (coords != null && entries[uri]?.coords === coords) entries.remove(uri)
    }

    /** The tile for [uri] if it is on screen, in window coordinates. */
    fun spot(uri: Uri, density: Density): HeroTarget? {
        val e = entries[uri] ?: return null
        if (!e.coords.isAttached) return null
        val size = e.coords.size
        if (size.width <= 0 || size.height <= 0) return null
        val rect = Rect(e.coords.positionInWindow(), Size(size.width.toFloat(), size.height.toFloat()))
        return HeroTarget(rect, with(density) { e.cornerDp.toPx() })
    }

    /** Memory-cache key of the thumbnail on that tile: shown at once while the full photo is still loading. */
    fun thumbKey(uri: Uri): String? = entries[uri]?.cacheKey

    companion object {
        val Shared = HeroRegistry()
    }
}

val LocalHeroRegistry = staticCompositionLocalOf { HeroRegistry.Shared }

class HeroTarget(val rect: Rect, val cornerPx: Float)


/** What the viewer's photo layer should look like at one moment of the open / close / drag animation. */
class HeroFrame(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    /** Visible part of the layer, in the layer's own coordinates (before it is scaled and moved). */
    val clip: Rect,
    val clipCorner: Float,
)

/**
 * The photo layer fills the screen. At [t] = 0 it is scaled and moved so the photo covers [target] exactly like the
 * grid tile shows it (centre-cropped) and everything outside the tile is clipped away. At [t] = 1 it is the normal
 * full-screen viewer. In between the clip grows from the tile to the whole screen while the photo grows with it.
 *
 * [fit] is where the photo sits inside the full-screen layer (letterboxed). [target] null means the tile is not on
 * screen: the photo then shrinks into a card in the middle instead. [drag] is the finger drag while dismissing.
 */
internal fun heroFrame(
    t: Float,
    width: Float,
    height: Float,
    fit: Rect,
    target: HeroTarget?,
    drag: Offset,
    syntheticCornerPx: Float,
): HeroFrame {
    val k = t.coerceIn(0f, 1f)
    val pivot = Offset(width / 2f, height / 2f)

    val thumb = target?.rect ?: Rect(
        left = width * 0.08f, top = height * 0.18f, right = width * 0.92f, bottom = height * 0.82f,
    )
    val corner0 = target?.cornerPx ?: syntheticCornerPx

    // Scale that makes the photo cover the tile (centre crop), easing to 1 at full screen
    val coverScale = max(thumb.width / fit.width, thumb.height / fit.height)
    val s = lerp(coverScale, 1f, k).coerceAtLeast(0.01f)
    val centre = lerpOffset(thumb.center, fit.center, k)
    val tr = centre - pivot - (fit.center - pivot) * s

    // The visible window, on screen: the tile growing to the whole screen
    val visible = Rect(
        lerp(thumb.left, 0f, k), lerp(thumb.top, 0f, k),
        lerp(thumb.right, width, k), lerp(thumb.bottom, height, k),
    )
    val clip = Rect(
        pivot.x + (visible.left - pivot.x - tr.x) / s,
        pivot.y + (visible.top - pivot.y - tr.y) / s,
        pivot.x + (visible.right - pivot.x - tr.x) / s,
        pivot.y + (visible.bottom - pivot.y - tr.y) / s,
    )

    // Dragging down shrinks the photo a little as it follows the finger
    val dragProgress = (drag.y / height).coerceIn(0f, 1f)
    val sd = 1f - 0.4f * dragProgress

    return HeroFrame(
        scale = s * sd,
        translationX = sd * tr.x + drag.x,
        translationY = sd * tr.y + drag.y,
        clip = clip,
        clipCorner = lerp(corner0, 0f, k) / s,
    )
}

/** Where a photo of [photoWidth] x [photoHeight] lands when fitted inside a [width] x [height] screen. */
internal fun fitRect(photoWidth: Int, photoHeight: Int, width: Float, height: Float): Rect {
    if (photoWidth <= 0 || photoHeight <= 0) return Rect(0f, 0f, width, height)
    val aspect = photoWidth.toFloat() / photoHeight
    val w: Float
    val h: Float
    if (aspect > width / height) { w = width; h = width / aspect } else { h = height; w = height * aspect }
    val left = (width - w) / 2f
    val top = (height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

internal class HeroClipShape(private val rect: Rect, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(rect, CornerRadius(corner.coerceAtLeast(0f))))
}