package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mangabind_prefs")

data class ReaderSettings(
    val autoResumeLastPage: Boolean = true,
    val themeMode: String = "DARK"
)

class ReaderPreferences(private val context: Context) {
    private object Keys {
        val AUTO_RESUME = booleanPreferencesKey("auto_resume_last_page")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        ReaderSettings(
            autoResumeLastPage = prefs[Keys.AUTO_RESUME] ?: true,
            themeMode = prefs[Keys.THEME_MODE] ?: "DARK"
        )
    }

    suspend fun setAutoResumeLastPage(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_RESUME] = enabled
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode
        }
    }
}
