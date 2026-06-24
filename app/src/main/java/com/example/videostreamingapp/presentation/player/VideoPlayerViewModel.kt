package com.example.videostreamingapp.presentation.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.data.local.VideoProgressRepository
import com.example.videostreamingapp.domain.repository.WatchHistoryRepository
import com.example.videostreamingapp.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VideoPlayerUiState(
    val savedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isSaving: Boolean = false
)

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    private val progressRepository: VideoProgressRepository,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState

    fun loadSavedState(videoId: String) {
        viewModelScope.launch {
            val pos = progressRepository.getProgressFlow(videoId).first()
            val speed = progressRepository.getPlaybackSpeedFlow().first()
            _uiState.value = _uiState.value.copy(savedPositionMs = pos, playbackSpeed = speed)
        }
    }

    fun saveProgress(videoId: String, positionMs: Long) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true)
            progressRepository.saveProgress(videoId, positionMs)
            // save to Firestore watch history if user is signed in
            try {
                val user = authRepository.observeAuthState().first()
                if (user != null) {
                    watchHistoryRepository.saveProgress(user.id, videoId, positionMs)
                }
            } catch (_: Exception) {}

            _uiState.value = _uiState.value.copy(isSaving = false, savedPositionMs = positionMs)
        }
    }

    fun savePlaybackSpeed(speed: Float) {
        viewModelScope.launch { progressRepository.savePlaybackSpeed(speed); _uiState.value = _uiState.value.copy(playbackSpeed = speed) }
    }
}
