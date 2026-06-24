package com.example.videostreamingapp.presentation.video

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.VideoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VideoUiState(
    val isLoading: Boolean = false,
    val video: VideoItem? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class VideoViewModel @Inject constructor(
    private val videoRepository: VideoRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(VideoUiState(isLoading = true))
    val uiState: StateFlow<VideoUiState> = _uiState

    fun loadVideo(videoId: String) {
        _uiState.value = VideoUiState(isLoading = true)
        viewModelScope.launch {
            try {
                val video = videoRepository.getVideoById(videoId)
                if (video != null) {
                    _uiState.value = VideoUiState(isLoading = false, video = video)
                } else {
                    _uiState.value = VideoUiState(isLoading = false, errorMessage = "Video not found")
                }
            } catch (e: Exception) {
                _uiState.value = VideoUiState(isLoading = false, errorMessage = e.message ?: "Unknown error")
            }
        }
    }
}
