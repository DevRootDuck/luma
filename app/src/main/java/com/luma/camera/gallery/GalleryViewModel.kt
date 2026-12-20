package com.luma.camera.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luma.camera.storage.MediaEntity
import com.luma.camera.storage.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val repo: MediaRepository) : ViewModel() {

    /** null enquanto carrega; lista vazia quando não há capturas. */
    val items: StateFlow<List<MediaEntity>?> = repo.all
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() { _message.value = null }

    fun delete(entities: List<MediaEntity>) {
        viewModelScope.launch {
            repo.delete(entities)
            _message.value = if (entities.size == 1) "Captura excluída." else "${entities.size} capturas excluídas."
        }
    }

    fun exportVideo(entity: MediaEntity) {
        viewModelScope.launch {
            val alreadyExported = entity.exportedVideoUri != null
            val uri = repo.exportVideo(entity)
            _message.value = when {
                uri == null -> "Não foi possível exportar o vídeo."
                alreadyExported -> "Este vídeo já está em Filmes/Luma."
                else -> "Vídeo exportado para Filmes/Luma."
            }
        }
    }

    fun setKeyFrame(entity: MediaEntity, offsetMs: Long) {
        viewModelScope.launch {
            val updated = repo.setKeyFrame(entity, offsetMs)
            _message.value = if (updated != null) "Nova foto principal definida." else "Não foi possível definir a foto principal."
        }
    }

    fun restoreOriginal(entity: MediaEntity) {
        viewModelScope.launch {
            val updated = repo.restoreOriginalKeyFrame(entity)
            _message.value = if (updated != null) "Foto principal original restaurada." else "A foto original não está mais disponível."
        }
    }
}
