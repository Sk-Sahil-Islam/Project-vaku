package com.example.vaku.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** One row per photo on the phone. Key = MediaStore _ID. */
@Entity(tableName = "photo_hash", indices = [Index("sha256")])
data class PhotoHashEntity(
    @PrimaryKey val mediaId: Long,
    val sha256: String,
    /** File size and DATE_MODIFIED at hash time: if both still match, the file is unchanged, so we don't re-hash. */
    val fileSize: Long,
    val dateModified: Long,
    /** true once POST /images/check has answered for this hash (found or not). New/changed files start false. */
    val checked: Boolean = false,
)

/** Hashes the backend is known to have for the logged-in user (only hashes of photos on this phone matter). */
@Entity(tableName = "server_hash")
data class ServerHashEntity(@PrimaryKey val sha256: String)

data class HashMeta(val mediaId: Long, val fileSize: Long, val dateModified: Long)

data class HashMedia(val mediaId: Long, val sha256: String)

@Dao
abstract class PhotoHashDao {

    // ---- local hashes ----

    @Query("SELECT mediaId, fileSize, dateModified FROM photo_hash")
    abstract suspend fun allMeta(): List<HashMeta>

    @Query("SELECT * FROM photo_hash WHERE mediaId = :id")
    abstract suspend fun get(id: Long): PhotoHashEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(items: List<PhotoHashEntity>)

    @Query("DELETE FROM photo_hash WHERE mediaId IN (:ids)")
    abstract suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT DISTINCT sha256 FROM photo_hash")
    abstract suspend fun allLocalHashes(): List<String>

    @Query("SELECT DISTINCT sha256 FROM photo_hash WHERE checked = 0")
    abstract suspend fun uncheckedHashes(): List<String>

    @Query("UPDATE photo_hash SET checked = 1 WHERE sha256 IN (:hashes)")
    abstract suspend fun markChecked(hashes: List<String>)

    @Query("UPDATE photo_hash SET checked = 0")
    abstract suspend fun resetChecked()

    // ---- server hashes ----

    /** MediaStore ids of local photos whose hash is on the server. This is what the UI calls "synced". */
    @Query("SELECT p.mediaId FROM photo_hash p INNER JOIN server_hash s ON s.sha256 = p.sha256")
    abstract fun syncedMediaIds(): Flow<List<Long>>

    @Query("SELECT sha256 FROM server_hash")
    abstract suspend fun serverHashes(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertServer(items: List<ServerHashEntity>)

    @Query("DELETE FROM server_hash WHERE sha256 IN (:hashes)")
    abstract suspend fun deleteServer(hashes: List<String>)

    @Query("DELETE FROM server_hash")
    abstract suspend fun clearServer()

    @Query("SELECT mediaId, sha256 FROM photo_hash WHERE sha256 IN (:hashes)")
    abstract suspend fun mediaIdsForHashes(hashes: List<String>): List<HashMedia>

    @Query("SELECT mediaId, sha256 FROM photo_hash WHERE mediaId IN (:ids)")
    abstract suspend fun hashesForMediaIds(ids: List<Long>): List<HashMedia>

    /** Server hashes that no photo on this phone has any more. */
    @Query("DELETE FROM server_hash WHERE sha256 NOT IN (SELECT sha256 FROM photo_hash)")
    abstract suspend fun pruneServer()

    // ---- transactions ----

    /** Result of one /images/check call: [existing] is a subset of [sent]. */
    @Transaction
    open suspend fun applyCheck(sent: List<String>, existing: List<String>) {
        (sent - existing.toSet()).chunked(500).forEach { deleteServer(it) }
        insertServer(existing.map { ServerHashEntity(it) })
        sent.chunked(500).forEach { markChecked(it) }
    }

    /** A photo was edited in place: new hash for the same MediaStore id. The old server hash goes if no photo has it. */
    @Transaction
    open suspend fun replaceHash(entity: PhotoHashEntity, onServer: Boolean) {
        upsert(listOf(entity))
        if (onServer) insertServer(listOf(ServerHashEntity(entity.sha256)))
        pruneServer()
    }

    @Transaction
    open suspend fun recordUploaded(hashes: List<String>) {
        insertServer(hashes.map { ServerHashEntity(it) })
        hashes.chunked(500).forEach { markChecked(it) }
    }

    /** Logout: cached hashes belong to the previous account, so the next account must check everything again. */
    @Transaction
    open suspend fun clearServerState() {
        clearServer()
        resetChecked()
    }
}

@Database(
    entities = [
        PhotoHashEntity::class,
        ServerHashEntity::class,
        UploadJobEntity::class,
        UploadItemEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class VakuDatabase : RoomDatabase() {
    abstract fun photoHashDao(): PhotoHashDao
    abstract fun uploadQueueDao(): UploadQueueDao
}