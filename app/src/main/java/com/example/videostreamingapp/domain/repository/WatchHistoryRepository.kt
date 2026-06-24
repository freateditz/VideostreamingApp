package com.example.videostreamingapp.domain.repository

import kotlinx.coroutines.flow.Flow

interface WatchHistoryRepository {
    suspend fun saveProgress(userId: String, videoId: String, positionMs: Long)
    fun observeRecentForUser(userId: String, limit: Int = 10): Flow<List<String>>
}
