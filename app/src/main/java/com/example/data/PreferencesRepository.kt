package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(loadFromDisk())
    val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    private fun loadFromDisk(): AppPreferences = AppPreferences(
        themeMode = ThemeMode.fromName(prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name),
        globalWatchdogEnabled = prefs.getBoolean(KEY_WATCHDOG_ENABLED, true),
        defaultFreezeTimeoutSec = prefs.getInt(KEY_FREEZE_TIMEOUT, 18),
        defaultWhiteScreenThresholdPct = prefs.getInt(KEY_WHITE_THRESHOLD, 92),
        thumbnailRefreshSec = prefs.getInt(KEY_THUMB_REFRESH, 4),
        isGridLayout = prefs.getBoolean(KEY_IS_GRID, true),
        autoRecoveryBackoffSec = prefs.getInt(KEY_BACKOFF_SEC, 3)
    )

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _preferences.value = _preferences.value.copy(themeMode = mode)
    }

    fun setGlobalWatchdogEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WATCHDOG_ENABLED, enabled).apply()
        _preferences.value = _preferences.value.copy(globalWatchdogEnabled = enabled)
    }

    fun setDefaultFreezeTimeoutSec(seconds: Int) {
        val clamped = seconds.coerceIn(5, 120)
        prefs.edit().putInt(KEY_FREEZE_TIMEOUT, clamped).apply()
        _preferences.value = _preferences.value.copy(defaultFreezeTimeoutSec = clamped)
    }

    fun setDefaultWhiteScreenThresholdPct(pct: Int) {
        val clamped = pct.coerceIn(70, 99)
        prefs.edit().putInt(KEY_WHITE_THRESHOLD, clamped).apply()
        _preferences.value = _preferences.value.copy(defaultWhiteScreenThresholdPct = clamped)
    }

    fun setThumbnailRefreshSec(seconds: Int) {
        val clamped = seconds.coerceIn(2, 30)
        prefs.edit().putInt(KEY_THUMB_REFRESH, clamped).apply()
        _preferences.value = _preferences.value.copy(thumbnailRefreshSec = clamped)
    }

    fun setGridLayout(isGrid: Boolean) {
        prefs.edit().putBoolean(KEY_IS_GRID, isGrid).apply()
        _preferences.value = _preferences.value.copy(isGridLayout = isGrid)
    }

    fun setAutoRecoveryBackoffSec(seconds: Int) {
        val clamped = seconds.coerceIn(1, 30)
        prefs.edit().putInt(KEY_BACKOFF_SEC, clamped).apply()
        _preferences.value = _preferences.value.copy(autoRecoveryBackoffSec = clamped)
    }

    companion object {
        private const val PREFS_NAME = "clonegrid_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_WATCHDOG_ENABLED = "watchdog_enabled"
        private const val KEY_FREEZE_TIMEOUT = "freeze_timeout_sec"
        private const val KEY_WHITE_THRESHOLD = "white_screen_threshold_pct"
        private const val KEY_THUMB_REFRESH = "thumb_refresh_sec"
        private const val KEY_IS_GRID = "is_grid_layout"
        private const val KEY_BACKOFF_SEC = "backoff_sec"
    }
}
