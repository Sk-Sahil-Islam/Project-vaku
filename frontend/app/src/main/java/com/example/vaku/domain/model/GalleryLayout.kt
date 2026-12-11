package com.example.vaku.domain.model

/** The Home screen's day sections and albums for one list of photos, built once. */
class GalleryLayout(
    val source: List<MediaImage>,
    val sections: List<PhotoSection>,
    val albums: List<Album>,
    /** Day the section titles ("Today", "Yesterday") were written for. */
    val day: Long,
)
