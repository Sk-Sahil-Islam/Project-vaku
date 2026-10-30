package com.example.vaku.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One row per photo whose EXIF has been read. [cell] is null when the photo has no GPS position, so we
 * never read the same file twice. [dateModified] lets us re-read a photo that was edited.
 */
@Entity(tableName = "photo_place")
data class PhotoPlaceEntity(
    @PrimaryKey val mediaId: Long,
    val dateModified: Long,
    val cell: String?,
    val lat: Double?,
    val lon: Double?,
)

/** Human readable name of a map cell ("Goa", "Mumbai"). [resolved] = false while the geocoder hasn't answered yet. */
@Entity(tableName = "place_name")
data class PlaceNameEntity(
    @PrimaryKey val cell: String,
    val name: String?,
    val lat: Double,
    val lon: Double,
    val resolved: Boolean,
    val attempts: Int = 0,
)

data class PlaceMeta(val mediaId: Long, val dateModified: Long)

@Dao
abstract class PlaceDao {

    @Query("SELECT mediaId, dateModified FROM photo_place")
    abstract suspend fun allMeta(): List<PlaceMeta>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertPhotos(items: List<PhotoPlaceEntity>)

    @Query("DELETE FROM photo_place WHERE mediaId IN (:ids)")
    abstract suspend fun deletePhotos(ids: List<Long>)

    @Query("SELECT * FROM photo_place WHERE cell IS NOT NULL")
    abstract fun photosWithPlace(): Flow<List<PhotoPlaceEntity>>

    @Query("SELECT * FROM place_name")
    abstract fun names(): Flow<List<PlaceNameEntity>>

    @Query("SELECT * FROM place_name WHERE resolved = 0 AND attempts < 4")
    abstract suspend fun unresolved(): List<PlaceNameEntity>

    @Query("SELECT cell FROM place_name")
    abstract suspend fun knownCells(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertNames(items: List<PlaceNameEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertName(item: PlaceNameEntity)
}

/** Separate database on purpose: adding it needs no migration of vaku.db. Everything in here can be rebuilt. */
@Database(
    entities = [PhotoPlaceEntity::class, PlaceNameEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PlaceDatabase : RoomDatabase() {
    abstract fun placeDao(): PlaceDao
}