package com.example.vaku.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Labels of one photo are stored in one text column, joined with this. Labels never contain it. */
const val LABEL_SEPARATOR = "|"

/**
 * One row per photo that the on-device image labeler has looked at. [labels] is empty when the model found nothing
 * (or the photo could not be read): the row still exists, so the photo is not analysed again until it changes
 * ([dateModified], the same way the places scan decides).
 */
@Entity(tableName = "photo_label")
data class PhotoLabelEntity(
    @PrimaryKey val mediaId: Long,
    val dateModified: Long,
    /** Lower case, best first: "beach|sky|sea". */
    val labels: String,
)

/**
 * What the user changed on one photo, kept apart from [PhotoLabelEntity] so a new analysis of the photo (it was edited)
 * never throws it away. Shown labels = the model's labels minus [removed], plus [added]. Both are "a|b|c" like
 * [PhotoLabelEntity.labels]. This is the user's own work: it cannot be rebuilt from the gallery.
 */
@Entity(tableName = "photo_label_edit")
data class PhotoLabelEditEntity(
    @PrimaryKey val mediaId: Long,
    val removed: String,
    val added: String,
)

data class LabelMeta(val mediaId: Long, val dateModified: Long)

data class LabelRow(val mediaId: Long, val labels: String)

@Dao
abstract class PhotoLabelDao {

    @Query("SELECT mediaId, dateModified FROM photo_label")
    abstract suspend fun allMeta(): List<LabelMeta>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(items: List<PhotoLabelEntity>)

    @Query("DELETE FROM photo_label WHERE mediaId IN (:ids)")
    abstract suspend fun delete(ids: List<Long>)

    /** Photos without any label are left out. */
    @Query("SELECT mediaId, labels FROM photo_label WHERE labels != ''")
    abstract fun observeLabels(): Flow<List<LabelRow>>

    /** What the model found in one photo, before the user's changes. null = not analysed yet. */
    @Query("SELECT labels FROM photo_label WHERE mediaId = :id")
    abstract suspend fun mlLabels(id: Long): String?

    @Query("SELECT * FROM photo_label_edit")
    abstract fun observeEdits(): Flow<List<PhotoLabelEditEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertEdit(edit: PhotoLabelEditEntity)

    @Query("DELETE FROM photo_label_edit WHERE mediaId = :id")
    abstract suspend fun deleteEdit(id: Long)

    @Query("SELECT mediaId FROM photo_label_edit")
    abstract suspend fun editIds(): List<Long>

    @Query("DELETE FROM photo_label_edit WHERE mediaId IN (:ids)")
    abstract suspend fun deleteEdits(ids: List<Long>)
}

/** 2 -> 3 only adds the table for the user's changes: the labels made so far are kept. */
val PHOTO_LABEL_MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `photo_label_edit` " +
                    "(`mediaId` INTEGER NOT NULL, `removed` TEXT NOT NULL, `added` TEXT NOT NULL, PRIMARY KEY(`mediaId`))",
        )
    }
}

/**
 * Separate database on purpose, like places.db: adding it needs no migration of vaku.db. The labels in here can be
 * rebuilt from the gallery, but [PhotoLabelEditEntity] is the user's own work: a new version needs a real migration
 * (like [PHOTO_LABEL_MIGRATION_2_3]), not the destructive fallback.
 */
@Database(
    entities = [PhotoLabelEntity::class, PhotoLabelEditEntity::class],
    // 2: labels are now made from a bigger copy of the photo; the old ones are rebuilt. 3: the user can fix labels
    version = 3,
    exportSchema = false,
)
abstract class PhotoLabelDatabase : RoomDatabase() {
    abstract fun labelDao(): PhotoLabelDao
}