package io.github.gonnavrem.mandarinwidget.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridCalibration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingsStore(
    private val prefs: SharedPreferences
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val lock = Any()
    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<GlobalSettings> = _settings.asStateFlow()

    private val _launcherGridCalibration = MutableStateFlow(loadLauncherGridCalibration())
    val launcherGridCalibration: StateFlow<LauncherGridCalibration?> = _launcherGridCalibration.asStateFlow()

    fun current(): GlobalSettings = _settings.value

    fun save(newSettings: GlobalSettings): GlobalSettings = synchronized(lock) {
        val encoded = json.encodeToString(newSettings)
        prefs.edit().putString(KEY_GLOBAL_SETTINGS_JSON, encoded).apply()
        _settings.value = newSettings
        newSettings
    }

    fun update(transform: (GlobalSettings) -> GlobalSettings): GlobalSettings = synchronized(lock) {
        val updated = transform(_settings.value)
        val encoded = json.encodeToString(updated)
        prefs.edit().putString(KEY_GLOBAL_SETTINGS_JSON, encoded).apply()
        _settings.value = updated
        updated
    }

    fun currentLauncherGridCalibration(): LauncherGridCalibration? = _launcherGridCalibration.value

    fun saveLauncherGridCalibration(
        calibration: LauncherGridCalibration
    ): LauncherGridCalibration = synchronized(lock) {
        val encoded = json.encodeToString(calibration)
        prefs.edit().putString(KEY_LAUNCHER_GRID_CALIBRATION_JSON, encoded).apply()
        _launcherGridCalibration.value = calibration
        calibration
    }

    private fun loadSettings(): GlobalSettings {
        val raw = prefs.getString(KEY_GLOBAL_SETTINGS_JSON, null) ?: return GlobalSettings()
        return try {
            json.decodeFromString<GlobalSettings>(raw)
        } catch (e: SerializationException) {
            logWarning("Failed to deserialize stored GlobalSettings; falling back to defaults.", e)
            GlobalSettings()
        } catch (e: IllegalArgumentException) {
            logWarning("Invalid stored GlobalSettings JSON; falling back to defaults.", e)
            GlobalSettings()
        }
    }

    private fun loadLauncherGridCalibration(): LauncherGridCalibration? {
        val raw = prefs.getString(KEY_LAUNCHER_GRID_CALIBRATION_JSON, null) ?: return null
        return try {
            json.decodeFromString<LauncherGridCalibration>(raw)
        } catch (e: SerializationException) {
            logWarning("Failed to deserialize stored LauncherGridCalibration; ignoring.", e)
            null
        } catch (e: IllegalArgumentException) {
            logWarning("Invalid stored LauncherGridCalibration JSON; ignoring.", e)
            null
        }
    }

    private fun logWarning(message: String, throwable: Throwable) {
        try {
            Log.w(TAG, message, throwable)
        } catch (_: RuntimeException) {
            // Safe no-op when android.util.Log is unmocked in pure JVM unit tests.
        }
    }

    companion object {
        private const val TAG = "SettingsStore"
        const val PREFS_NAME = "mandarin_widget_prefs"
        const val KEY_GLOBAL_SETTINGS_JSON = "global_settings_json"
        const val KEY_LAUNCHER_GRID_CALIBRATION_JSON = "launcher_grid_calibration_json"

        private val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
