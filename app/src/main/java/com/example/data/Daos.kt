package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CloneDao {
    @Query("SELECT * FROM clones ORDER BY sortOrder ASC, slotIndex ASC")
    fun observeAll(): Flow<List<CloneInstanceEntity>>

    @Query("SELECT * FROM clones WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<CloneInstanceEntity?>

    @Query("SELECT * FROM clones ORDER BY sortOrder ASC, slotIndex ASC")
    suspend fun getAll(): List<CloneInstanceEntity>

    @Query("SELECT * FROM clones WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CloneInstanceEntity?

    @Query("SELECT COUNT(*) FROM clones")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(clone: CloneInstanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(clones: List<CloneInstanceEntity>)

    @Update
    suspend fun update(clone: CloneInstanceEntity)

    @Query("DELETE FROM clones WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE clones SET status = :status, lastErrorReason = :reason WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, reason: String?)

    @Query(
        "UPDATE clones SET lastHeartbeatMillis = :hb, cyclesCount = :cycles, shardsCount = :shards, " +
            "currentFps = :fps WHERE id = :id"
    )
    suspend fun updateHeartbeat(id: String, hb: Long, cycles: Long, shards: Long, fps: Int)

    @Query("UPDATE clones SET lastThumbnailPath = :path WHERE id = :id")
    suspend fun updateThumbnailPath(id: String, path: String?)

    @Query("UPDATE clones SET uptimeSeconds = uptimeSeconds + :deltaSec WHERE status = 'RUNNING'")
    suspend fun incrementRunningUptime(deltaSec: Long)

    @Query("UPDATE clones SET nodeId = :newNodeId WHERE nodeId = :oldNodeId")
    suspend fun reassignNode(oldNodeId: String, newNodeId: String)
}

@Dao
interface RecoveryEventDao {
    @Query("SELECT * FROM recovery_events ORDER BY timestampMillis DESC LIMIT 100")
    fun observeRecent(): Flow<List<RecoveryEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: RecoveryEventEntity)

    @Query("DELETE FROM recovery_events")
    suspend fun clearAll()
}

@Dao
interface CloudHostDao {
    @Query("SELECT * FROM cloud_hosts ORDER BY isLocal DESC, name ASC")
    fun observeAll(): Flow<List<CloudHostEntity>>

    @Query("SELECT * FROM cloud_hosts ORDER BY isLocal DESC, name ASC")
    suspend fun getAll(): List<CloudHostEntity>

    @Query("SELECT * FROM cloud_hosts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CloudHostEntity?

    @Query("SELECT COUNT(*) FROM cloud_hosts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(host: CloudHostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(hosts: List<CloudHostEntity>)

    @Query("DELETE FROM cloud_hosts WHERE id = :id AND isLocal = 0")
    suspend fun deleteRemoteById(id: String)

    @Query(
        "UPDATE cloud_hosts SET lastStatus = :status, lastLatencyMs = :latencyMs, " +
            "lastCheckedMillis = :checkedMillis, notes = :notes WHERE id = :id"
    )
    suspend fun updateProbeResult(
        id: String,
        status: String,
        latencyMs: Long?,
        checkedMillis: Long,
        notes: String
    )
}
