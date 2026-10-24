package com.example.vaku

import android.app.Application
import android.os.Build
import androidx.annotation.RequiresApi
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import com.example.vaku.ui.presentation.common.MediaStoreThumbnailFetcher
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class VakuApplication: Application(), ImageLoaderFactory {
    @RequiresApi(Build.VERSION_CODES.Q)
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(MediaStoreThumbnailFetcher.Factory()) }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .crossfade(false)
            .build()
}