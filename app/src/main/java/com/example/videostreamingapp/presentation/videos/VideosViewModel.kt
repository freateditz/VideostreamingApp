package com.example.videostreamingapp.presentation.videos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.data.jellyfin.JellyfinResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VideosUiState(
    val isLoading: Boolean = false,
    val videos: List<VideoItem> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Drives the home listing. Loads movies from Jellyfin via [JellyfinRepository].
 */
@HiltViewModel
class VideosViewModel @Inject constructor(
    private val jellyfinRepository: JellyfinRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideosUiState())
    val uiState: StateFlow<VideosUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadAll()
    }

    fun loadAll() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = jellyfinRepository.fetchMovies()) {
                is JellyfinResult.Success -> _uiState.update {
                    it.copy(isLoading = false, videos = result.data, errorMessage = null)
                }
                is JellyfinResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, videos = emptyList(), errorMessage = result.message)
                }
            }
        }
    }

    fun search(query: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val trimmed = query.trim()
            val result = if (trimmed.isBlank()) {
                jellyfinRepository.fetchMovies()
            } else {
                jellyfinRepository.searchMovies(trimmed)
            }
            when (result) {
                is JellyfinResult.Success -> _uiState.update {
                    it.copy(isLoading = false, videos = result.data, errorMessage = null)
                }
                is JellyfinResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, videos = emptyList(), errorMessage = result.message)
                }
            }
        }
    }

    suspend fun fetchOnce(): List<VideoItem> = when (val r = jellyfinRepository.fetchMovies()) {
        is JellyfinResult.Success -> r.data
        is JellyfinResult.Failure -> emptyList()
    }
}