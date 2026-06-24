package com.example.videostreamingapp.data.repository

import android.util.Log
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.AdminRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

private const val TAG = "ADMIN_DEBUG"

/**
 * Admin CRUD operations against the Firestore `videos` collection.
 * Fields written per requirement:
 *   id, title, description, driveFileId, thumbnailUrl, category, durationLabel, createdAt
 */
class FirestoreAdminRepository(
    private val firestore: FirebaseFirestore
) : AdminRepository {

    companion object {
        private const val VIDEO_COLLECTION = "videos"
        private const val FIELD_TITLE = "title"
        private const val FIELD_DESCRIPTION = "description"
        private const val FIELD_THUMBNAIL_URL = "thumbnailUrl"
        private const val FIELD_DRIVE_FILE_ID = "driveFileId"
        private const val FIELD_CATEGORY = "category"
        private const val FIELD_DURATION_LABEL = "durationLabel"
        private const val FIELD_CREATED_AT = "createdAt"
        private const val FIELD_CREATED_BY = "createdBy"
    }

    override suspend fun addVideo(video: VideoItem): String {
        Log.d(TAG, "Repository addVideo entered: id=${video.id} title='${video.title}' driveFileId='${video.driveFileId}'")
        val data = mapOf(
            FIELD_TITLE to video.title,
            FIELD_DESCRIPTION to video.description,
            FIELD_THUMBNAIL_URL to video.thumbnailUrl,
            FIELD_DRIVE_FILE_ID to video.driveFileId,
            FIELD_CATEGORY to video.category,
            FIELD_DURATION_LABEL to video.durationLabel,
            FIELD_CREATED_AT to FieldValue.serverTimestamp(),
            FIELD_CREATED_BY to null
        )
        Log.d(TAG, "Firestore write started: collection=videos doc=<auto>")
        try {
            val docRef = firestore.collection(VIDEO_COLLECTION).document()
            docRef.set(data).await()
            Log.d(TAG, "Firestore write success: newId=${docRef.id}")
            return docRef.id
        } catch (t: Throwable) {
            Log.e(TAG, "Firestore write failed", t)
            throw t
        }
    }

    override suspend fun updateVideo(videoId: String, fields: Map<String, Any?>) {
        firestore.collection(VIDEO_COLLECTION).document(videoId).update(fields).await()
    }

    override suspend fun deleteVideo(videoId: String) {
        firestore.collection(VIDEO_COLLECTION).document(videoId).delete().await()
    }

    override suspend fun fetchAll(): List<VideoItem> {
        val snapshot = firestore.collection(VIDEO_COLLECTION).get().await()
        return snapshot.documents.mapNotNull { it.toVideoItem() }
    }

    override fun fetchAllFlow(): Flow<List<VideoItem>> = callbackFlow {
        val registration = firestore.collection(VIDEO_COLLECTION)
            .orderBy(FIELD_CREATED_AT, Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { it.toVideoItem() } ?: emptyList()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toVideoItem(): VideoItem? {
        val title = getString(FIELD_TITLE) ?: return null
        return VideoItem(
            id = id,
            title = title,
            description = getString(FIELD_DESCRIPTION) ?: "",
            thumbnailUrl = getString(FIELD_THUMBNAIL_URL) ?: "",
            driveFileId = getString(FIELD_DRIVE_FILE_ID) ?: "",
            category = getString(FIELD_CATEGORY) ?: "",
            durationLabel = getString(FIELD_DURATION_LABEL) ?: "",
            createdAt = readCreatedAt()
        )
    }

    /**
     * Safely read a `createdAt` field that may be stored as any of:
     *  - [Timestamp] (FieldValue.serverTimestamp() result)
     *  - [Long]      (manually-written value)
     *  - [Number]    (Int, Double, … coerced to millis)
     *  - `null`      (field missing)
     * Never throws.
     */
    private fun com.google.firebase.firestore.DocumentSnapshot.readCreatedAt(): Long {
        return when (val value = get(FIELD_CREATED_AT)) {
            null -> 0L
            is Timestamp -> value.toDate().time
            is Long -> value
            is Number -> value.toLong()
            else -> 0L
        }
    }
}