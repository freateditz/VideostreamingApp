package com.example.videostreamingapp.data.repository

import com.example.videostreamingapp.domain.repository.WatchHistoryRepository
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

class FirestoreWatchHistoryRepository(
    private val firestore: FirebaseFirestore
) : WatchHistoryRepository {

    companion object {
        private const val COLLECTION_USERS = "users"
        private const val COLLECTION_WATCH = "watch_history"
        private const val FIELD_VIDEO_ID = "videoId"
        private const val FIELD_POSITION = "positionMs"
        private const val FIELD_UPDATED_AT = "updatedAt"
    }

    override suspend fun saveProgress(userId: String, videoId: String, positionMs: Long) {
        val docRef = firestore.collection(COLLECTION_USERS).document(userId).collection(COLLECTION_WATCH).document(videoId)
        val data = mapOf(
            FIELD_VIDEO_ID to videoId,
            FIELD_POSITION to positionMs,
            FIELD_UPDATED_AT to Date()
        )
        docRef.set(data).await()
    }

    override fun observeRecentForUser(userId: String, limit: Int): Flow<List<String>> = callbackFlow {
        val q = firestore.collection(COLLECTION_USERS).document(userId).collection(COLLECTION_WATCH)
            .orderBy(FIELD_UPDATED_AT, Query.Direction.DESCENDING)
            .limit(limit.toLong())

        val registration = q.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }

            val ids = snapshot?.documents
                ?.mapNotNull { it.getString(FIELD_VIDEO_ID) }
                ?.toList()
                ?: emptyList()

            trySend(ids)
        }

        awaitClose { registration.remove() }
    }
}
