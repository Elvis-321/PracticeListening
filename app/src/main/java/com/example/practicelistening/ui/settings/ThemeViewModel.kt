package com.example.practicelistening.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.practicelistening.data.repository.ThemeRepository
import com.example.practicelistening.domain.model.ThemeMode
import com.example.practicelistening.domain.model.ThemePalette
import com.example.practicelistening.domain.model.ThemePreference
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ThemeViewModel(
    private val repository: ThemeRepository
) : ViewModel() {
    val themePreference: StateFlow<ThemePreference> = repository.themePreference.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ThemePreference()
    )

    fun selectMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.selectMode(mode)
        }
    }

    fun selectPalette(palette: ThemePalette) {
        viewModelScope.launch {
            repository.selectPalette(palette)
        }
    }
}

class ThemeViewModelFactory(
    private val repository: ThemeRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(ThemeViewModel::class.java))
        return ThemeViewModel(repository) as T
    }
}
