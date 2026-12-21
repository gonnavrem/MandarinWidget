package io.github.gonnavrem.mandarinwidget.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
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

    private fun loadSettings(): GlobalSettings {
        val raw = prefs.getString(KEY_GLOBAL_SETTINGS_JSON, null) ?: return GlobalSettings()
        return try {
            json.decodeFromString<GlobalSettings>(raw)
        } catch (e: SerializationException) {
            Log.w(TAG, "Failed to deserialize stored GlobalSettings; falling back to defaults.", e)
            GlobalSettings()
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Invalid stored GlobalSettings JSON; falling back to defaults.", e)
            GlobalSettings()
        }
    }

    companion object {
        private const val TAG = "SettingsStore"
        const val PREFS_NAME = "mandarin_widget_prefs"
        const val KEY_GLOBAL_SETTINGS_JSON = "global_settings_json"

        private val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
