package com.example.practicelistening.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.practicelistening.domain.importing.MediaImportProgress
import com.example.practicelistening.data.repository.ContentRepository
import com.example.practicelistening.domain.model.ListeningContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val contents: List<ListeningContent> = emptyList(),
    val importProgress: MediaImportProgress? = null,
    val message: String? = null
)

class HomeViewModel(
    private val repository: ContentRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeContents().collect { contents ->
                _uiState.update { it.copy(contents = contents) }
            }
        }
    }

    fun importContent(uri: Uri) {
        if (_uiState.value.importProgress != null) return
        viewModelScope.launch {
            runCatching {
                repository.importContent(uri) { progress ->
                    _uiState.update { it.copy(importProgress = progress) }
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(importProgress = null, message = "Archivo agregado")
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        importProgress = null,
                        message = error.message ?: "No se pudo agregar el archivo"
                    )
                }
            }
        }
    }

    fun importPlisten(uri: Uri) {
        if (_uiState.value.importProgress != null) return
        viewModelScope.launch {
            runCatching {
                repository.importPlisten(uri) { progress ->
                    _uiState.update { it.copy(importProgress = progress) }
                }
            }.onSuccess { imported ->
                _uiState.update {
                    it.copy(
                        importProgress = null,
                        message = "${imported.title} importada correctamente"
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        importProgress = null,
                        message = error.message ?: "No se pudo importar el .plisten"
                    )
                }
            }
        }
    }

    fun updateContent(content: ListeningContent) {
        viewModelScope.launch {
            repository.updateContent(content)
        }
    }

    fun deleteContent(content: ListeningContent) {
        viewModelScope.launch {
            repository.deleteContent(content)
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }
}

class HomeViewModelFactory(
    private val repository: ContentRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(HomeViewModel::class.java))
        return HomeViewModel(repository) as T
    }
}
