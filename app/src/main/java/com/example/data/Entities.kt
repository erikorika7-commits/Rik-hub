package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "clones")
data class CloneInstanceEntity(
    @PrimaryKey val id: String,
    val slotIndex: Int,
    val name: String,
    val accountLabel: String,
    val targetUrl: String,
    val mode: String,
    val nodeId: String,
    val profile: String,
    val status: String,
    val autoRecoveryEnabled: Boolean,
    val freezeTimeoutSec: Int,
    val whiteScreenThresholdPct: Int,
    val maxRetries: Int,
    val recoveryAttempts: Int,
    val totalRecoveries: Int,
    val uptimeSeconds: Long,
    val cyclesCount: Long,
    val shardsCount: Long,
    val currentFps: Int,
    val lastHeartbeatMillis: Long,
    val lastErrorReason: String?,
    val lastThumbnailPath: String?,
    val previewArtKey: String,
    val sortOrder: Int,
    val createdAtMillis: Long
) {
    val cloneStatus: CloneStatus get() = CloneStatus.fromName(status)
    val cloneMode: CloneMode get() = CloneMode.fromName(mode)
    val resourceProfile: ResourceProfile get() = ResourceProfile.fromName(profile)
}

@Entity(tableName = "recovery_events")
data class RecoveryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cloneId: String,
    val cloneName: String,
    val faultType: String,
    val actionTaken: String,
    val recoveredSuccessfully: Boolean,
    val durationMs: Long,
    val timestampMillis: Long,
    val detail: String
) {
    val parsedFaultType: FaultType get() = FaultType.fromName(faultType)
}

@Entity(tableName = "cloud_hosts")
data class CloudHostEntity(
    @PrimaryKey val id: String,
    val name: String,
    val endpointUrl: String,
    val region: String,
    val maxSlots: Int,
    val isLocal: Boolean,
    val lastStatus: String,
    val lastLatencyMs: Long?,
    val lastCheckedMillis: Long?,
    val notes: String
) {
    val hostStatus: HostStatus get() = HostStatus.fromName(lastStatus)
}
