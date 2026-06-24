package com.example.videostreamingapp.presentation.admin

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.data.jellyfin.JellyfinResult
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.AdminRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdminUiState(
    val videos: List<VideoItem> = emptyList(),
    val isLoading: Boolean = false,
    val editing: VideoItem? = null,
    val showAddSheet: Boolean = false,
    val errorMessage: String? = null,
    val lastCreatedId: String? = null,
    val form: AdminForm = AdminForm(),
    val isSyncing: Boolean = false,
    val syncMessage: String? = null,
    val lastSyncTime: Long = 0L,
    val totalMovies: Int = 0,
    val totalShows: Int = 0,
    val totalLibraryItems: Int = 0,
    val isPickerOpen: Boolean = false
)

data class AdminForm(
    val title: String = "",
    val description: String = "",
    val driveFileId: String = "",
    val thumbnailUrl: String = "",
    val category: String = "",
    val durationLabel: String = "",
    val jellyfinItemId: String = ""
)

private const val TAG = "ADMIN_DEBUG"

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val adminRepository: AdminRepository,
    private val jellyfinRepository: JellyfinRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null

    init {
        Log.d(TAG, "AdminViewModel init")
        observeVideos()
    }

    private fun observeVideos() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                adminRepository.fetchAllFlow()
                    .collect { list ->
                        Log.d(TAG, "observeVideos: received ${list.size} videos")
                        _uiState.update { it.copy(isLoading = false, videos = list, errorMessage = null) }
                    }
            } catch (t: Throwable) {
                Log.e(TAG, "observeVideos: outer exception", t)
                _uiState.update { it.copy(isLoading = false, errorMessage = t.message ?: "Failed to load videos") }
            }
        }
    }

    // --- Form mutations ---

    fun onTitleChanged(value: String) = updateForm { it.copy(title = value) }
    fun onDescriptionChanged(value: String) = updateForm { it.copy(description = value) }
    fun onDriveFileIdChanged(value: String) = updateForm { it.copy(driveFileId = value) }
    fun onThumbnailUrlChanged(value: String) = updateForm { it.copy(thumbnailUrl = value) }
    fun onCategoryChanged(value: String) = updateForm { it.copy(category = value) }
    fun onDurationChanged(value: String) = updateForm { it.copy(durationLabel = value) }
    fun onJellyfinItemIdChanged(value: String) = updateForm { it.copy(jellyfinItemId = value) }

    private fun updateForm(transform: (AdminForm) -> AdminForm) {
        _uiState.update { it.copy(form = transform(it.form), errorMessage = null) }
    }

    // --- UI control ---

    fun openAddSheet() {
        _uiState.update {
            it.copy(showAddSheet = true, editing = null, form = AdminForm())
        }
    }

    fun openEditSheet(video: VideoItem) {
        _uiState.update {
            it.copy(
                showAddSheet = true,
                editing = video,
                form = AdminForm(
                    title = video.title,
                    description = video.description,
                    driveFileId = video.driveFileId,
                    thumbnailUrl = video.thumbnailUrl,
                    category = video.category,
                    durationLabel = video.durationLabel,
                    jellyfinItemId = video.jellyfinItemId
                )
            )
        }
    }

    fun closeSheet() {
        _uiState.update { it.copy(showAddSheet = false, editing = null, errorMessage = null) }
    }

    fun openJellyfinPicker() {
        _uiState.update { it.copy(isPickerOpen = true, errorMessage = null) }
    }

    fun closeJellyfinPicker() {
        _uiState.update { it.copy(isPickerOpen = false) }
    }

    /** Pre-fill the form from a chosen Jellyfin item. */
    fun selectJellyfinItem(item: VideoItem) {
        _uiState.update {
            it.copy(
                isPickerOpen = false,
                form = it.form.copy(
                    title = item.title,
                    description = item.description,
                    driveFileId = "",                       // unused for new entries
                    thumbnailUrl = item.thumbnailUrl,
                    category = item.category,
                    durationLabel = item.durationLabel,
                    jellyfinItemId = item.id
                )
            )
        }
    }

    // --- CRUD ---

    fun submitForm() {
        val state = _uiState.value
        val form = state.form
        if (form.title.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title is required.") }
            return
        }
        val editing = state.editing
        if (editing == null) addVideo(form) else updateVideo(editing.id, form)
    }

    private fun addVideo(form: AdminForm) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val video = VideoItem(
                    id = "",
                    title = form.title.trim(),
                    description = form.description.trim(),
                    thumbnailUrl = form.thumbnailUrl.trim(),
                    driveFileId = form.driveFileId.trim(),
                    category = form.category.trim().ifBlank { "Featured" },
                    durationLabel = form.durationLabel.trim(),
                    jellyfinItemId = form.jellyfinItemId.trim()
                )
                val newId = adminRepository.addVideo(video)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        showAddSheet = false,
                        editing = null,
                        lastCreatedId = newId,
                        form = AdminForm()
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = t.message ?: "Failed to add video")
                }
            }
        }
    }

    private fun updateVideo(videoId: String, form: AdminForm) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                adminRepository.updateVideo(
                    videoId,
                    mapOf(
                        "title" to form.title.trim(),
                        "description" to form.description.trim(),
                        "thumbnailUrl" to form.thumbnailUrl.trim(),
                        "driveFileId" to form.driveFileId.trim(),
                        "category" to form.category.trim().ifBlank { "Featured" },
                        "durationLabel" to form.durationLabel.trim()
                    )
                )
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        showAddSheet = false,
                        editing = null,
                        form = AdminForm()
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = t.message ?: "Failed to update video")
                }
            }
        }
    }

    fun deleteVideo(videoId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                adminRepository.deleteVideo(videoId)
                _uiState.update { it.copy(isLoading = false) }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = t.message ?: "Failed to delete video")
                }
            }
        }
    }

    fun consumeLastCreatedId() = _uiState.update { it.copy(lastCreatedId = null) }
    fun clearError() = _uiState.update { it.copy(errorMessage = null) }

    // --- Jellyfin sync ---

    fun syncJellyfinLibrary() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncMessage = null, errorMessage = null) }
            when (val result = jellyfinRepository.refreshLibrary()) {
                is JellyfinResult.Success -> {
                    val movies = result.data
                    val shows = when (val r = jellyfinRepository.fetchShows()) {
                        is JellyfinResult.Success -> r.data
                        is JellyfinResult.Failure -> emptyList()
                    }
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncMessage = "Synced ${movies.size} movies from Jellyfin.",
                            lastSyncTime = System.currentTimeMillis(),
                            totalMovies = movies.size,
                            totalShows = shows.size,
                            totalLibraryItems = movies.size + shows.size
                        )
                    }
                }
                is JellyfinResult.Failure -> _uiState.update {
                    it.copy(
                        isSyncing = false,
                        syncMessage = "Sync failed: ${result.message}"
                    )
                }
            }
        }
    }

    fun rescanLibrary() = syncJellyfinLibrary()

    fun consumeSyncMessage() = _uiState.update { it.copy(syncMessage = null) }
}