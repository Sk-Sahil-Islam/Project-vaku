package com.example.vaku.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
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

/** Reads the photos that are really on the phone through MediaStore. */
@Singleton
class MediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _images = MutableStateFlow<List<MediaImage>>(emptyList())
    val images: StateFlow<List<MediaImage>> = _images.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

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

    fun refresh(delayMs: Long = 0) {
        job?.cancel()
        job = scope.launch {
            if (delayMs > 0) delay(delayMs)
            val list = queryImages()
            ensureActive()
            _images.value = list
            _isLoaded.value = true
        }
    }

    private fun queryImages(): List<MediaImage> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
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
        )
        val result = ArrayList<MediaImage>()
        try {
            context.contentResolver.query(
                collection, projection, null, null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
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
                        uri = ContentUris.withAppendedId(collection, id),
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
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        }
        return result.sortedByDescending { it.takenAt }
    }
}