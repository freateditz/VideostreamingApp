package com.example.videostreamingapp.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class VideoProgressRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private fun progressKey(videoId: String) = longPreferencesKey("progress_$videoId")
    private val speedKey = floatPreferencesKey("playback_speed")

    suspend fun saveProgress(videoId: String, positionMs: Long) {
        dataStore.edit { prefs -> prefs[progressKey(videoId)] = positionMs }
    }

    fun getProgressFlow(videoId: String): Flow<Long> =
        dataStore.data.map { prefs -> prefs[progressKey(videoId)] ?: 0L }

    suspend fun savePlaybackSpeed(speed: Float) {
        dataStore.edit { prefs -> prefs[speedKey] = speed }
    }

    fun getPlaybackSpeedFlow(): Flow<Float> =
        dataStore.data.map { prefs -> prefs[speedKey] ?: 1.0f }
}
