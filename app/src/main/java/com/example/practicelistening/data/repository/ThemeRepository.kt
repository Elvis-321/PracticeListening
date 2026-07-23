package com.example.practicelistening.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.practicelistening.domain.model.ThemeMode
import com.example.practicelistening.domain.model.ThemePalette
import com.example.practicelistening.domain.model.ThemePreference
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "appearance_settings")

class ThemeRepository(context: Context) {
    private val dataStore = context.applicationContext.themeDataStore

    val themePreference: Flow<ThemePreference> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw error
        }
        .map { preferences ->
            val legacyPreference = migrateLegacyPreference(
                preferences[LEGACY_SELECTED_THEME_KEY]
            )
            val mode = preferences[THEME_MODE_KEY]
                ?.let { storedMode ->
                    ThemeMode.entries.firstOrNull { it.name == storedMode }
                }
            val palette = preferences[THEME_PALETTE_KEY]
                ?.let { storedPalette ->
                    ThemePalette.entries.firstOrNull { it.name == storedPalette }
                }

            ThemePreference(
                mode = mode ?: legacyPreference.mode,
                palette = palette ?: legacyPreference.palette
            )
        }

    suspend fun selectMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = mode.name
        }
    }

    suspend fun selectPalette(palette: ThemePalette) {
        dataStore.edit { preferences ->
            preferences[THEME_PALETTE_KEY] = palette.name
        }
    }

    private companion object {
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        val THEME_PALETTE_KEY = stringPreferencesKey("theme_palette")
        val LEGACY_SELECTED_THEME_KEY = stringPreferencesKey("selected_theme")

        fun migrateLegacyPreference(legacyTheme: String?): ThemePreference =
            when (legacyTheme) {
                "LightBlue" -> ThemePreference(ThemeMode.Light, ThemePalette.Blue)
                "LightGreen" -> ThemePreference(ThemeMode.Light, ThemePalette.Green)
                "LightOrange" -> ThemePreference(ThemeMode.Light, ThemePalette.Plum)
                "DarkPurple" -> ThemePreference(ThemeMode.Dark, ThemePalette.Plum)
                "DarkTeal" -> ThemePreference(ThemeMode.Dark, ThemePalette.Green)
                else -> ThemePreference()
            }
    }
}
