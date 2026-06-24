package com.example.videostreamingapp.domain.repository

import com.example.videostreamingapp.domain.model.VideoItem
import kotlinx.coroutines.flow.Flow

interface VideoRepository {
    fun observeVideos(): Flow<List<VideoItem>>
    suspend fun getVideoById(videoId: String): VideoItem?
    fun searchVideos(query: String): Flow<List<VideoItem>>
    suspend fun fetchAllVideos(): List<VideoItem>
}
