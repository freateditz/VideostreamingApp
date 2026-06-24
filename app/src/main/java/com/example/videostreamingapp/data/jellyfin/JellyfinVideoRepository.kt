package com.example.videostreamingapp.data.jellyfin

import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.VideoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * Jellyfin-backed implementation of [VideoRepository].
 *
 * Jellyfin has no server-pushed stream for arbitrary API keys, so we model
 * the list as a [MutableStateFlow] that is refreshed on demand (initial load,
 * pull-to-refresh, or admin "Sync Jellyfin Library").
 */
class JellyfinVideoRepository(
    private val jellyfinRepository: JellyfinRepository
) : VideoRepository {

    private val state = MutableStateFlow(VideoListState())

    private val backing = state.asStateFlow()

    init {
        // Eagerly populate the cache on first construction so the Home screen
        // has something to show immediately.
        // The view-model also calls refresh() — the cache is shared.
    }

    override fun observeVideos(): Flow<List<VideoItem>> = backing.map { it.items }

    override fun searchVideos(query: String): Flow<List<VideoItem>> {
        // Searches are not streamed; we issue a one-shot request and wrap the
        // result in a Flow so the existing ViewModel contract still works.
        return kotlinx.coroutines.flow.flow {
            val result = jellyfinRepository.searchMovies(query)
            val list = if (result is JellyfinResult.Success) result.data else emptyList()
            emit(list)
        }
    }

    override suspend fun fetchAllVideos(): List<VideoItem> {
        val result = jellyfinRepository.fetchMovies()
        return when (result) {
            is JellyfinResult.Success -> {
                state.value = VideoListState(items = result.data, errorMessage = null)
                result.data
            }
            is JellyfinResult.Failure -> {
                state.value = VideoListState(items = emptyList(), errorMessage = result.message)
                emptyList()
            }
        }
    }

    override suspend fun getVideoById(videoId: String): VideoItem? {
        val cached = state.value.items.firstOrNull { it.id == videoId }
        if (cached != null) return cached
        val result = jellyfinRepository.fetchMovie(videoId)
        return if (result is JellyfinResult.Success) result.data else null
    }

    /** Admin-driven refresh. Returns a human-readable status. */
    suspend fun refresh(): String {
        val result = jellyfinRepository.refreshLibrary()
        return when (result) {
            is JellyfinResult.Success -> {
                state.value = VideoListState(items = result.data, errorMessage = null)
                if (result.data.isEmpty()) "Jellyfin library is empty." else "Synced ${result.data.size} movies."
            }
            is JellyfinResult.Failure -> {
                state.value = VideoListState(items = state.value.items, errorMessage = result.message)
                "Sync failed: ${result.message}"
            }
        }
    }

    private data class VideoListState(
        val items: List<VideoItem> = emptyList(),
        val errorMessage: String? = null
    )
}