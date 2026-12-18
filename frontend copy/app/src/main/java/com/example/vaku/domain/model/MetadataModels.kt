package com.example.vaku.domain.model

import android.net.Uri

sealed interface LocationChange {
    data class Set(val latitude: Double, val longitude: Double) : LocationChange
    data object Clear : LocationChange
}

/** [keepDate]: keep the date taken, so the photo stays where it is in the gallery. */
data class StripOptions(val keepDate: Boolean = true)

/** One edit. Any part can be left null. The photo file is rewritten at most once. */
data class MetaEdit(
    /** New file name WITHOUT the extension (the extension stays). */
    val newBaseName: String? = null,
    val location: LocationChange? = null,
    val strip: StripOptions? = null,
    /** New date taken (epoch milliseconds). The gallery moves the photo; JPEG photos also get it written into the file. */
    val takenAt: Long? = null,
)

/** What the edit dialog needs to know about a photo. */
data class MetaInfo(
    val latitude: Double?,
    val longitude: Double?,
    /** Only JPEG photos can get or lose a position. */
    val canEditLocation: Boolean,
    val baseName: String,
    val extension: String,
)

data class MetaFailure(val name: String, val reason: String)

data class MetaReport(val changed: Int, val unchanged: Int, val failures: List<MetaFailure>)

/** An edit that was cut short (app killed, phone off) and needs the person's OK to put the original photo back. */
sealed interface Recovery {
    data object None : Recovery
    data class NeedsRestore(val name: String, val uri: Uri) : Recovery
}
