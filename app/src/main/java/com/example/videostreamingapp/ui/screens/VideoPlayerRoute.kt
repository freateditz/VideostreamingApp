package com.example.videostreamingapp.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.videostreamingapp.presentation.video.VideoViewModel

@Composable
fun VideoPlayerRoute(videoId: String, onBack: () -> Unit, viewModel: VideoViewModel = hiltViewModel()) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value

    when {
        state.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        state.errorMessage != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text = state.errorMessage ?: "Unknown error") }
        state.video != null -> {
            val v = state.video!!
            VideoPlayerScreen(videoId = v.id, videoUrl = v.streamUrl, onBack = onBack)
        }
        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text = "Unable to load video") }
    }

    // trigger load
    androidx.compose.runtime.LaunchedEffect(videoId) { viewModel.loadVideo(videoId) }
}
