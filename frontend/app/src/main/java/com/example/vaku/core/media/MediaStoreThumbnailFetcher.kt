package com.example.vaku.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.size.Size
import coil.size.pxOrElse
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.example.vaku.ui.components.MicroThumbs
import com.example.vaku.ui.components.thumbnailRequest

const val THUMB_PARAM = "mediastore_thumb"

/** Store grid thumbnails as RGB_565 (half the memory of ARGB_8888; a slight loss of colour depth nobody sees at this size). */
private const val USE_RGB565 = true

/** Set by [thumbnailRequest]: the cache key already encodes the size, so the bitmap is valid exactly as it is. */
const val THUMB_TIERED_PARAM = "mediastore_thumb_tiered"

/** Loads the small system-cached thumbnail instead of decoding the full photo. */
@RequiresApi(Build.VERSION_CODES.Q)
class MediaStoreThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val size: Size,
    private val tiered: Boolean = false,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val w = size.width.pxOrElse { 320 }
        val h = size.height.pxOrElse { 320 }

        val loaded: Bitmap = suspendCancellableCoroutine<Bitmap?> { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            val result = try {
                context.contentResolver.loadThumbnail(uri, android.util.Size(w, h), signal)
            } catch (e: Exception) {
                null
            }
            cont.resume(result)
        } ?: return null // null -> Coil falls back to its normal fetcher

        var bitmap = loaded
        if (tiered) {
            // Grid thumbnails are small and never need an alpha channel: 2 bytes per pixel instead of 4 means twice as
            // many photos fit in the memory cache.
            if (USE_RGB565 && bitmap.config != Bitmap.Config.RGB_565 && !bitmap.hasAlpha()) {
                try {
                    bitmap.copy(Bitmap.Config.RGB_565, false)?.let { bitmap = it }
                } catch (_: Throwable) {
                    // keep the original
                }
            }
            MicroThumbs.put(uri, bitmap)
        }

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            // Tiered requests have one cache key per size, so Coil must not second-guess the bitmap's size (a thumbnail
            // that comes back a little smaller than asked, e.g. a small photo, would otherwise never count as a hit).
            isSampled = !tiered,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            if (options.parameters.value<Boolean>(THUMB_PARAM) != true) return null
            if (data.scheme != "content" || data.authority != "media") return null
            return MediaStoreThumbnailFetcher(
                options.context,
                data,
                options.size,
                tiered = options.parameters.value<Boolean>(THUMB_TIERED_PARAM) == true,
            )
        }
    }
}