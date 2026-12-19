package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "next_study_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: String = "en", // "en" or "ne"
    val notificationsEnabled: Boolean = true,
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 6,
    val maleVoicePreferred: Boolean = true,
    val lastSyncEpochMs: Long = 0L,
)

class StudyPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val MALE_VOICE = booleanPreferencesKey("male_voice_preferred")
        val LAST_SYNC = longPreferencesKey("last_sync_epoch_ms")
    }

    val prefsFlow: Flow<AppPrefs> = context.dataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM
        AppPrefs(
            themeMode = theme,
            language = prefs[Keys.LANGUAGE] ?: "en",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            quietHoursStart = prefs[Keys.QUIET_START] ?: 22,
            quietHoursEnd = prefs[Keys.QUIET_END] ?: 6,
            maleVoicePreferred = prefs[Keys.MALE_VOICE] ?: true,
            lastSyncEpochMs = prefs[Keys.LAST_SYNC] ?: 0L,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(lang: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = lang }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setQuietHours(startHour: Int, endHour: Int) {
        context.dataStore.edit {
            it[Keys.QUIET_START] = startHour.coerceIn(0, 23)
            it[Keys.QUIET_END] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setMaleVoicePreferred(male: Boolean) {
        context.dataStore.edit { it[Keys.MALE_VOICE] = male }
    }

    suspend fun setLastSyncEpochMs(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = epochMs }
    }
}
