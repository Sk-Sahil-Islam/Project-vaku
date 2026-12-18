package com.example.vaku.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * A second, tiny memory cache that sits behind Coil's: one ~64px preview per photo, about 6KB each, so thousands of them
 * fit in a few MB. Every photo that has ever been loaded for the grid leaves one here. When its real picture has been
 * pushed out of Coil's cache (scrolled far away, zoomed to a new column count), the tile draws this preview in the very
 * first frame and the real picture fades in over it, so a tile is never an empty grey square.
 */
object MicroThumbs {
    private const val EDGE = 96
    private const val MAX_BYTES = 32 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** Remembers a small copy of [source] for [uri]. Cheap; called from the thumbnail fetcher on its background thread. */
    fun put(uri: Uri, source: Bitmap) {
        val key = uri.toString()
        if (cache.get(key) != null) return
        try {
            val longest = maxOf(source.width, source.height)
            if (longest <= 0) return
            val scale = EDGE.toFloat() / longest
            val w = maxOf(1, (source.width * scale).toInt())
            val h = maxOf(1, (source.height * scale).toInt())
            var small = Bitmap.createScaledBitmap(source, w, h, true)
            if (small.config != Bitmap.Config.RGB_565 && !small.hasAlpha()) {
                small.copy(Bitmap.Config.RGB_565, false)?.let { small = it }
            }
            cache.put(key, small)
        } catch (_: Throwable) {
            // A preview is only a nicety: never let it break loading
        }
    }

    fun get(uri: Uri): ImageBitmap? = cache.get(uri.toString())?.asImageBitmap()
}