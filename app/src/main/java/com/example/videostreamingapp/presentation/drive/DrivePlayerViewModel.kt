package com.example.videostreamingapp.presentation.drive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.data.drive.DrivePlayerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DrivePlayerUiState(
    val isLoading: Boolean = false,
    val playableUrl: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class DrivePlayerViewModel @Inject constructor(
    private val drivePlayerRepository: DrivePlayerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DrivePlayerUiState())
    val uiState: StateFlow<DrivePlayerUiState> = _uiState.asStateFlow()

    fun loadPlayable(fileIdOrUrl: String, apiKey: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, playableUrl = null, errorMessage = null) }
            try {
                val url = drivePlayerRepository.getPlayableUrl(fileIdOrUrl, apiKey)
                _uiState.update { it.copy(isLoading = false, playableUrl = url, errorMessage = null) }
            } catch (t: Throwable) {
                _uiState.update { it.copy(isLoading = false, playableUrl = null, errorMessage = t.message ?: "Failed to get playable URL") }
            }
        }
    }
}
