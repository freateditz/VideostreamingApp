package com.example.videostreamingapp.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.data.jellyfin.JellyfinResult
import com.example.videostreamingapp.domain.model.UserSession
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val user: UserSession? = null,
    val videos: List<VideoItem> = emptyList(),
    val recentlyWatched: List<VideoItem> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Powers the user-facing Home screen. Movie catalog is fetched from Jellyfin
 * (so no Firestore video reads are required for the listing). Watch history is
 * not part of this migration, so `recentlyWatched` resolves to an empty list
 * for now.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val jellyfinRepository: JellyfinRepository
) : ViewModel() {

    private val catalogState = MutableStateFlow(CatalogState())

    private val catalogFlow = flow {
        // Emit cached then refresh from server
        emit(catalogState.value.items)
        val result = jellyfinRepository.fetchMovies()
        when (result) {
            is JellyfinResult.Success -> {
                catalogState.value = CatalogState(items = result.data, errorMessage = null)
                emit(result.data)
            }
            is JellyfinResult.Failure -> {
                catalogState.value = CatalogState(items = catalogState.value.items, errorMessage = result.message)
                emit(catalogState.value.items)
            }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        authRepository.observeAuthState(),
        catalogFlow
    ) { user, videos ->
        HomeUiState(
            isLoading = false,
            user = user,
            videos = videos,
            recentlyWatched = emptyList(),
            errorMessage = catalogState.value.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun refresh() {
        viewModelScope.launch {
            catalogState.update { it.copy(errorMessage = null) }
            when (val result = jellyfinRepository.refreshLibrary()) {
                is JellyfinResult.Success -> catalogState.update {
                    CatalogState(items = result.data, errorMessage = null)
                }
                is JellyfinResult.Failure -> catalogState.update {
                    it.copy(errorMessage = result.message)
                }
            }
        }
    }

    fun signOut() {
        authRepository.signOut()
    }

    private data class CatalogState(
        val items: List<VideoItem> = emptyList(),
        val errorMessage: String? = null
    )
}