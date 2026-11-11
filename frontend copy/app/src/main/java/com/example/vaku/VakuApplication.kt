package com.example.vaku

import android.app.Application
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import com.example.vaku.ui.presentation.common.MediaStoreThumbnailFetcher
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class VakuApplication : Application(), ImageLoaderFactory, Configuration.Provider {

    /** Lets WorkManager create workers that get their dependencies from Hilt (UploadWorker). */
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(MediaStoreThumbnailFetcher.Factory()) }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .crossfade(false)
            .build()
}