package com.example.practicelistening.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.practicelistening.domain.model.ThemeVariant
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "appearance_settings")

class ThemeRepository(context: Context) {
    private val dataStore = context.applicationContext.themeDataStore

    val selectedTheme: Flow<ThemeVariant> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw error
        }
        .map { preferences ->
            val storedName = preferences[SELECTED_THEME_KEY]
            ThemeVariant.entries.firstOrNull { it.name == storedName }
                ?: ThemeVariant.LightBlue
        }

    suspend fun selectTheme(theme: ThemeVariant) {
        dataStore.edit { preferences ->
            preferences[SELECTED_THEME_KEY] = theme.name
        }
    }

    private companion object {
        val SELECTED_THEME_KEY = stringPreferencesKey("selected_theme")
    }
}
