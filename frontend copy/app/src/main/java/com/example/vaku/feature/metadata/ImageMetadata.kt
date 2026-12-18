package com.example.vaku.feature.metadata

import androidx.exifinterface.media.ExifInterface
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class ImageFormat { JPEG, PNG, OTHER }

/**
 * Changes the hidden info inside a photo file WITHOUT touching the pixels (no re-compression, no quality loss).
 * Everything here works on plain [File]s; the app copies the photo to its cache first.
 *
 *  - [stripJpeg] / [stripPng]: remove location, camera, dates, software, thumbnails, XMP, IPTC and comments.
 *    The orientation is kept (otherwise rotated photos would show sideways) and, if asked, the date taken (so the
 *    photo keeps its place in the gallery). Colour profiles are kept so colours don't change.
 *  - [setLocation] / [clearLocation]: write or remove only the GPS position.
 */
object ImageMetadata {

    private const val BUFFER = 64 * 1024

    // ---------------------------------------------------------------- format

    fun detectFormat(file: File): ImageFormat {
        val head = ByteArray(8)
        val read = FileInputStream(file).use { it.read(head) }
        return when {
            read >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> ImageFormat.JPEG
            read >= 8 && head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() &&
                    head[2] == 'N'.code.toByte() && head[3] == 'G'.code.toByte() -> ImageFormat.PNG
            else -> ImageFormat.OTHER
        }
    }

    // ---------------------------------------------------------------- JPEG: remove everything hidden

    /** What survives the cleaning: the way the photo is turned and, optionally, when it was taken. */
    data class KeepInfo(
        val orientation: Int = ExifInterface.ORIENTATION_NORMAL,
        val dateTime: String? = null,
        val dateOriginal: String? = null,
    )

    /** Reads what [stripJpeg] has to keep. Dates are only read when [keepDate] is true. */
    fun readKeepInfo(file: File, keepDate: Boolean): KeepInfo {
        val exif = ExifInterface(file.absolutePath)
        return KeepInfo(
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL),
            dateTime = if (keepDate) exif.getAttribute(ExifInterface.TAG_DATETIME) else null,
            dateOriginal = if (keepDate) exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) else null,
        )
    }

    /**
     * Copies [src] to [dst] keeping only what is needed to show the picture. Anything stored after the end of the
     * image (the video of a Motion Photo, an HDR gain map) is dropped too, because without its index it could not be
     * reached any more and would just be hidden baggage.
     */
    fun stripJpeg(src: File, dst: File, keepDate: Boolean) = stripJpeg(src, dst, readKeepInfo(src, keepDate))

    fun stripJpeg(src: File, dst: File, keep: KeepInfo) {
        FileInputStream(src).use { input -> FileOutputStream(dst).use { output -> stripJpegStream(input, output, keep) } }
    }

    /** The cleaning itself, on plain streams (no Android classes), so it can be unit-tested on the computer. */
    internal fun stripJpegStream(source: InputStream, sink: OutputStream, keep: KeepInfo) {
        val keptExif = buildMinimalExif(keep.orientation, keep.dateOriginal, keep.dateTime)
        val input = DataInputStream(BufferedInputStream(source, BUFFER))
        val out = BufferedOutputStream(sink, BUFFER)

        if (input.read() != 0xFF || input.read() != 0xD8) throw IOException("Not a JPEG")
        out.write(0xFF)
        out.write(0xD8)

        var exifPending = keptExif != null
        fun writeKeptExif() {
            if (exifPending && keptExif != null) {
                val length = keptExif.size + 2
                out.write(0xFF); out.write(0xE1)
                out.write(length shr 8); out.write(length and 0xFF)
                out.write(keptExif)
                exifPending = false
            }
        }

        var marker = nextMarker(input)
        var finished = false
        while (marker != -1 && !finished) {
            when {
                marker == 0xD9 -> {                        // end of image: whatever follows is dropped
                    writeKeptExif()
                    out.write(0xFF); out.write(0xD9)
                    finished = true
                }
                marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7 -> {   // markers without a length
                    out.write(0xFF); out.write(marker)
                    marker = nextMarker(input)
                }
                else -> {
                    val length = input.readUnsignedShort()
                    if (length < 2) throw IOException("Broken JPEG")
                    val payload = ByteArray(length - 2)
                    input.readFully(payload)
                    if (keepSegment(marker, payload)) {
                        // The EXIF block goes right after the JFIF header (APP0), before everything else
                        if (marker != 0xE0) writeKeptExif()
                        out.write(0xFF); out.write(marker)
                        out.write(length shr 8); out.write(length and 0xFF)
                        out.write(payload)
                    }
                    marker = if (marker == 0xDA) copyScanData(input, out) else nextMarker(input)
                }
            }
        }
        if (!finished) throw IOException("Broken JPEG")
        out.flush()
    }

    /** Which segments stay: the picture itself and the colour profile. Everything that can carry info goes. */
    private fun keepSegment(marker: Int, payload: ByteArray): Boolean = when (marker) {
        0xE0 -> startsWith(payload, "JFIF\u0000")           // JFIF header; drops JFXX thumbnails
        0xE2 -> startsWith(payload, "ICC_PROFILE\u0000")    // colour profile; drops FlashPix / MPF
        0xEE -> true                                         // Adobe colour transform
        in 0xE1..0xEF, 0xFE -> false                         // EXIF, XMP, IPTC, other APPn, comments
        else -> true                                         // tables, frame and scan headers
    }

    private fun startsWith(bytes: ByteArray, prefix: String): Boolean {
        if (bytes.size < prefix.length) return false
        for (i in prefix.indices) if (bytes[i] != prefix[i].code.toByte()) return false
        return true
    }

    /** Next marker byte, skipping padding. -1 at the end of the stream. */
    private fun nextMarker(input: DataInputStream): Int {
        var b = input.read()
        while (b != -1 && b != 0xFF) b = input.read()
        while (b == 0xFF) b = input.read()
        return b
    }

    /** Copies the compressed picture data of one scan and returns the marker that ends it (-1 at the end of the stream). */
    private fun copyScanData(input: DataInputStream, out: OutputStream): Int {
        while (true) {
            val b = input.read()
            if (b == -1) return -1
            if (b != 0xFF) {
                out.write(b)
                continue
            }
            var next = input.read()
            while (next == 0xFF) next = input.read()
            if (next == -1) return -1
            if (next == 0x00 || next in 0xD0..0xD7) {          // an escaped 0xFF or a restart marker is picture data
                out.write(0xFF); out.write(next)
            } else {
                return next
            }
        }
    }

    /**
     * A tiny EXIF block holding only what keeps the photo looking right: orientation and, optionally, the date.
     * Returns null when there is nothing to keep.
     */
    internal fun buildMinimalExif(orientation: Int, dateOriginal: String?, dateTime: String?): ByteArray? {
        val orient = if (orientation in 2..8) orientation else 0
        val modified = (dateTime ?: dateOriginal)?.takeIf { it.length == 19 }
        val original = (dateOriginal ?: dateTime)?.takeIf { it.length == 19 }
        if (orient == 0 && modified == null && original == null) return null

        val entries0 = (if (orient != 0) 1 else 0) + (if (modified != null) 1 else 0) + (if (original != null) 1 else 0)
        val ifd0Size = 2 + entries0 * 12 + 4
        var next = 8 + ifd0Size
        val modifiedAt = if (modified != null) next.also { next += 20 } else 0
        val exifIfdAt = if (original != null) next.also { next += 2 + 12 + 4 } else 0
        val originalAt = if (original != null) next.also { next += 20 } else 0

        val tiff = ByteBuffer.allocate(next).order(ByteOrder.BIG_ENDIAN)
        tiff.put('M'.code.toByte()).put('M'.code.toByte()).putShort(0x002A).putInt(8)

        tiff.putShort(entries0.toShort())
        if (orient != 0) tiff.putShort(0x0112).putShort(3).putInt(1).putShort(orient.toShort()).putShort(0)
        if (modified != null) tiff.putShort(0x0132).putShort(2).putInt(20).putInt(modifiedAt)
        if (original != null) tiff.putShort(0x8769.toShort()).putShort(4).putInt(1).putInt(exifIfdAt)
        tiff.putInt(0)
        if (modified != null) tiff.put(ascii20(modified))
        if (original != null) {
            tiff.putShort(1)
            tiff.putShort(0x9003.toShort()).putShort(2).putInt(20).putInt(originalAt)
            tiff.putInt(0)
            tiff.put(ascii20(original))
        }
        return "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + tiff.array()
    }

    private fun ascii20(text: String): ByteArray = text.toByteArray(Charsets.US_ASCII).copyOf(20)   // pads with a 0 byte

    // ---------------------------------------------------------------- PNG: remove everything hidden

    private val PNG_DROP = setOf("eXIf", "tEXt", "zTXt", "iTXt", "tIME")

    fun stripPng(src: File, dst: File) {
        DataInputStream(BufferedInputStream(FileInputStream(src), BUFFER)).use { input ->
            DataOutputStream(BufferedOutputStream(FileOutputStream(dst), BUFFER)).use { out ->
                val signature = ByteArray(8)
                input.readFully(signature)
                out.write(signature)
                while (true) {
                    val length = try { input.readInt() } catch (_: EOFException) { break }
                    val typeBytes = ByteArray(4)
                    input.readFully(typeBytes)
                    val type = String(typeBytes, Charsets.US_ASCII)
                    if (type in PNG_DROP) {
                        skip(input, length.toLong() + 4)            // data + CRC
                    } else {
                        out.writeInt(length)
                        out.write(typeBytes)
                        copy(input, out, length.toLong() + 4)
                    }
                    if (type == "IEND") break
                }
            }
        }
    }

    private fun copy(input: InputStream, out: OutputStream, count: Long) {
        val buffer = ByteArray(BUFFER)
        var left = count
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n < 0) throw EOFException()
            out.write(buffer, 0, n)
            left -= n
        }
    }

    private fun skip(input: InputStream, count: Long) {
        val buffer = ByteArray(BUFFER)
        var left = count
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n < 0) throw EOFException()
            left -= n
        }
    }

    // ---------------------------------------------------------------- location (JPEG)

    private val GPS_TAGS by lazy {
        listOf(
            ExifInterface.TAG_GPS_VERSION_ID,
            ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_SATELLITES, ExifInterface.TAG_GPS_STATUS, ExifInterface.TAG_GPS_MEASURE_MODE,
            ExifInterface.TAG_GPS_DOP, ExifInterface.TAG_GPS_SPEED_REF, ExifInterface.TAG_GPS_SPEED,
            ExifInterface.TAG_GPS_TRACK_REF, ExifInterface.TAG_GPS_TRACK,
            ExifInterface.TAG_GPS_IMG_DIRECTION_REF, ExifInterface.TAG_GPS_IMG_DIRECTION,
            ExifInterface.TAG_GPS_MAP_DATUM,
            ExifInterface.TAG_GPS_DEST_LATITUDE_REF, ExifInterface.TAG_GPS_DEST_LATITUDE,
            ExifInterface.TAG_GPS_DEST_LONGITUDE_REF, ExifInterface.TAG_GPS_DEST_LONGITUDE,
            ExifInterface.TAG_GPS_DEST_BEARING_REF, ExifInterface.TAG_GPS_DEST_BEARING,
            ExifInterface.TAG_GPS_DEST_DISTANCE_REF, ExifInterface.TAG_GPS_DEST_DISTANCE,
            ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_AREA_INFORMATION,
        )
    }

    /** Writes a position into the file. Everything else in the EXIF block stays. JPEG only. */
    fun setLocation(file: File, latitude: Double, longitude: Double) {
        val exif = ExifInterface(file.absolutePath)
        GPS_TAGS.forEach { exif.setAttribute(it, null) }          // no leftovers from an old position
        exif.setLatLong(latitude, longitude)
        exif.saveAttributes()
    }

    /** Removes the position (and everything GPS) from the file. JPEG only. */
    fun clearLocation(file: File) {
        val exif = ExifInterface(file.absolutePath)
        GPS_TAGS.forEach { exif.setAttribute(it, null) }
        exif.saveAttributes()
    }

    // ---------------------------------------------------------------- date taken (JPEG)

    /**
     * Writes the date and time the photo was taken into the file (in the phone's time zone, like cameras do).
     * Everything else in the EXIF block stays. JPEG only.
     */
    fun setDateTaken(file: File, millis: Long) {
        val zone = TimeZone.getDefault()
        val stamp = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = zone }.format(Date(millis))
        val offsetMinutes = zone.getOffset(millis) / 60_000
        val offset = String.format(
            Locale.US, "%s%02d:%02d",
            if (offsetMinutes < 0) "-" else "+", abs(offsetMinutes) / 60, abs(offsetMinutes) % 60,
        )
        val exif = ExifInterface(file.absolutePath)
        listOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_DATETIME)
            .forEach { exif.setAttribute(it, stamp) }
        // The old fractions of a second belong to the old time
        listOf(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED, ExifInterface.TAG_SUBSEC_TIME)
            .forEach { exif.setAttribute(it, null) }
        listOf(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED, ExifInterface.TAG_OFFSET_TIME)
            .forEach { exif.setAttribute(it, offset) }
        exif.saveAttributes()
    }

    // ---------------------------------------------------------------- typing coordinates

    /** "12.9716, 77.5946" (comma, space or semicolon between the two numbers). Null if it isn't a valid position. */
    fun parseLatLong(text: String): Pair<Double, Double>? {
        val parts = text.trim().split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
    }

    fun formatLatLong(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
}