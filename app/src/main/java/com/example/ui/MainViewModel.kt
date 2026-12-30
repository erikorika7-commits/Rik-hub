package com.example.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.CloneInstanceEntity
import com.example.data.CloneMode
import com.example.data.CloneStatus
import com.example.data.CloudHostEntity
import com.example.data.DeviceTelemetry
import com.example.data.FaultType
import com.example.data.HostStatus
import com.example.data.RecoveryEventEntity
import com.example.data.ResourceProfile
import com.example.data.ThemeMode
import com.example.data.WatchdogPulse
import com.example.engine.ContainerRecoveryCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class CloneFilter(val label: String) {
    ALL("All"),
    RUNNING("Running"),
    ISSUES("Issues"),
    CLOUD("Cloud"),
    STOPPED("Paused/Off")
}

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val cloneDao = container.database.cloneDao()
    private val recoveryDao = container.database.recoveryEventDao()
    private val hostDao = container.database.cloudHostDao()
    private val prefsRepo = container.preferencesRepository

    val clones: StateFlow<List<CloneInstanceEntity>> = cloneDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recoveryEvents: StateFlow<List<RecoveryEventEntity>> = recoveryDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudHosts: StateFlow<List<CloudHostEntity>> = hostDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferences

    val watchdogPulse: StateFlow<WatchdogPulse> = container.watchdogEngine.pulse

    val recoveryCommands: SharedFlow<ContainerRecoveryCommand> = container.watchdogEngine.recoveryCommands

    val deviceTelemetry: StateFlow<DeviceTelemetry> = container.deviceMetricsProvider
        .observeTelemetry(3_000L)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            container.deviceMetricsProvider.readSnapshot()
        )

    private val _selectedFilter = MutableStateFlow(CloneFilter.ALL)
    val selectedFilter: StateFlow<CloneFilter> = _selectedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _vaultSizeKb = MutableStateFlow(0L)
    val vaultSizeKb: StateFlow<Long> = _vaultSizeKb.asStateFlow()

    private val _pingingHostIds = MutableStateFlow<Set<String>>(emptySet())
    val pingingHostIds: StateFlow<Set<String>> = _pingingHostIds.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        refreshVaultSize()
    }

    fun setFilter(filter: CloneFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun refreshVaultSize() {
        viewModelScope.launch {
            _vaultSizeKb.value = container.isolationManager.calculateVaultSizeKb()
        }
    }

    fun createOrUpdateClone(
        existingId: String?,
        name: String,
        accountLabel: String,
        mode: CloneMode,
        targetUrl: String,
        nodeId: String,
        profile: ResourceProfile,
        autoRecoveryEnabled: Boolean,
        freezeTimeoutSec: Int,
        previewArtKey: String
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val all = cloneDao.getAll()
            if (existingId != null) {
                val old = all.firstOrNull { it.id == existingId } ?: return@launch
                cloneDao.update(
                    old.copy(
                        name = name.ifBlank { old.name },
                        accountLabel = accountLabel.ifBlank { "Isolated profile" },
                        mode = mode.name,
                        targetUrl = targetUrl.trim(),
                        nodeId = nodeId,
                        profile = profile.name,
                        autoRecoveryEnabled = autoRecoveryEnabled,
                        freezeTimeoutSec = freezeTimeoutSec.coerceIn(5, 120),
                        previewArtKey = previewArtKey
                    )
                )
                _bannerMessage.value = "Updated ${name.ifBlank { old.name }}"
            } else {
                val nextSlot = (all.maxOfOrNull { it.slotIndex } ?: -1) + 1
                val entity = CloneInstanceEntity(
                    id = "clone_${UUID.randomUUID().toString().take(8)}",
                    slotIndex = nextSlot,
                    name = name.ifBlank { "Clone $nextSlot" },
                    accountLabel = accountLabel.ifBlank { "Account #$nextSlot" },
                    targetUrl = targetUrl.trim(),
                    mode = mode.name,
                    nodeId = nodeId,
                    profile = profile.name,
                    status = CloneStatus.RUNNING.name,
                    autoRecoveryEnabled = autoRecoveryEnabled,
                    freezeTimeoutSec = freezeTimeoutSec.coerceIn(5, 120),
                    whiteScreenThresholdPct = preferences.value.defaultWhiteScreenThresholdPct,
                    maxRetries = 5,
                    recoveryAttempts = 0,
                    totalRecoveries = 0,
                    uptimeSeconds = 0L,
                    cyclesCount = 0L,
                    shardsCount = 0L,
                    currentFps = profile.fpsCap,
                    lastHeartbeatMillis = now,
                    lastErrorReason = null,
                    lastThumbnailPath = null,
                    previewArtKey = previewArtKey,
                    sortOrder = nextSlot,
                    createdAtMillis = now
                )
                cloneDao.upsert(entity)
                _bannerMessage.value = "Launched ${entity.name}"
            }
            refreshVaultSize()
        }
    }

    fun setCloneStatus(cloneId: String, status: CloneStatus) {
        viewModelScope.launch {
            val clone = cloneDao.getById(cloneId) ?: return@launch
            cloneDao.update(
                clone.copy(
                    status = status.name,
                    currentFps = if (status == CloneStatus.RUNNING) clone.resourceProfile.fpsCap else 0,
                    lastHeartbeatMillis = if (status == CloneStatus.RUNNING) {
                        System.currentTimeMillis()
                    } else {
                        clone.lastHeartbeatMillis
                    },
                    lastErrorReason = null
                )
            )
        }
    }

    fun restartClone(cloneId: String) {
        viewModelScope.launch {
            container.watchdogEngine.recoverCloneNow(
                cloneId = cloneId,
                faultType = FaultType.HEALTH_CHECK,
                detail = "Manual restart requested by user"
            )
        }
    }

    fun deleteClone(cloneId: String) {
        viewModelScope.launch {
            val clone = cloneDao.getById(cloneId)
            cloneDao.deleteById(cloneId)
            container.isolationManager.deleteCloneVault(cloneId)
            refreshVaultSize()
            _bannerMessage.value = "Removed ${clone?.name ?: "clone"} and cleared its vault"
        }
    }

    fun startAllClones() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val updated = cloneDao.getAll().map { clone ->
                clone.copy(
                    status = CloneStatus.RUNNING.name,
                    currentFps = clone.resourceProfile.fpsCap,
                    lastHeartbeatMillis = now,
                    lastErrorReason = null
                )
            }
            cloneDao.upsertAll(updated)
            _bannerMessage.value = "Started ${updated.size} clone container(s)"
        }
    }

    fun pauseAllClones() {
        viewModelScope.launch {
            val updated = cloneDao.getAll().map { clone ->
                clone.copy(
                    status = CloneStatus.PAUSED.name,
                    currentFps = 0,
                    lastErrorReason = null
                )
            }
            cloneDao.upsertAll(updated)
            _bannerMessage.value = "Paused all running clones"
        }
    }

    fun runManualHealthSweep() {
        viewModelScope.launch {
            val recovered = container.watchdogEngine.runManualHealthSweep()
            _bannerMessage.value = if (recovered > 0) {
                "Health sweep recovered $recovered clone(s)"
            } else {
                "Health sweep passed — all active clones healthy"
            }
        }
    }

    fun triggerDiagnosticFault(cloneId: String, faultType: FaultType) {
        viewModelScope.launch {
            container.watchdogEngine.triggerDiagnosticFault(cloneId, faultType)
            _bannerMessage.value = "Injected ${faultType.label.lowercase()} for watchdog test"
        }
    }

    fun registerContainerActive(cloneId: String) {
        container.watchdogEngine.registerActiveContainer(cloneId)
        container.isolationManager.restoreCookiesForClone(cloneId)
    }

    fun unregisterContainerActive(cloneId: String, targetUrl: String) {
        container.isolationManager.backupCookiesForClone(cloneId, targetUrl)
        container.watchdogEngine.unregisterActiveContainer(cloneId)
    }

    fun onWebViewHeartbeat(cloneId: String, cycles: Long, shards: Long, fps: Int) {
        viewModelScope.launch {
            cloneDao.updateHeartbeat(
                id = cloneId,
                hb = System.currentTimeMillis(),
                cycles = cycles,
                shards = shards,
                fps = fps
            )
        }
    }

    fun processContainerFrame(cloneId: String, bitmap: Bitmap) {
        viewModelScope.launch {
            val clone = cloneDao.getById(cloneId) ?: return@launch
            val savedPath = container.isolationManager.saveThumbnail(cloneId, bitmap)
            if (savedPath != null) {
                cloneDao.updateThumbnailPath(cloneId, savedPath)
            }
            if (clone.cloneStatus == CloneStatus.RUNNING) {
                val analysis = container.isolationManager.analyzeWhiteScreen(
                    bitmap = bitmap,
                    thresholdPct = clone.whiteScreenThresholdPct
                )
                if (analysis.isWhiteScreen) {
                    cloneDao.updateStatus(
                        cloneId,
                        CloneStatus.WHITE_SCREEN.name,
                        "Blank frame detected (${analysis.whitePixelPercent}% white pixels)"
                    )
                }
            }
            refreshVaultSize()
        }
    }

    fun reportRenderProcessCrash(cloneId: String) {
        viewModelScope.launch {
            cloneDao.updateStatus(
                cloneId,
                CloneStatus.CRASHED.name,
                "WebView renderer process terminated unexpectedly"
            )
        }
    }

    fun addCloudHost(name: String, endpointUrl: String, region: String, maxSlots: Int) {
        viewModelScope.launch {
            val host = CloudHostEntity(
                id = "host_${UUID.randomUUID().toString().take(8)}",
                name = name.trim().ifBlank { "Cloud Host" },
                endpointUrl = endpointUrl.trim(),
                region = region.trim().ifBlank { "Custom" },
                maxSlots = maxSlots.coerceIn(1, 64),
                isLocal = false,
                lastStatus = HostStatus.UNCONFIGURED.name,
                lastLatencyMs = null,
                lastCheckedMillis = null,
                notes = "Tap Ping to verify reachability"
            )
            hostDao.upsert(host)
            pingCloudHost(host.id)
        }
    }

    fun pingCloudHost(hostId: String) {
        viewModelScope.launch {
            val host = hostDao.getById(hostId) ?: return@launch
            if (host.isLocal) return@launch
            _pingingHostIds.value = _pingingHostIds.value + hostId
            val result = container.cloudHostPinger.probe(host.endpointUrl)
            hostDao.updateProbeResult(
                id = hostId,
                status = result.status.name,
                latencyMs = result.latencyMs,
                checkedMillis = System.currentTimeMillis(),
                notes = result.note
            )
            _pingingHostIds.value = _pingingHostIds.value - hostId
            _bannerMessage.value = "${host.name}: ${result.note}"
        }
    }

    fun deleteCloudHost(hostId: String) {
        viewModelScope.launch {
            cloneDao.reassignNode(hostId, AppDatabase.LOCAL_NODE_ID)
            hostDao.deleteRemoteById(hostId)
            _bannerMessage.value = "Removed cloud host and reassigned clones to this device"
        }
    }

    fun clearRecoveryLogs() {
        viewModelScope.launch {
            recoveryDao.clearAll()
            _bannerMessage.value = "Cleared recovery log history"
        }
    }

    fun clearThumbnailCache() {
        viewModelScope.launch {
            container.isolationManager.clearAllThumbnails()
            val updated = cloneDao.getAll().map { it.copy(lastThumbnailPath = null) }
            cloneDao.upsertAll(updated)
            refreshVaultSize()
            _bannerMessage.value = "Cleared cached live thumbnails"
        }
    }

    fun setThemeMode(mode: ThemeMode) = prefsRepo.setThemeMode(mode)
    fun setGlobalWatchdogEnabled(enabled: Boolean) = prefsRepo.setGlobalWatchdogEnabled(enabled)
    fun setFreezeTimeoutSec(seconds: Int) = prefsRepo.setDefaultFreezeTimeoutSec(seconds)
    fun setWhiteScreenThresholdPct(pct: Int) = prefsRepo.setDefaultWhiteScreenThresholdPct(pct)
    fun setThumbnailRefreshSec(seconds: Int) = prefsRepo.setThumbnailRefreshSec(seconds)
    fun setGridLayout(isGrid: Boolean) = prefsRepo.setGridLayout(isGrid)
    fun setAutoRecoveryBackoffSec(seconds: Int) = prefsRepo.setAutoRecoveryBackoffSec(seconds)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
