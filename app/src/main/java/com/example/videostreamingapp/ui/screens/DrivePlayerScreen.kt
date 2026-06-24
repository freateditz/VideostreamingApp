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
import com.example.videostreamingapp.presentation.drive.DrivePlayerViewModel

/**
 * DrivePlayerScreen: resolves a Drive file id or URL to a playable URL (no auth),
 * then delegates to the production `VideoPlayerScreen` which implements playback,
 * resume/progress saving, PiP, speed controls and Material3 UI.
 */
@Composable
fun DrivePlayerScreen(
    fileIdOrUrl: String,
    viewModel: DrivePlayerViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val uiState = viewModel.uiState.collectAsStateWithLifecycle().value

    // load playable URL
    androidx.compose.runtime.LaunchedEffect(fileIdOrUrl) { viewModel.loadPlayable(fileIdOrUrl) }

    when {
        uiState.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        uiState.playableUrl != null -> {
            // Use the file id as a stable key for progress saving
            VideoPlayerScreen(videoId = fileIdOrUrl, videoUrl = uiState.playableUrl!!, onBack = onBack)
        }

        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = uiState.errorMessage ?: "Unable to load video")
        }
    }
}
