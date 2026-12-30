package com.example.engine

import com.example.data.CloneDao
import com.example.data.CloneInstanceEntity
import com.example.data.CloneStatus
import com.example.data.FaultType
import com.example.data.PreferencesRepository
import com.example.data.RecoveryEventDao
import com.example.data.RecoveryEventEntity
import com.example.data.WatchdogPulse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Signal emitted when a clone is auto-recovered so an open Container View can reload/heal its WebView.
 */
data class ContainerRecoveryCommand(
    val cloneId: String,
    val reason: String,
    val issuedAtMillis: Long = System.currentTimeMillis()
)

class WatchdogEngine(
    private val cloneDao: CloneDao,
    private val recoveryEventDao: RecoveryEventDao,
    private val preferencesRepository: PreferencesRepository,
    private val scope: CoroutineScope
) {
    private val _pulse = MutableStateFlow(WatchdogPulse())
    val pulse: StateFlow<WatchdogPulse> = _pulse.asStateFlow()

    private val _recoveryCommands = MutableSharedFlow<ContainerRecoveryCommand>(extraBufferCapacity = 16)
    val recoveryCommands: SharedFlow<ContainerRecoveryCommand> = _recoveryCommands.asSharedFlow()

    // Tracks which clone IDs are currently actively open inside the live Container View
    // so freeze checks strictly monitor real WebView heartbeat stalls when open.
    private val activeWebViewCloneIds = MutableStateFlow<Set<String>>(emptySet())

    private var loopJob: Job? = null
    private var tickCounter = 0

    fun start() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (true) {
                delay(1_000L)
                tickCounter++
                runCatching {
                    cloneDao.incrementRunningUptime(1L)
                    if (tickCounter % 2 == 0) {
                        evaluateInstances(isManualSweep = false)
                    }
                }
            }
        }
    }

    fun registerActiveContainer(cloneId: String) {
        activeWebViewCloneIds.value = activeWebViewCloneIds.value + cloneId
    }

    fun unregisterActiveContainer(cloneId: String) {
        activeWebViewCloneIds.value = activeWebViewCloneIds.value - cloneId
    }

    suspend fun runManualHealthSweep(): Int {
        val recovered = evaluateInstances(isManualSweep = true)
        val now = System.currentTimeMillis()
        recoveryEventDao.insert(
            RecoveryEventEntity(
                cloneId = "system",
                cloneName = "Watchdog",
                faultType = FaultType.HEALTH_CHECK.name,
                actionTaken = if (recovered > 0) {
                    "Recovered $recovered unhealthy clone(s)"
                } else {
                    "All monitored clones healthy"
                },
                recoveredSuccessfully = true,
                durationMs = 85L,
                timestampMillis = now,
                detail = "Manual health sweep completed across active containers"
            )
        )
        return recovered
    }

    suspend fun triggerDiagnosticFault(cloneId: String, faultType: FaultType) {
        val clone = cloneDao.getById(cloneId) ?: return
        val status = when (faultType) {
            FaultType.FREEZE -> CloneStatus.FROZEN
            FaultType.WHITE_SCREEN -> CloneStatus.WHITE_SCREEN
            FaultType.CRASH -> CloneStatus.CRASHED
            FaultType.HEALTH_CHECK -> CloneStatus.RUNNING
        }
        val reason = when (faultType) {
            FaultType.FREEZE -> "Diagnostic freeze injected — frame heartbeat halted"
            FaultType.WHITE_SCREEN -> "Diagnostic white screen injected — 100% blank luminance"
            FaultType.CRASH -> "Diagnostic render process crash triggered"
            FaultType.HEALTH_CHECK -> null
        }
        cloneDao.update(
            clone.copy(
                status = status.name,
                currentFps = if (status.isIssue) 0 else clone.resourceProfile.fpsCap,
                lastErrorReason = reason,
                lastHeartbeatMillis = if (faultType == FaultType.FREEZE) {
                    System.currentTimeMillis() - (clone.freezeTimeoutSec + 5) * 1000L
                } else {
                    System.currentTimeMillis()
                }
            )
        )
        _pulse.value = _pulse.value.copy(
            lastMessage = "${clone.name}: ${faultType.label} detected"
        )
    }

    suspend fun recoverCloneNow(cloneId: String, faultType: FaultType, detail: String) {
        val start = System.currentTimeMillis()
        val clone = cloneDao.getById(cloneId) ?: return
        cloneDao.update(
            clone.copy(
                status = CloneStatus.RECOVERING.name,
                recoveryAttempts = clone.recoveryAttempts + 1,
                lastErrorReason = "Auto-restarting container..."
            )
        )
        val backoffSec = preferencesRepository.preferences.value.autoRecoveryBackoffSec
        delay((backoffSec * 300L).coerceIn(500L, 1_800L))

        val now = System.currentTimeMillis()
        val refreshed = cloneDao.getById(cloneId) ?: clone
        cloneDao.update(
            refreshed.copy(
                status = CloneStatus.RUNNING.name,
                currentFps = refreshed.resourceProfile.fpsCap,
                totalRecoveries = refreshed.totalRecoveries + 1,
                recoveryAttempts = 0,
                lastHeartbeatMillis = now,
                lastErrorReason = null
            )
        )
        val durationMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        recoveryEventDao.insert(
            RecoveryEventEntity(
                cloneId = clone.id,
                cloneName = clone.name,
                faultType = faultType.name,
                actionTaken = "Restarted isolated container & restored session",
                recoveredSuccessfully = true,
                durationMs = durationMs,
                timestampMillis = now,
                detail = detail
            )
        )
        _recoveryCommands.tryEmit(
            ContainerRecoveryCommand(
                cloneId = clone.id,
                reason = faultType.label
            )
        )
        _pulse.value = _pulse.value.copy(
            lastMessage = "Auto-recovered ${clone.name} (${faultType.label}) in ${durationMs}ms"
        )
    }

    private suspend fun evaluateInstances(isManualSweep: Boolean): Int {
        val prefs = preferencesRepository.preferences.value
        val now = System.currentTimeMillis()
        val clones = cloneDao.getAll()
        var issuesFound = 0
        var recoveredCount = 0

        for (clone in clones) {
            val status = clone.cloneStatus
            val isOpen = clone.id in activeWebViewCloneIds.value

            when {
                status == CloneStatus.FROZEN || status == CloneStatus.WHITE_SCREEN || status == CloneStatus.CRASHED -> {
                    issuesFound++
                    val shouldRecover = isManualSweep || (prefs.globalWatchdogEnabled && clone.autoRecoveryEnabled)
                    if (shouldRecover && clone.recoveryAttempts < clone.maxRetries) {
                        val fault = when (status) {
                            CloneStatus.FROZEN -> FaultType.FREEZE
                            CloneStatus.WHITE_SCREEN -> FaultType.WHITE_SCREEN
                            else -> FaultType.CRASH
                        }
                        recoverCloneNow(
                            cloneId = clone.id,
                            faultType = fault,
                            detail = clone.lastErrorReason ?: "Watchdog detected ${status.label}"
                        )
                        recoveredCount++
                    }
                }

                status == CloneStatus.RUNNING && isOpen && prefs.globalWatchdogEnabled -> {
                    val ageSec = (now - clone.lastHeartbeatMillis) / 1000L
                    if (ageSec > clone.freezeTimeoutSec) {
                        issuesFound++
                        cloneDao.updateStatus(
                            clone.id,
                            CloneStatus.FROZEN.name,
                            "No heartbeat for ${ageSec}s (limit ${clone.freezeTimeoutSec}s)"
                        )
                        if (clone.autoRecoveryEnabled && clone.recoveryAttempts < clone.maxRetries) {
                            recoverCloneNow(
                                cloneId = clone.id,
                                faultType = FaultType.FREEZE,
                                detail = "Heartbeat stalled for ${ageSec}s inside live container"
                            )
                            recoveredCount++
                        }
                    }
                }
            }
        }

        _pulse.value = _pulse.value.copy(
            isActive = prefs.globalWatchdogEnabled,
            lastSweepMillis = now,
            sweepsCompleted = _pulse.value.sweepsCompleted + 1,
            activeIssuesCount = issuesFound,
            lastMessage = when {
                recoveredCount > 0 -> "Recovered $recoveredCount container(s)"
                issuesFound > 0 -> "$issuesFound issue(s) pending manual action"
                !prefs.globalWatchdogEnabled -> "Watchdog paused"
                else -> "Monitoring ${clones.count { it.cloneStatus == CloneStatus.RUNNING }} active clone(s)"
            }
        )
        return recoveredCount
    }
}
