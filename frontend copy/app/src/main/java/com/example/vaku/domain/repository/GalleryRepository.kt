package com.example.vaku.domain.repository

import com.example.vaku.domain.model.GalleryLayout
import com.example.vaku.domain.model.MediaImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Photos the user allows Vaku to use: hidden albums and hidden photos are filtered out. */
interface GalleryRepository {
    val isLoaded: StateFlow<Boolean>

    /**
     * Shared and replayed: the splash screen, Home, Search and Collections all receive the very same list instance,
     * so work done on it once (see [layoutFor]) is not repeated.
     */
    val visibleImages: Flow<List<MediaImage>>

    /**
     * Sections and albums for [images] (newest first). The splash screen computes this while it plays; Home then gets
     * the finished result. Only the last list is remembered, and only for the day it was built.
     */
    fun layoutFor(images: List<MediaImage>): GalleryLayout

    fun refresh()
}
