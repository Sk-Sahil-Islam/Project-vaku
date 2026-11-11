package com.example.vaku.di

import android.content.Context
import androidx.room.Room
import com.example.vaku.data.local.MIGRATION_1_2
import com.example.vaku.data.local.PhotoHashDao
import com.example.vaku.data.local.PlaceDao
import com.example.vaku.data.local.PlaceDatabase
import com.example.vaku.data.local.UploadQueueDao
import com.example.vaku.data.local.VakuDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): VakuDatabase =
        Room.databaseBuilder(context, VakuDatabase::class.java, "vaku.db")
            // v1 -> v2: adds the upload queue tables, keeps the photo hashes
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun providePhotoHashDao(db: VakuDatabase): PhotoHashDao = db.photoHashDao()

    @Provides
    fun provideUploadQueueDao(db: VakuDatabase): UploadQueueDao = db.uploadQueueDao()

    // Photo locations are derived from the gallery and can always be rebuilt, so a schema change just starts over.
    @Provides
    @Singleton
    fun providePlaceDatabase(@ApplicationContext context: Context): PlaceDatabase =
        Room.databaseBuilder(context, PlaceDatabase::class.java, "places.db")
            .fallbackToDestructiveMigration(true)
            .build()

    @Provides
    fun providePlaceDao(db: PlaceDatabase): PlaceDao = db.placeDao()
}