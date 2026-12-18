package com.example.vaku.data.repository

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.repository.MediaRepository

/** Reads the photos that are really on the phone through MediaStore. */
@Singleton
class MediaRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _images = MutableStateFlow<List<MediaImage>>(emptyList())
    override val images: StateFlow<List<MediaImage>> = _images.asStateFlow()

    /**
     * Photos in the SYSTEM trash (Android 11+): the same trash the phone's own gallery uses. Android deletes them for
     * good about 30 days after they were trashed, so nothing here has to purge anything. Empty on older phones.
     */
    private val _trashed = MutableStateFlow<List<MediaImage>>(emptyList())
    override val trashed: StateFlow<List<MediaImage>> = _trashed.asStateFlow()

    /** photo id -> the moment Android will delete it for good (epoch millis). */
    private val _trashExpiresAt = MutableStateFlow<Map<Long, Long>>(emptyMap())
    override val trashExpiresAt: StateFlow<Map<Long, Long>> = _trashExpiresAt.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    override val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private var job: Job? = null

    init {
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    refresh(delayMs = 400)
                }
            },
        )
        refresh()
    }

    override fun refresh(delayMs: Long) {
        job?.cancel()
        job = scope.launch {
            if (delayMs > 0) delay(delayMs)
            val live = queryImages(trashedOnly = false)
            // The trash is a bonus on top of the gallery: if a phone's MediaStore balks at it, the gallery still loads
            val bin = runCatching { queryImages(trashedOnly = true) }.getOrElse { Query(emptyList(), emptyMap()) }
            ensureActive()
            _images.value = live.images
            _trashed.value = bin.images
            _trashExpiresAt.value = bin.expiresAt
            _isLoaded.value = true
        }
    }

    private class Query(val images: List<MediaImage>, val expiresAt: Map<Long, Long>)

    /** [trashedOnly]: the photos in the system trash instead of the normal ones (they are hidden from normal queries). */
    private fun queryImages(trashedOnly: Boolean): Query {
        if (trashedOnly && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return Query(emptyList(), emptyMap())
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = listOfNotNull(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.ORIENTATION,
            MediaStore.Images.Media.DATE_EXPIRES.takeIf { trashedOnly },
        ).toTypedArray()
        val result = ArrayList<MediaImage>()
        val expiresAt = HashMap<Long, Long>()
        try {
            val cursor = if (trashedOnly) {
                val args = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY) }
                context.contentResolver.query(collection, projection, args, null)
            } else {
                context.contentResolver.query(collection, projection, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")
            }
            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val takenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val bucketIdCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val modifiedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val widthCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val orientationCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.ORIENTATION)
                val expiresCol = if (trashedOnly) c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_EXPIRES) else -1

                val cal = Calendar.getInstance()
                val locale = Locale.getDefault()
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val taken = c.getLong(takenCol).takeIf { it > 0 } ?: (c.getLong(addedCol) * 1000)
                    val name = c.getString(nameCol).orEmpty()
                    val albumName = c.getString(bucketNameCol) ?: "Unknown"

                    cal.timeInMillis = taken
                    val monthLong = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, locale).orEmpty()
                    val monthShort = cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, locale).orEmpty()
                    val weekday = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, locale).orEmpty()
                    val year = cal.get(Calendar.YEAR)

                    // MediaStore reports the stored pixels; a 90/270 EXIF rotation swaps what the user sees
                    val rawW = c.getInt(widthCol)
                    val rawH = c.getInt(heightCol)
                    val rotated = c.getInt(orientationCol).let { it == 90 || it == 270 }

                    result += MediaImage(
                        id = id,
                        // Trashed photos are hidden from normal access: this link says "I know it is in the trash",
                        // so their thumbnails and the full photo can still be shown in Recently Deleted
                        uri = ContentUris.withAppendedId(collection, id).let { base ->
                            // MediaStore.setIncludeTrashed() is gone from the public SDK; it only added this parameter
                            if (trashedOnly) base.buildUpon().appendQueryParameter("includeTrashed", "1").build() else base
                        },
                        name = name,
                        takenAt = taken,
                        albumId = c.getLong(bucketIdCol),
                        albumName = albumName,
                        searchText = "$name $albumName $monthLong $monthShort $weekday $year".lowercase(),
                        size = c.getLong(sizeCol),
                        dateModified = c.getLong(modifiedCol),
                        width = if (rotated) rawH else rawW,
                        height = if (rotated) rawW else rawH,
                    )
                    if (expiresCol >= 0) {
                        // seconds; if the system gave none, assume the usual 30 days from now
                        val seconds = c.getLong(expiresCol)
                        expiresAt[id] = if (seconds > 0) seconds * 1000 else System.currentTimeMillis() + THIRTY_DAYS_MS
                    }
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        }
        return Query(result.sortedByDescending { it.takenAt }, expiresAt)
    }

    private companion object {
        const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000
    }
}