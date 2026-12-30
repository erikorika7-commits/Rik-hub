package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CloneInstanceEntity::class,
        RecoveryEventEntity::class,
        CloudHostEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cloneDao(): CloneDao
    abstract fun recoveryEventDao(): RecoveryEventDao
    abstract fun cloudHostDao(): CloudHostDao

    companion object {
        const val LOCAL_NODE_ID = "node_local_device"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "clonegrid.db"
                ).build().also { instance = it }
            }

        suspend fun seedIfNeeded(db: AppDatabase) {
            val now = System.currentTimeMillis()
            if (db.cloudHostDao().count() == 0) {
                db.cloudHostDao().upsert(
                    CloudHostEntity(
                        id = LOCAL_NODE_ID,
                        name = "This Device (Sandbox)",
                        endpointUrl = "local://sandbox",
                        region = "On-device",
                        maxSlots = 6,
                        isLocal = true,
                        lastStatus = HostStatus.LOCAL.name,
                        lastLatencyMs = 0L,
                        lastCheckedMillis = now,
                        notes = "Isolated WebView containers running locally"
                    )
                )
            }
            if (db.cloneDao().count() == 0) {
                val starters = listOf(
                    CloneInstanceEntity(
                        id = "clone_0",
                        slotIndex = 0,
                        name = "Clone 0",
                        accountLabel = "Main RPG Account",
                        targetUrl = "",
                        mode = CloneMode.SANDBOX.name,
                        nodeId = LOCAL_NODE_ID,
                        profile = ResourceProfile.BALANCED.name,
                        status = CloneStatus.RUNNING.name,
                        autoRecoveryEnabled = true,
                        freezeTimeoutSec = 18,
                        whiteScreenThresholdPct = 92,
                        maxRetries = 5,
                        recoveryAttempts = 0,
                        totalRecoveries = 1,
                        uptimeSeconds = 4320L,
                        cyclesCount = 1480L,
                        shardsCount = 524L,
                        currentFps = 45,
                        lastHeartbeatMillis = now,
                        lastErrorReason = null,
                        lastThumbnailPath = null,
                        previewArtKey = "rpg",
                        sortOrder = 0,
                        createdAtMillis = now - 86_400_000L
                    ),
                    CloneInstanceEntity(
                        id = "clone_1",
                        slotIndex = 1,
                        name = "Clone 1",
                        accountLabel = "Resource Alt #1",
                        targetUrl = "",
                        mode = CloneMode.SANDBOX.name,
                        nodeId = LOCAL_NODE_ID,
                        profile = ResourceProfile.LIGHT.name,
                        status = CloneStatus.RUNNING.name,
                        autoRecoveryEnabled = true,
                        freezeTimeoutSec = 18,
                        whiteScreenThresholdPct = 92,
                        maxRetries = 5,
                        recoveryAttempts = 0,
                        totalRecoveries = 0,
                        uptimeSeconds = 2910L,
                        cyclesCount = 960L,
                        shardsCount = 312L,
                        currentFps = 30,
                        lastHeartbeatMillis = now,
                        lastErrorReason = null,
                        lastThumbnailPath = null,
                        previewArtKey = "idle",
                        sortOrder = 1,
                        createdAtMillis = now - 43_200_000L
                    ),
                    CloneInstanceEntity(
                        id = "clone_2",
                        slotIndex = 2,
                        name = "Clone 2",
                        accountLabel = "Event Guild Alt",
                        targetUrl = "",
                        mode = CloneMode.SANDBOX.name,
                        nodeId = LOCAL_NODE_ID,
                        profile = ResourceProfile.LIGHT.name,
                        status = CloneStatus.RUNNING.name,
                        autoRecoveryEnabled = true,
                        freezeTimeoutSec = 20,
                        whiteScreenThresholdPct = 92,
                        maxRetries = 5,
                        recoveryAttempts = 0,
                        totalRecoveries = 0,
                        uptimeSeconds = 1140L,
                        cyclesCount = 410L,
                        shardsCount = 138L,
                        currentFps = 30,
                        lastHeartbeatMillis = now,
                        lastErrorReason = null,
                        lastThumbnailPath = null,
                        previewArtKey = "rpg",
                        sortOrder = 2,
                        createdAtMillis = now - 21_600_000L
                    ),
                    CloneInstanceEntity(
                        id = "clone_3",
                        slotIndex = 3,
                        name = "Clone 3",
                        accountLabel = "Storage Mule",
                        targetUrl = "",
                        mode = CloneMode.SANDBOX.name,
                        nodeId = LOCAL_NODE_ID,
                        profile = ResourceProfile.LIGHT.name,
                        status = CloneStatus.PAUSED.name,
                        autoRecoveryEnabled = true,
                        freezeTimeoutSec = 18,
                        whiteScreenThresholdPct = 92,
                        maxRetries = 3,
                        recoveryAttempts = 0,
                        totalRecoveries = 0,
                        uptimeSeconds = 600L,
                        cyclesCount = 215L,
                        shardsCount = 89L,
                        currentFps = 0,
                        lastHeartbeatMillis = now,
                        lastErrorReason = null,
                        lastThumbnailPath = null,
                        previewArtKey = "idle",
                        sortOrder = 3,
                        createdAtMillis = now - 3_600_000L
                    )
                )
                db.cloneDao().upsertAll(starters)
                db.recoveryEventDao().insert(
                    RecoveryEventEntity(
                        cloneId = "clone_0",
                        cloneName = "Clone 0",
                        faultType = FaultType.HEALTH_CHECK.name,
                        actionTaken = "Sandbox container initialized & watchdog armed",
                        recoveredSuccessfully = true,
                        durationMs = 142L,
                        timestampMillis = now - 4_320_000L,
                        detail = "Heartbeat interval active • white-screen threshold 92%"
                    )
                )
            }
        }
    }
}
