package com.example.videostreamingapp.data.repository

import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.VideoRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Reads videos strictly from Firestore. There are no hardcoded fallbacks.
 * If Firestore is unavailable, flows simply emit an empty list — the UI is
 * responsible for showing the empty state.
 */
class FirestoreVideoRepository(
    private val firebaseFirestore: FirebaseFirestore
) : VideoRepository {

    override fun observeVideos(): Flow<List<VideoItem>> = callbackFlow {
        val registration = firebaseFirestore.collection(VIDEO_COLLECTION)
            .orderBy(FIELD_CREATED_AT, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                val videos = snapshot?.documents
                    ?.mapNotNull { it.toVideoItem() }
                    ?: emptyList()

                trySend(videos)
            }

        awaitClose { registration.remove() }
    }

    override fun searchVideos(query: String): Flow<List<VideoItem>> = callbackFlow {
        val registration = firebaseFirestore.collection(VIDEO_COLLECTION)
            .orderBy(FIELD_TITLE)
            .startAt(query)
            .endAt(query + "\uf8ff")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                val videos = snapshot?.documents
                    ?.mapNotNull { it.toVideoItem() }
                    ?: emptyList()

                trySend(videos)
            }

        awaitClose { registration.remove() }
    }

    override suspend fun fetchAllVideos(): List<VideoItem> {
        val snapshot = firebaseFirestore.collection(VIDEO_COLLECTION)
            .orderBy(FIELD_CREATED_AT, Query.Direction.DESCENDING)
            .get()
            .await()
        return snapshot.documents.mapNotNull { it.toVideoItem() }
    }

    override suspend fun getVideoById(videoId: String): VideoItem? {
        val document = firebaseFirestore.collection(VIDEO_COLLECTION)
            .document(videoId)
            .get()
            .await()
        return document.toVideoItem()
    }

    private fun DocumentSnapshot.toVideoItem(): VideoItem? {
        val title = getString(FIELD_TITLE) ?: return null
        val description = getString(FIELD_DESCRIPTION) ?: ""
        val thumbnailUrl = getString(FIELD_THUMBNAIL_URL) ?: ""
        val driveFileId = getString(FIELD_DRIVE_FILE_ID) ?: ""
        val category = getString(FIELD_CATEGORY) ?: "Featured"
        val durationLabel = getString(FIELD_DURATION_LABEL) ?: ""
        val createdAt = readCreatedAt()
        return VideoItem(
            id = id,
            title = title,
            description = description,
            thumbnailUrl = thumbnailUrl,
            driveFileId = driveFileId,
            category = category,
            durationLabel = durationLabel,
            createdAt = createdAt
        )
    }

    /**
     * Safely read a `createdAt` field that may be stored as any of:
     *  - [Timestamp] (the result of FieldValue.serverTimestamp())
     *  - [Long]      (legacy or manually-written value)
     *  - [Number]    (Int, Double, … coerced to millis)
     *  - `null`      (field missing)
     * Never throws.
     */
    private fun DocumentSnapshot.readCreatedAt(): Long {
        return when (val value = get(FIELD_CREATED_AT)) {
            null -> 0L
            is Timestamp -> value.toDate().time
            is Long -> value
            is Number -> value.toLong()
            else -> 0L
        }
    }

    private companion object {
        const val VIDEO_COLLECTION = "videos"
        const val FIELD_TITLE = "title"
        const val FIELD_DESCRIPTION = "description"
        const val FIELD_THUMBNAIL_URL = "thumbnailUrl"
        const val FIELD_DRIVE_FILE_ID = "driveFileId"
        const val FIELD_CATEGORY = "category"
        const val FIELD_DURATION_LABEL = "durationLabel"
        const val FIELD_CREATED_AT = "createdAt"
    }
}