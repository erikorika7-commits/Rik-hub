package com.example.data

enum class CloneStatus(val label: String, val isIssue: Boolean = false) {
    RUNNING("Running"),
    PAUSED("Paused"),
    STOPPED("Stopped"),
    FROZEN("Frozen", isIssue = true),
    WHITE_SCREEN("White screen", isIssue = true),
    CRASHED("Crashed", isIssue = true),
    RECOVERING("Recovering", isIssue = true);

    companion object {
        fun fromName(value: String): CloneStatus =
            entries.firstOrNull { it.name == value } ?: STOPPED
    }
}

enum class CloneMode(val label: String) {
    SANDBOX("Built-in Sandbox"),
    WEB_URL("Web / Cloud URL");

    companion object {
        fun fromName(value: String): CloneMode =
            entries.firstOrNull { it.name == value } ?: SANDBOX
    }
}

enum class ResourceProfile(val label: String, val ramMb: Int, val fpsCap: Int, val summary: String) {
    LIGHT("Lightweight", 1024, 30, "1 GB • 30 FPS"),
    BALANCED("Balanced", 2048, 45, "2 GB • 45 FPS"),
    PERFORMANCE("Performance", 4096, 60, "4 GB • 60 FPS");

    companion object {
        fun fromName(value: String): ResourceProfile =
            entries.firstOrNull { it.name == value } ?: LIGHT
    }
}

enum class FaultType(val label: String) {
    FREEZE("Freeze timeout"),
    WHITE_SCREEN("White screen"),
    CRASH("Process crash"),
    HEALTH_CHECK("Manual sweep");

    companion object {
        fun fromName(value: String): FaultType =
            entries.firstOrNull { it.name == value } ?: HEALTH_CHECK
    }
}

enum class HostStatus(val label: String) {
    LOCAL("On-device"),
    ONLINE("Online"),
    UNREACHABLE("Unreachable"),
    UNCONFIGURED("Not checked");

    companion object {
        fun fromName(value: String): HostStatus =
            entries.firstOrNull { it.name == value } ?: UNCONFIGURED
    }
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromName(value: String): ThemeMode =
            entries.firstOrNull { it.name == value } ?: DARK
    }
}

data class DeviceTelemetry(
    val usedRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val cpuCores: Int = 0,
    val batteryPercent: Int = 0,
    val batteryTempC: Float = 0f,
    val isCharging: Boolean = false
) {
    val ramUsageFraction: Float
        get() = if (totalRamMb > 0L) (usedRamMb.toFloat() / totalRamMb.toFloat()).coerceIn(0f, 1f) else 0f
}

data class WatchdogPulse(
    val isActive: Boolean = true,
    val lastSweepMillis: Long = 0L,
    val sweepsCompleted: Int = 0,
    val activeIssuesCount: Int = 0,
    val lastMessage: String = "Monitoring active containers"
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val globalWatchdogEnabled: Boolean = true,
    val defaultFreezeTimeoutSec: Int = 18,
    val defaultWhiteScreenThresholdPct: Int = 92,
    val thumbnailRefreshSec: Int = 4,
    val isGridLayout: Boolean = true,
    val autoRecoveryBackoffSec: Int = 3
)
