package com.example.vaku.feature.viewer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import com.example.vaku.domain.model.MediaImage
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt

/** Longest side of the photo shown while editing. Small = smooth sliders. */
internal const val EDIT_PREVIEW_SIDE = 2048

/** Longest side of the saved copy. Bigger photos are scaled down so a low-end phone doesn't run out of memory. */
private val EXPORT_SIDES = intArrayOf(4096, 2560, 1920)

/** The part of the photo that is kept, as fractions (0..1) of the rotated photo. */
@Immutable
data class Crop(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val width get() = r - l
    val height get() = b - t
}

/** Shapes the crop box can be locked to. [value] is width / height; null = free (Original is worked out from the photo). */
enum class CropRatio(val label: String, val value: Float?) {
    Free("Free", null),
    Original("Original", null),
    Square("1:1", 1f),
    R4x3("4:3", 4f / 3f),
    R3x4("3:4", 3f / 4f),
    R16x9("16:9", 16f / 9f),
    R9x16("9:16", 9f / 16f),
}

enum class PhotoFilter(val label: String) {
    None("Original"), Vivid("Vivid"), Warm("Warm"), Cool("Cool"), Fade("Fade"), Mono("Mono"), Noir("Noir"), Sepia("Sepia"),
}

/** Everything the person changed. All "0" / default = the photo is untouched. Sliders run from -1 to 1 (noise reduction 0 to 1). */
@Immutable
data class EditState(
    /** Quarter turns clockwise (0..3), applied after [flipped]. */
    val rotation: Int = 0,
    val flipped: Boolean = false,
    val crop: Crop = Crop(),
    val ratio: CropRatio = CropRatio.Free,
    /** Light and tone. Exposure, brilliance, highlights and shadows are worked out per pixel (see PhotoEditDetail.kt). */
    val exposure: Float = 0f,
    val brilliance: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val contrast: Float = 0f,
    val brightness: Float = 0f,
    /** Colour. Vibrance is per pixel; the others go through the colour matrix. */
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    /** -1 = green, +1 = magenta. */
    val tint: Float = 0f,
    /** Detail. All per pixel. Sharpness below 0 softens. Noise reduction runs 0..1. */
    val sharpness: Float = 0f,
    val definition: Float = 0f,
    val noiseReduction: Float = 0f,
    /** +1 = dark edges, -1 = light edges. Drawn over the picture after the crop. */
    val vignette: Float = 0f,
    val filter: PhotoFilter = PhotoFilter.None,
    /** How strongly the filter is applied: 0 = not at all, 1 = full. */
    val filterStrength: Float = 1f,
    /** Free tilt in degrees, -45..45 (positive = clockwise). Applied after the quarter turns and the mirror, before the crop. */
    val straighten: Float = 0f,
) {
    val hasChanges: Boolean get() = this != EditState()
}

// ───────────────────────────── colour ─────────────────────────────

private fun cm(vararg v: Float) = ColorMatrix(v)

private fun filterMatrix(filter: PhotoFilter): ColorMatrix = when (filter) {
    PhotoFilter.None -> ColorMatrix()
    PhotoFilter.Vivid -> ColorMatrix().apply { setSaturation(1.45f); postConcat(contrastMatrix(1.1f, 0f)) }
    PhotoFilter.Warm -> cm(
        1.10f, 0f, 0f, 0f, 8f,
        0f, 1.00f, 0f, 0f, 0f,
        0f, 0f, 0.88f, 0f, -8f,
        0f, 0f, 0f, 1f, 0f,
    )
    PhotoFilter.Cool -> cm(
        0.90f, 0f, 0f, 0f, -8f,
        0f, 1.00f, 0f, 0f, 0f,
        0f, 0f, 1.12f, 0f, 8f,
        0f, 0f, 0f, 1f, 0f,
    )
    PhotoFilter.Fade -> ColorMatrix().apply { setSaturation(0.75f); postConcat(contrastMatrix(0.82f, 22f)) }
    PhotoFilter.Mono -> ColorMatrix().apply { setSaturation(0f); postConcat(contrastMatrix(1.08f, 0f)) }
    PhotoFilter.Noir -> ColorMatrix().apply { setSaturation(0f); postConcat(contrastMatrix(1.35f, -12f)) }
    PhotoFilter.Sepia -> cm(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** Fades a filter in: 0 = no change to the photo, 1 = the full filter. A colour matrix blends cell by cell. */
private fun blendWithIdentity(m: ColorMatrix, strength: Float): ColorMatrix {
    if (strength >= 1f) return m
    val id = ColorMatrix().array
    val a = m.array
    return ColorMatrix(FloatArray(20) { id[it] + (a[it] - id[it]) * strength.coerceIn(0f, 1f) })
}

/** Contrast around mid-grey, then a brightness shift (offset in 0..255 units, like Android's ColorMatrix). */
private fun contrastMatrix(contrast: Float, offset: Float): ColorMatrix {
    val t = 128f * (1f - contrast) + offset
    return cm(
        contrast, 0f, 0f, 0f, t,
        0f, contrast, 0f, 0f, t,
        0f, 0f, contrast, 0f, t,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** The filter followed by saturation, contrast, brightness, warmth and tint, as one 4x5 matrix. Same layout Compose's ColorMatrix uses. */
fun EditState.colorMatrixValues(): FloatArray {
    val m = ColorMatrix(blendWithIdentity(filterMatrix(filter), filterStrength))
    if (saturation != 0f) m.postConcat(ColorMatrix().apply { setSaturation((1f + saturation).coerceIn(0f, 2f)) })
    if (contrast != 0f || brightness != 0f) {
        m.postConcat(contrastMatrix(1f + contrast * 0.6f, brightness * 0.3f * 255f))
    }
    if (warmth != 0f) {
        m.postConcat(
            cm(
                1f + 0.16f * warmth, 0f, 0f, 0f, 14f * warmth,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f - 0.16f * warmth, 0f, -14f * warmth,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }
    if (tint != 0f) {
        // Positive = magenta (less green, a little more red and blue), negative = green
        m.postConcat(
            cm(
                1f + 0.06f * tint, 0f, 0f, 0f, 5f * tint,
                0f, 1f - 0.12f * tint, 0f, 0f, -10f * tint,
                0f, 0f, 1f + 0.06f * tint, 0f, 5f * tint,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }
    return m.array.copyOf()
}

/** Colour matrix of just one filter, for the small filter previews. */
fun filterMatrixValues(filter: PhotoFilter): FloatArray = filterMatrix(filter).array.copyOf()

// ───────────────────────────── geometry ─────────────────────────────

/**
 * How much the photo has to be enlarged so that, once tilted by [angleDeg], it still covers the whole
 * [w] x [h] frame (no empty corners). 1 when there is no tilt.
 */
internal fun straightenScale(angleDeg: Float, w: Int, h: Int): Float {
    if (angleDeg == 0f || w <= 0 || h <= 0) return 1f
    val a = Math.toRadians(abs(angleDeg).toDouble())
    val c = cos(a)
    val s = sin(a)
    val k = max((w * c + h * s) / w, (w * s + h * c) / h)
    return (k * 1.002).toFloat()   // a hair extra so no sliver of background shows at the edge
}

/** Moves a point of the photo: first the mirror (if any), then [quarterTurns] clockwise. */
internal fun transformMatrix(w: Int, h: Int, quarterTurns: Int, flipped: Boolean): Matrix {
    val m = Matrix()
    m.postTranslate(-w / 2f, -h / 2f)
    if (flipped) m.postScale(-1f, 1f)
    m.postRotate(90f * quarterTurns)
    val odd = quarterTurns % 2 != 0
    m.postTranslate((if (odd) h else w) / 2f, (if (odd) w else h) / 2f)
    return m
}

/** The photo turned / mirrored. Used for the editing preview. */
internal fun transformed(src: Bitmap, quarterTurns: Int, flipped: Boolean): Bitmap {
    if (quarterTurns % 4 == 0 && !flipped) return src
    val odd = quarterTurns % 2 != 0
    val out = Bitmap.createBitmap(if (odd) src.height else src.width, if (odd) src.width else src.height, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(src, transformMatrix(src.width, src.height, quarterTurns, flipped), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

// ───────────────────────────── decoding ─────────────────────────────

/** Decodes the photo upright (EXIF rotation applied), in software memory, with its longest side at most [maxSide]. */
internal fun decodeUpright(context: Context, uri: Uri, maxSide: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) {
                val f = maxSide / longest.toFloat()
                decoder.setTargetSize(
                    (info.size.width * f).roundToInt().coerceAtLeast(1),
                    (info.size.height * f).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val raw = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val orientation = context.contentResolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return raw
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}

// ───────────────────────────── export ─────────────────────────────

/**
 * Turns, mirrors, tilts, crops and colours [source], then draws the vignette on the result.
 * If a per-pixel setting is used (highlights, sharpness...) a worked copy of the photo is made first and thrown away after.
 */
internal fun renderEdit(source: Bitmap, state: EditState): Bitmap {
    val detail = state.detail()
    val working = if (detail.isIdentity) source else applyDetail(source, detail)
    try {
        return renderGeometry(working, state)
    } finally {
        if (working !== source) working.recycle()
    }
}

private fun renderGeometry(source: Bitmap, state: EditState): Bitmap {
    val odd = state.rotation % 2 != 0
    val tw = if (odd) source.height else source.width
    val th = if (odd) source.width else source.height
    val left = (state.crop.l * tw).roundToInt().coerceIn(0, tw - 1)
    val top = (state.crop.t * th).roundToInt().coerceIn(0, th - 1)
    val w = (state.crop.width * tw).roundToInt().coerceIn(1, tw - left)
    val h = (state.crop.height * th).roundToInt().coerceIn(1, th - top)

    val m = transformMatrix(source.width, source.height, state.rotation, state.flipped)
    if (state.straighten != 0f) {
        val k = straightenScale(state.straighten, tw, th)
        m.postRotate(state.straighten, tw / 2f, th / 2f)
        m.postScale(k, k, tw / 2f, th / 2f)
    }
    m.postTranslate(-left.toFloat(), -top.toFloat())

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(state.colorMatrixValues()))
    val canvas = Canvas(out)
    canvas.drawBitmap(source, m, paint)
    drawVignette(canvas, w, h, state.vignette)
    return out
}

/** The vignette over a finished picture of [w] x [h]. An ellipse through the corners, so it follows the shape of the picture. */
private fun drawVignette(canvas: Canvas, w: Int, h: Int, strength: Float) {
    val look = vignetteLook(strength) ?: return
    val base = if (look.lightens) 255 else 0
    val colors = IntArray(look.positions.size) { android.graphics.Color.argb((look.alphas[it] * 255f).roundToInt(), base, base, base) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = RadialGradient(0f, 0f, w / sqrt(2f), colors, look.positions, Shader.TileMode.CLAMP)
    canvas.save()
    canvas.translate(w / 2f, h / 2f)
    canvas.scale(1f, h / w.toFloat())
    canvas.drawRect(-w / 2f, -w / 2f, w / 2f, w / 2f, paint)
    canvas.restore()
}

/**
 * Saves the edited photo as a NEW photo next to the original; the original is never touched.
 * [keepInfo]: copy the date, camera and location of the original into the copy.
 * Returns the new photo's uri, or a failure with a message that can be shown as is.
 */
fun saveEditedCopy(context: Context, photo: MediaImage, state: EditState, keepInfo: Boolean): Result<Uri> {
    var rendered: Bitmap? = null
    for (side in EXPORT_SIDES) {
        try {
            val source = decodeUpright(context, photo.uri, side)
                ?: return Result.failure(IOException("Couldn't open this photo"))
            rendered = renderEdit(source, state)
            if (source !== rendered) source.recycle()
            break
        } catch (_: OutOfMemoryError) {
            rendered = null
        } catch (e: Exception) {
            return Result.failure(IOException("Couldn't open this photo"))
        }
    }
    val bitmap = rendered ?: return Result.failure(IOException("This photo is too big to edit on this phone"))

    return try {
        Result.success(writeCopy(context, photo, bitmap, keepInfo))
    } catch (e: SecurityException) {
        Result.failure(IOException("Android didn't allow saving the copy"))
    } catch (e: Exception) {
        Result.failure(IOException("Couldn't save the edited photo"))
    } finally {
        bitmap.recycle()
    }
}

private class Original(val relativePath: String?, val dataPath: String?, val dateTaken: Long, val mime: String?)

@Suppress("DEPRECATION")
private fun readOriginal(context: Context, uri: Uri): Original {
    val projection = arrayOf(
        MediaStore.Images.Media.RELATIVE_PATH.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q },
        MediaStore.Images.Media.DATA.takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q },
        MediaStore.Images.Media.DATE_TAKEN,
        MediaStore.Images.Media.MIME_TYPE,
    ).filterNotNull().toTypedArray()
    context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            fun str(name: String) = c.getColumnIndex(name).takeIf { it >= 0 }?.let { c.getString(it) }
            return Original(
                relativePath = str(MediaStore.Images.Media.RELATIVE_PATH),
                dataPath = str(MediaStore.Images.Media.DATA),
                dateTaken = c.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN).takeIf { it >= 0 }?.let { c.getLong(it) } ?: 0L,
                mime = str(MediaStore.Images.Media.MIME_TYPE),
            )
        }
    }
    return Original(null, null, 0L, null)
}

@Suppress("DEPRECATION")
private fun writeCopy(context: Context, photo: MediaImage, bitmap: Bitmap, keepInfo: Boolean): Uri {
    val resolver = context.contentResolver
    val original = readOriginal(context, photo.uri)
    val png = original.mime == "image/png"
    val mime = if (png) "image/png" else "image/jpeg"
    val ext = if (png) "png" else "jpg"
    val base = photo.name.substringBeforeLast('.', photo.name).removeSuffix("_edited").ifBlank { "Photo" }

    val values = ContentValues().apply {
        put(MediaStore.Images.Media.MIME_TYPE, mime)
        // Same date as the original, so the copy sits right next to it in the gallery
        put(MediaStore.Images.Media.DATE_TAKEN, original.dateTaken.takeIf { it > 0 } ?: photo.takenAt)
    }

    val uri: Uri
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        // Android only allows new photos in Pictures / DCIM: use the original's folder, otherwise Pictures/Vaku
        // (Android stores folders with a trailing slash, so both lists use that form)
        val folders = listOfNotNull(original.relativePath?.takeIf { it.isNotBlank() }, "${Environment.DIRECTORY_PICTURES}/Vaku")
            .map { it.trimEnd('/') + "/" }
        var created: Uri? = null
        for (folder in folders) {
            val name = uniqueNameQ(context, folder, base, ext)
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name)
            values.put(MediaStore.Images.Media.RELATIVE_PATH, folder)
            values.put(MediaStore.Images.Media.IS_PENDING, 1)
            created = try {
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            } catch (_: IllegalArgumentException) {
                null
            }
            if (created != null) break
        }
        uri = created ?: throw IOException("Couldn't create the photo")
    } else {
        val dir = original.dataPath?.let { File(it).parentFile }
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        dir.mkdirs()
        var file = File(dir, "${base}_edited.$ext")
        var n = 2
        while (file.exists()) file = File(dir, "${base}_edited_${n++}.$ext")
        values.put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
        values.put(MediaStore.Images.Media.DATA, file.absolutePath)
        uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("Couldn't create the photo")
    }

    try {
        val out = resolver.openOutputStream(uri) ?: throw IOException("Couldn't open the new photo")
        out.use {
            val ok = if (png) bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            else bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
            if (!ok) throw IOException("Couldn't write the photo")
        }
        if (keepInfo && !png) copyExif(context, photo.uri, uri)
    } catch (e: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw e
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
    }
    return uri
}

/** "Name_edited.jpg", or "Name_edited_2.jpg" when that already exists in the folder (Android 10+). */
private fun uniqueNameQ(context: Context, folder: String, base: String, ext: String): String {
    fun exists(name: String): Boolean = runCatching {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?",
            arrayOf(name, folder),
            null,
        )?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    var name = "${base}_edited.$ext"
    var n = 2
    while (exists(name)) name = "${base}_edited_${n++}.$ext"
    return name
}

/** Date, camera and location of the original into the copy (JPEG). The orientation is NOT copied: the pixels are already upright. */
private fun copyExif(context: Context, from: Uri, to: Uri) {
    val resolver = context.contentResolver
    val source = runCatching {
        // Android 10+ hides the location unless the original is asked for explicitly
        val original = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.setRequireOriginal(from) else from
        resolver.openInputStream(original)
    }.getOrNull() ?: resolver.openInputStream(from) ?: return
    val src = source.use { ExifInterface(it) }

    val tags = listOf(
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH,
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    )
    val pfd = resolver.openFileDescriptor(to, "rw") ?: return
    pfd.use {
        val dst = ExifInterface(it.fileDescriptor)
        tags.forEach { tag -> src.getAttribute(tag)?.let { value -> dst.setAttribute(tag, value) } }
        dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        dst.saveAttributes()
    }
}