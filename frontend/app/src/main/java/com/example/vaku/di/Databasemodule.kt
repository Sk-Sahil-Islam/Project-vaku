package com.example.vaku.di

import android.content.Context
import androidx.room.Room
import com.example.vaku.data.local.PhotoHashDao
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
        Room.databaseBuilder(context, VakuDatabase::class.java, "vaku.db").build()

    @Provides
    fun providePhotoHashDao(db: VakuDatabase): PhotoHashDao = db.photoHashDao()
}