package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ThemeModePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cleartrace_prefs")

data class UserSettings(
    val dailyGoalMinutes: Int = 240,
    val includeSystemApps: Boolean = true,
    val themeMode: ThemeModePreference = ThemeModePreference.SYSTEM
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val INCLUDE_SYSTEM_APPS = booleanPreferencesKey("include_system_apps")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeModePreference.SYSTEM.name
        val themeMode = runCatching { ThemeModePreference.valueOf(themeStr) }
            .getOrDefault(ThemeModePreference.SYSTEM)
        UserSettings(
            dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MINUTES] ?: 240,
            includeSystemApps = prefs[Keys.INCLUDE_SYSTEM_APPS] ?: true,
            themeMode = themeMode
        )
    }

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(30, 960)
        }
    }

    suspend fun setIncludeSystemApps(include: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.INCLUDE_SYSTEM_APPS] = include
        }
    }

    suspend fun setThemeMode(mode: ThemeModePreference) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}
