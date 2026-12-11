package com.example.vaku.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The upload queue that survives the app being killed. One row per job ("Screenshots", "5 photos" ...).
 * [done] and [failed] are counted per finished batch, so a restored job continues its progress bar.
 */
@Entity(tableName = "upload_job")
data class UploadJobEntity(
    @PrimaryKey val id: Long,
    val label: String,
    val total: Int,
    val done: Int,
    val failed: Int,
    val paused: Boolean,
)

/**
 * One row per photo that still has to be uploaded for a job (MediaStore _ID). A row is deleted as soon as
 * its batch is resolved. After a restart, "what is left to do" = these rows minus the photos whose hash the
 * server already has (see [UploadQueueDao.pendingMediaIds]).
 */
@Entity(
    tableName = "upload_item",
    primaryKeys = ["jobId", "mediaId"],
    indices = [Index("mediaId")],
)
data class UploadItemEntity(val jobId: Long, val mediaId: Long)

@Dao
abstract class UploadQueueDao {

    @Query("SELECT * FROM upload_job ORDER BY id")
    abstract suspend fun jobs(): List<UploadJobEntity>

    /** Photos of the job that are NOT on the server yet (no hash row yet counts as "not on the server"). */
    @Query(
        """
        SELECT i.mediaId FROM upload_item i
        WHERE i.jobId = :jobId
          AND NOT EXISTS (
              SELECT 1 FROM photo_hash p
              INNER JOIN server_hash s ON s.sha256 = p.sha256
              WHERE p.mediaId = i.mediaId
          )
        """
    )
    abstract suspend fun pendingMediaIds(jobId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertJob(job: UploadJobEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertItems(items: List<UploadItemEntity>)

    @Transaction
    open suspend fun insertJobWithItems(job: UploadJobEntity, mediaIds: List<Long>) {
        insertJob(job)
        insertItems(mediaIds.map { UploadItemEntity(job.id, it) })
    }

    /** Keep [mediaIds] at 500 or fewer per call (SQLite limits the number of "?" in one statement). */
    @Query("DELETE FROM upload_item WHERE jobId = :jobId AND mediaId IN (:mediaIds)")
    abstract suspend fun deleteItems(jobId: Long, mediaIds: List<Long>)

    @Query("DELETE FROM upload_item WHERE mediaId IN (:mediaIds)")
    abstract suspend fun deleteItemsEverywhere(mediaIds: List<Long>)

    @Query("UPDATE upload_job SET done = done + :done, failed = failed + :failed WHERE id = :jobId")
    abstract suspend fun addProgress(jobId: Long, done: Int, failed: Int)

    @Query("UPDATE upload_job SET paused = :paused WHERE id = :jobId")
    abstract suspend fun setPaused(jobId: Long, paused: Boolean)

    @Query("DELETE FROM upload_item WHERE jobId = :jobId")
    abstract suspend fun deleteJobItems(jobId: Long)

    @Query("DELETE FROM upload_job WHERE id = :jobId")
    abstract suspend fun deleteJobRow(jobId: Long)

    @Transaction
    open suspend fun deleteJob(jobId: Long) {
        deleteJobItems(jobId)
        deleteJobRow(jobId)
    }

    @Query("DELETE FROM upload_item")
    abstract suspend fun deleteAllItems()

    @Query("DELETE FROM upload_job")
    abstract suspend fun deleteAllJobs()

    @Transaction
    open suspend fun clearAll() {
        deleteAllItems()
        deleteAllJobs()
    }
}

/**
 * Database version 1 -> 2: adds the two upload-queue tables. The SQL has to match what Room expects for the
 * entities above (column names, types, NOT NULL, primary keys, index name), or Room refuses to open the database.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `upload_job` (`id` INTEGER NOT NULL, `label` TEXT NOT NULL, " +
                    "`total` INTEGER NOT NULL, `done` INTEGER NOT NULL, `failed` INTEGER NOT NULL, " +
                    "`paused` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `upload_item` (`jobId` INTEGER NOT NULL, `mediaId` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`jobId`, `mediaId`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_upload_item_mediaId` ON `upload_item` (`mediaId`)")
    }
}