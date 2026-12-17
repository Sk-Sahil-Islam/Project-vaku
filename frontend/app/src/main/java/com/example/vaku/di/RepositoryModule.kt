package com.example.vaku.di

import com.example.vaku.data.repository.ActivityRepositoryImpl
import com.example.vaku.data.repository.GalleryRepositoryImpl
import com.example.vaku.data.repository.MediaRepositoryImpl
import com.example.vaku.data.repository.MetadataRepositoryImpl
import com.example.vaku.data.repository.PhotoHashRepositoryImpl
import com.example.vaku.data.repository.PhotoLabelRepositoryImpl
import com.example.vaku.data.repository.PlaceRepositoryImpl
import com.example.vaku.data.repository.PrivacyRepositoryImpl
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.repository.GalleryRepository
import com.example.vaku.domain.repository.MediaRepository
import com.example.vaku.domain.repository.MetadataRepository
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.repository.PhotoLabelRepository
import com.example.vaku.domain.repository.PlaceRepository
import com.example.vaku.domain.repository.PrivacyRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindMediaRepository(impl: MediaRepositoryImpl): MediaRepository

    @Binds
    abstract fun bindGalleryRepository(impl: GalleryRepositoryImpl): GalleryRepository

    @Binds
    abstract fun bindPlaceRepository(impl: PlaceRepositoryImpl): PlaceRepository

    @Binds
    abstract fun bindPrivacyRepository(impl: PrivacyRepositoryImpl): PrivacyRepository

    @Binds
    abstract fun bindActivityRepository(impl: ActivityRepositoryImpl): ActivityRepository

    @Binds
    abstract fun bindMetadataRepository(impl: MetadataRepositoryImpl): MetadataRepository

    @Binds
    abstract fun bindPhotoHashRepository(impl: PhotoHashRepositoryImpl): PhotoHashRepository

    @Binds
    abstract fun bindPhotoLabelRepository(impl: PhotoLabelRepositoryImpl): PhotoLabelRepository
}