package com.transcribestudio.app.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("transcribe_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        return AppSettings(
            preferCaptions = prefs.getBoolean(KEY_PREFER_CAPTIONS, true),
            includeTimestamps = prefs.getBoolean(KEY_TIMESTAMPS, false),
            language = prefs.getString(KEY_LANGUAGE, "") ?: "",
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_PREFER_CAPTIONS, settings.preferCaptions)
            .putBoolean(KEY_TIMESTAMPS, settings.includeTimestamps)
            .putString(KEY_LANGUAGE, settings.language.trim())
            .apply()
    }

    companion object {
        private const val KEY_PREFER_CAPTIONS = "prefer_captions"
        private const val KEY_TIMESTAMPS = "include_timestamps"
        private const val KEY_LANGUAGE = "language"
    }
}
