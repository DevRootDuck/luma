package com.luma.camera.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luma.camera.storage.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepo: SettingsRepository,
    private val mediaRepo: MediaRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val usedBytes: StateFlow<Long> = mediaRepo.totalBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() { _message.value = null }

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun cleanTemporaryFiles() {
        viewModelScope.launch {
            val n = mediaRepo.cleanOrphans()
            _message.value = if (n == 0) "Nenhum arquivo temporário para remover." else "$n arquivo(s) temporário(s) removido(s)."
        }
    }
}
