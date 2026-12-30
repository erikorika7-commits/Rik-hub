package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.CloneInstanceEntity
import com.example.data.CloneMode
import com.example.data.CloudHostEntity
import com.example.data.DeviceTelemetry
import com.example.data.FaultType
import com.example.data.HostStatus
import com.example.data.RecoveryEventEntity
import com.example.data.ResourceProfile
import com.example.data.ThemeMode
import com.example.data.WatchdogPulse
import com.example.engine.ContainerRecoveryCommand
import com.example.engine.RecoveryTuningPlan
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val AI_TAG = "MainViewModelAI"

enum class CloneFilter(val label: String) {
    ALL("All"),
    RUNNING("Running"),
    ISSUES("Issues"),
    CLOUD("Cloud"),
    STOPPED("Paused/Off")
}

sealed interface AiTextUiState {
    data object Idle : AiTextUiState
    data object Loading : AiTextUiState
    data class Streaming(val text: String) : AiTextUiState
    data class Success(val text: String) : AiTextUiState
    data class Error(val message: String) : AiTextUiState
}

sealed interface TuningUiState {
    data object Idle : TuningUiState
    data object Loading : TuningUiState
    data class Success(val plan: RecoveryTuningPlan) : TuningUiState
    data class Error(val message: String) : TuningUiState
}

data class OpsChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val cloneDao = container.database.cloneDao()
    private val recoveryDao = container.database.recoveryEventDao()
    private val hostDao = container.database.cloudHostDao()
    private val prefsRepo = container.preferencesRepository
    private val aiAssistant = container.geminiOpsAssistant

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

    // Gemini Ops Copilot state
    private val _fleetBriefState = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    val fleetBriefState: StateFlow<AiTextUiState> = _fleetBriefState.asStateFlow()

    private val _tuningState = MutableStateFlow<TuningUiState>(TuningUiState.Idle)
    val tuningState: StateFlow<TuningUiState> = _tuningState.asStateFlow()

    private val _snapshotInsightState = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    val snapshotInsightState: StateFlow<AiTextUiState> = _snapshotInsightState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<OpsChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<OpsChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatBusy = MutableStateFlow(false)
    val isChatBusy: StateFlow<Boolean> = _isChatBusy.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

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
                    status = com.example.data.CloneStatus.RUNNING.name,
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

    fun setCloneStatus(cloneId: String, status: com.example.data.CloneStatus) {
        viewModelScope.launch {
            val clone = cloneDao.getById(cloneId) ?: return@launch
            cloneDao.update(
                clone.copy(
                    status = status.name,
                    currentFps = if (status == com.example.data.CloneStatus.RUNNING) clone.resourceProfile.fpsCap else 0,
                    lastHeartbeatMillis = if (status == com.example.data.CloneStatus.RUNNING) {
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
                    status = com.example.data.CloneStatus.RUNNING.name,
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
                    status = com.example.data.CloneStatus.PAUSED.name,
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
            if (clone.cloneStatus == com.example.data.CloneStatus.RUNNING) {
                val analysis = container.isolationManager.analyzeWhiteScreen(
                    bitmap = bitmap,
                    thresholdPct = clone.whiteScreenThresholdPct
                )
                if (analysis.isWhiteScreen) {
                    cloneDao.updateStatus(
                        cloneId,
                        com.example.data.CloneStatus.WHITE_SCREEN.name,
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
                com.example.data.CloneStatus.CRASHED.name,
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

    // ---- Gemini Ops Copilot Actions ----

    private fun buildCurrentContext(): String = aiAssistant.buildFleetContextSummary(
        clones = clones.value,
        hosts = cloudHosts.value,
        events = recoveryEvents.value,
        telemetry = deviceTelemetry.value,
        preferences = preferences.value
    )

    fun generateFleetBrief() {
        viewModelScope.launch {
            _fleetBriefState.value = AiTextUiState.Loading
            try {
                val summary = buildCurrentContext()
                val finalText = aiAssistant.streamFleetBrief(summary) { streamed ->
                    _fleetBriefState.value = AiTextUiState.Streaming(streamed)
                }
                if (finalText.isNotBlank()) {
                    _fleetBriefState.value = AiTextUiState.Success(finalText)
                } else {
                    _fleetBriefState.value = AiTextUiState.Error("Gemini returned an empty brief.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Fleet brief timed out", e)
                _fleetBriefState.value = AiTextUiState.Error("Fleet brief timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Fleet brief failed", e)
                _fleetBriefState.value = AiTextUiState.Error(e.localizedMessage ?: "Failed to generate brief.")
            }
        }
    }

    fun generateRecoveryTuningPlan() {
        viewModelScope.launch {
            _tuningState.value = TuningUiState.Loading
            try {
                val summary = buildCurrentContext()
                val plan = aiAssistant.generateRecoveryTuningPlan(summary)
                _tuningState.value = TuningUiState.Success(plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Tuning plan timed out", e)
                _tuningState.value = TuningUiState.Error("Auto-tune request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Tuning plan failed", e)
                _tuningState.value = TuningUiState.Error(e.localizedMessage ?: "Failed to generate tuning plan.")
            }
        }
    }

    fun applyTuningPlan(plan: RecoveryTuningPlan) {
        prefsRepo.setDefaultFreezeTimeoutSec(plan.freezeTimeoutSec)
        prefsRepo.setDefaultWhiteScreenThresholdPct(plan.whiteScreenThresholdPct)
        prefsRepo.setAutoRecoveryBackoffSec(plan.autoRecoveryBackoffSec)
        prefsRepo.setThumbnailRefreshSec(plan.thumbnailRefreshSec)
        _bannerMessage.value = "Applied Gemini watchdog rules (${plan.freezeTimeoutSec}s freeze / ${plan.whiteScreenThresholdPct}% blank)"
    }

    fun inspectCloneSnapshot(context: Context, clone: CloneInstanceEntity) {
        viewModelScope.launch {
            _snapshotInsightState.value = AiTextUiState.Loading
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    val file = clone.lastThumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                    val raw = if (file != null) {
                        BitmapFactory.decodeFile(file.absolutePath)
                    } else {
                        val resId = if (clone.previewArtKey == "idle") {
                            R.drawable.img_clone_thumb_idle
                        } else {
                            R.drawable.img_clone_thumb_rpg
                        }
                        BitmapFactory.decodeResource(context.resources, resId)
                    }
                    raw?.let {
                        val maxW = 640
                        if (it.width > maxW) {
                            val newH = (it.height * (maxW.toFloat() / it.width)).toInt().coerceAtLeast(1)
                            Bitmap.createScaledBitmap(it, maxW, newH, true)
                        } else {
                            it
                        }
                    }
                } ?: run {
                    _snapshotInsightState.value = AiTextUiState.Error("Could not decode thumbnail for ${clone.name}.")
                    return@launch
                }

                val result = aiAssistant.streamSnapshotInspection(
                    cloneName = clone.name,
                    statusLabel = clone.cloneStatus.label,
                    bitmap = bitmap
                ) { streamed ->
                    _snapshotInsightState.value = AiTextUiState.Streaming(streamed)
                }
                if (result.isNotBlank()) {
                    _snapshotInsightState.value = AiTextUiState.Success(result)
                } else {
                    _snapshotInsightState.value = AiTextUiState.Error("Gemini returned an empty snapshot inspection.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Snapshot inspection timed out", e)
                _snapshotInsightState.value = AiTextUiState.Error("Snapshot analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Snapshot inspection failed", e)
                _snapshotInsightState.value = AiTextUiState.Error(e.localizedMessage ?: "Snapshot analysis failed.")
            }
        }
    }

    fun sendChatMessage(rawPrompt: String) {
        val text = rawPrompt.trim()
        if (text.isEmpty() || _isChatBusy.value) return

        val userBubble = OpsChatMessage(isUser = true, text = text)
        val modelPlaceholderId = UUID.randomUUID().toString()
        _chatError.value = null
        _chatMessages.value = _chatMessages.value + userBubble + OpsChatMessage(
            id = modelPlaceholderId,
            isUser = false,
            text = "",
            isStreaming = true
        )
        _isChatBusy.value = true

        viewModelScope.launch {
            try {
                val reply = aiAssistant.streamChatReply(
                    history = chatHistory.toList(),
                    contextSummary = buildCurrentContext(),
                    userMessage = text
                ) { partial ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == modelPlaceholderId) {
                            msg.copy(text = partial, isStreaming = true)
                        } else {
                            msg
                        }
                    }
                }
                if (reply.isNotBlank()) {
                    chatHistory.add(content("user") { text(text) })
                    chatHistory.add(content("model") { text(reply) })
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == modelPlaceholderId) {
                            msg.copy(text = reply, isStreaming = false)
                        } else {
                            msg
                        }
                    }
                } else {
                    _chatMessages.value = _chatMessages.value.filterNot { it.id == modelPlaceholderId }
                    _chatError.value = "Gemini returned an empty reply."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Chat timed out", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == modelPlaceholderId }
                _chatError.value = "Request timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Chat failed", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == modelPlaceholderId }
                _chatError.value = e.localizedMessage ?: "Failed to reach Gemini."
            } finally {
                _isChatBusy.value = false
            }
        }
    }

    fun clearChat() {
        chatHistory.clear()
        _chatMessages.value = emptyList()
        _chatError.value = null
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
