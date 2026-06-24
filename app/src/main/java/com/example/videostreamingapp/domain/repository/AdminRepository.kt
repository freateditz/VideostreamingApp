package com.example.videostreamingapp.domain.repository

import com.example.videostreamingapp.domain.model.VideoItem
import kotlinx.coroutines.flow.Flow

interface AdminRepository {
    suspend fun addVideo(video: VideoItem): String
    suspend fun updateVideo(videoId: String, fields: Map<String, Any?>)
    suspend fun deleteVideo(videoId: String)
    suspend fun fetchAll(): List<VideoItem>

    /**
     * Live list of all videos, refreshed on every Firestore write.
     */
    fun fetchAllFlow(): Flow<List<VideoItem>>
}