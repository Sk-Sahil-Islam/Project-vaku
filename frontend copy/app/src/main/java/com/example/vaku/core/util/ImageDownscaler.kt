package com.example.vaku.core.util

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Makes the small JPEG copy that is uploaded instead of the original.
 *
 * The server only needs ~224 px for CLIP, so we send the shortest side at
 * [SHORT_SIDE] (2x headroom). A 12 MP photo of 4-8 MB becomes roughly 60-150 KB.
 *
 *  - EXIF orientation is applied, so photos are upright (CLIP works better that way).
 *  - Re-encoding drops EXIF, so GPS location never leaves the phone.
 */
object ImageDownscaler {
    const val SHORT_SIDE = 448
    private const val JPEG_QUALITY = 90

    /** Small copies lose detail and give vague or wrong labels; 512 is clearly better than 256 and still fast. */
    const val LABEL_SHORT_SIDE = 512

    /** JPEG bytes, or null if the image can't be decoded (the caller then skips the photo). */
    fun toJpeg(resolver: ContentResolver, uri: Uri): ByteArray? {
        return try {
            val decoded = if (Build.VERSION.SDK_INT >= 28) decodeModern(resolver, uri)
            else decodeLegacy(resolver, uri)
            val bitmap = decoded?.let(::scaleToShortSide)?.let(::flattenOnWhite) ?: return null
            try {
                ByteArrayOutputStream(128 * 1024).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) return null
                    out.toByteArray()
                }
            } finally {
                bitmap.recycle()
            }
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /**
     * Small upright [Bitmap] for on-device analysis (ML Kit labeling): the same decoding as [toJpeg], but the
     * pixels go straight to the caller, with no JPEG encode and decode in between. The caller owns the bitmap.
     */
    fun toBitmap(resolver: ContentResolver, uri: Uri, shortSide: Int = LABEL_SHORT_SIDE): Bitmap? {
        return try {
            val decoded = if (Build.VERSION.SDK_INT >= 28) decodeModern(resolver, uri, shortSide)
            else decodeLegacy(resolver, uri, shortSide)
            decoded?.let { scaleToShortSide(it, shortSide) }?.let(::flattenOnWhite)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** Largest power-of-two sample size that still leaves the shortest side >= SHORT_SIDE. */
    private fun sampleSizeFor(shortest: Int, shortSide: Int = SHORT_SIDE): Int {
        var sample = 1
        while (shortest / (sample * 2) >= shortSide) sample *= 2
        return sample
    }

    /** API 28+: ImageDecoder samples while decoding (fast), applies EXIF rotation, supports HEIC. */
    private fun decodeModern(resolver: ContentResolver, uri: Uri, shortSide: Int = SHORT_SIDE): Bitmap? {
        val source = ImageDecoder.createSource(resolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // compress() can't read hardware bitmaps
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(
                sampleSizeFor(min(info.size.width, info.size.height), shortSide)
            )
        }
    }

    /** API < 28: BitmapFactory with inSampleSize, then rotate by hand from EXIF. */
    private fun decodeLegacy(resolver: ContentResolver, uri: Uri, shortSide: Int = SHORT_SIDE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(min(bounds.outWidth, bounds.outHeight), shortSide)
        }
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        val degrees = exifRotation(resolver, uri)
        if (degrees == 0) return bitmap

        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun exifRotation(resolver: ContentResolver, uri: Uri): Int {
        if (Build.VERSION.SDK_INT < 24) return 0   // ExifInterface(InputStream) needs API 24
        return try {
            resolver.openInputStream(uri)?.use { input ->
                when (
                    ExifInterface(input).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (e: Exception) {
            0
        }
    }

    /**
     * JPEG has no transparency: transparent pixels would come out black (stickers, some screenshots), which hurts
     * the search on the server. Images with an alpha channel are put on a white background first.
     */
    private fun flattenOnWhite(source: Bitmap): Bitmap {
        if (!source.hasAlpha()) return source
        val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, null)
        }
        source.recycle()
        return flat
    }

    /** Final resize so the shortest side is exactly SHORT_SIDE. Never upscales. */
    private fun scaleToShortSide(source: Bitmap, shortSide: Int = SHORT_SIDE): Bitmap {
        val shortest = min(source.width, source.height)
        if (shortest <= shortSide) return source

        val scale = shortSide.toFloat() / shortest
        val width = max(1, (source.width * scale).roundToInt())
        val height = max(1, (source.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(source, width, height, /* filter = */ true)
        if (scaled !== source) source.recycle()
        return scaled
    }
}