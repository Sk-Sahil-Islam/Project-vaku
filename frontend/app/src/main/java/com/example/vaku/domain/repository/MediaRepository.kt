package com.example.vaku.domain.repository

import com.example.vaku.domain.model.MediaImage
import kotlinx.coroutines.flow.StateFlow

/** Reads the photos that are really on the phone through MediaStore. */
interface MediaRepository {
    val images: StateFlow<List<MediaImage>>

    val trashed: StateFlow<List<MediaImage>>

    val trashExpiresAt: StateFlow<Map<Long, Long>>

    val isLoaded: StateFlow<Boolean>

    fun refresh(delayMs: Long = 0)
}
