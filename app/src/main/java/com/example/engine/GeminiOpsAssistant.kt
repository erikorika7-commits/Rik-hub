package com.example.engine

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AppPreferences
import com.example.data.CloneInstanceEntity
import com.example.data.CloudHostEntity
import com.example.data.DeviceTelemetry
import com.example.data.RecoveryEventEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class RecoveryTuningPlan(
    val riskLevel: String,
    val summary: String,
    val freezeTimeoutSec: Int,
    val whiteScreenThresholdPct: Int,
    val autoRecoveryBackoffSec: Int,
    val thumbnailRefreshSec: Int,
    val recommendedMaxLocalClones: Int,
    val actions: List<String>
)

private const val TAG = "GeminiOpsAssistant"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val SYSTEM_PROMPT = content {
    text(
        "You are CloneGrid Ops Copilot, a concise Android multi-instance container engineer. " +
            "You analyze live clone container statuses, real device RAM/CPU/battery/thermal telemetry, " +
            "watchdog recovery logs, and cloud host latency. Give practical, direct advice in plain text " +
            "with short bullets. Never invent server metrics or claim cloud VMs exist when only local " +
            "sandbox nodes are listed."
    )
}

class GeminiOpsAssistant {
    private fun createGeneralModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = SYSTEM_PROMPT,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createGeneralModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createGeneralModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    private val tuningSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "riskLevel" to Schema.enumeration(
                    values = listOf("LOW", "MODERATE", "HIGH"),
                    description = "Current thermal/RAM/stability risk level for running clones"
                ),
                "summary" to Schema.string(description = "One-sentence rationale based on telemetry"),
                "freezeTimeoutSec" to Schema.integer(description = "Recommended freeze heartbeat timeout (5..60)"),
                "whiteScreenThresholdPct" to Schema.integer(description = "Recommended blank-white pixel threshold (70..99)"),
                "autoRecoveryBackoffSec" to Schema.integer(description = "Recommended restart backoff seconds (1..15)"),
                "thumbnailRefreshSec" to Schema.integer(description = "Recommended live snapshot interval seconds (2..20)"),
                "recommendedMaxLocalClones" to Schema.integer(description = "Safe concurrent local clone count"),
                "actions" to Schema.array(
                    items = Schema.string(),
                    description = "2 to 4 short actionable steps"
                )
            )
        )
    }

    private fun createTuningModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = SYSTEM_PROMPT,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = tuningSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTuneModel by lazy {
        createTuningModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackTuneModel by lazy {
        createTuningModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun buildFleetContextSummary(
        clones: List<CloneInstanceEntity>,
        hosts: List<CloudHostEntity>,
        events: List<RecoveryEventEntity>,
        telemetry: DeviceTelemetry,
        preferences: AppPreferences
    ): String = buildString {
        appendLine("Device telemetry: RAM ${telemetry.usedRamMb}/${telemetry.totalRamMb} MB (${(telemetry.ramUsageFraction * 100).toInt()}%), CPU ${telemetry.cpuCores} cores, Battery ${telemetry.batteryPercent}% (charging=${telemetry.isCharging}), Temp ${telemetry.batteryTempC}C.")
        appendLine("Watchdog prefs: enabled=${preferences.globalWatchdogEnabled}, freezeTimeout=${preferences.defaultFreezeTimeoutSec}s, whiteThreshold=${preferences.defaultWhiteScreenThresholdPct}%, backoff=${preferences.autoRecoveryBackoffSec}s, thumbRefresh=${preferences.thumbnailRefreshSec}s.")
        appendLine("Clones (${clones.size}):")
        clones.take(20).forEach { c ->
            appendLine("- ${c.name} [${c.accountLabel}] status=${c.status}, mode=${c.mode}, profile=${c.profile} (${c.resourceProfile.ramMb}MB/${c.currentFps}fps), uptime=${c.uptimeSeconds}s, recoveries=${c.totalRecoveries}, node=${c.nodeId}, lastError=${c.lastErrorReason ?: "none"}")
        }
        appendLine("Hosts (${hosts.size}):")
        hosts.forEach { h ->
            appendLine("- ${h.name} local=${h.isLocal} status=${h.lastStatus} latency=${h.lastLatencyMs ?: -1}ms maxSlots=${h.maxSlots} region=${h.region}")
        }
        appendLine("Recent recovery events (${events.size}):")
        events.take(8).forEach { e ->
            appendLine("- ${e.cloneName}: ${e.faultType} -> ${e.actionTaken} (${e.durationMs}ms) ${e.detail}")
        }
    }

    suspend fun streamFleetBrief(
        contextSummary: String,
        onDelta: (String) -> Unit
    ): String = runWithFallback { model ->
        val accumulated = StringBuilder()
        val prompt = "Give a concise Fleet Health Brief covering (1) current stability, " +
            "(2) device RAM/thermal headroom, and (3) top 2-3 actions for overnight AFK runs.\n\n$contextSummary"
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onDelta(accumulated.toString())
            }
        }
        accumulated.toString()
    }

    suspend fun generateRecoveryTuningPlan(
        contextSummary: String
    ): RecoveryTuningPlan {
        val jsonString = runWithFallback(
            primary = primaryTuneModel,
            fallback = fallbackTuneModel
        ) { model ->
            val buffer = StringBuilder()
            val prompt = "Analyze this CloneGrid fleet telemetry and produce an optimal JSON watchdog " +
                "recovery & snapshot configuration plan for stable overnight operation.\n\n$contextSummary"
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonString.isBlank()) {
            throw IllegalStateException("Model returned empty tuning JSON.")
        }
        val json = JSONObject(jsonString)
        val actionsArray = json.getJSONArray("actions")
        val actions = (0 until actionsArray.length()).map { actionsArray.getString(it) }
        return RecoveryTuningPlan(
            riskLevel = json.optString("riskLevel", "MODERATE"),
            summary = json.optString("summary", "Tuning recommendations generated from current telemetry."),
            freezeTimeoutSec = json.getInt("freezeTimeoutSec").coerceIn(5, 60),
            whiteScreenThresholdPct = json.getInt("whiteScreenThresholdPct").coerceIn(70, 99),
            autoRecoveryBackoffSec = json.getInt("autoRecoveryBackoffSec").coerceIn(1, 15),
            thumbnailRefreshSec = json.getInt("thumbnailRefreshSec").coerceIn(2, 20),
            recommendedMaxLocalClones = json.getInt("recommendedMaxLocalClones").coerceIn(1, 16),
            actions = actions
        )
    }

    suspend fun streamSnapshotInspection(
        cloneName: String,
        statusLabel: String,
        bitmap: Bitmap,
        onDelta: (String) -> Unit
    ): String = runWithFallback { model ->
        val accumulated = StringBuilder()
        val prompt = content {
            image(bitmap)
            text(
                "Inspect this live thumbnail from container '$cloneName' (current status: $statusLabel). " +
                    "Briefly check for white-screen blanks, frozen/loading loops, low-contrast rendering issues, " +
                    "or visible progress cues. Reply in 3 concise bullet points."
            )
        }
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onDelta(accumulated.toString())
            }
        }
        accumulated.toString()
    }

    suspend fun streamChatReply(
        history: List<Content>,
        contextSummary: String,
        userMessage: String,
        onDelta: (String) -> Unit
    ): String = runWithFallback { model ->
        val chat = model.startChat(history = history)
        val enriched = if (history.isEmpty()) {
            "Current fleet snapshot:\n$contextSummary\n\nUser question: $userMessage"
        } else {
            "User question: $userMessage"
        }
        val accumulated = StringBuilder()
        chat.sendMessageStream(enriched).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onDelta(accumulated.toString())
            }
        }
        accumulated.toString()
    }
}
