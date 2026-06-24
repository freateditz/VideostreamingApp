package com.example.videostreamingapp.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.videostreamingapp.presentation.player.VideoPlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Production-ready video player screen using Media3 (ExoPlayer).
 * Features: fullscreen, auto-rotate, playback speed controls, PiP, resume/save progress, Material3.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    videoId: String,
    videoUrl: String,
    onBack: () -> Unit,
    viewModel: VideoPlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as Activity
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Load saved state (position + speed)
    LaunchedEffect(videoId) { viewModel.loadSavedState(videoId) }

    // ExoPlayer setup
    val player = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUrl))
            playWhenReady = true
            prepare()
        }
    }

    // Apply saved position and speed once the player is ready
    LaunchedEffect(player, uiState.savedPositionMs, uiState.playbackSpeed) {
        if (uiState.savedPositionMs > 0L) player.seekTo(uiState.savedPositionMs)
        if (uiState.playbackSpeed != 1.0f) player.setPlaybackParameters(PlaybackParameters(uiState.playbackSpeed))
    }

    DisposableEffect(player) {
        onDispose {
            // save final position
            try { viewModel.saveProgress(videoId, player.currentPosition) } catch (_: Exception) {}
            player.release()
        }
    }

    var isBuffering by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var playbackError by remember { mutableStateOf<String?>(null) }

    // Add player listener for errors
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.message ?: "Playback error"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Observe player state periodically
    LaunchedEffect(player) {
        while (isActive) {
            position = player.currentPosition
            duration = if (player.duration <= 0) 0L else player.duration
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            isPlaying = player.isPlaying
            // Save progress every 5 seconds
            if (position > 0 && position % 5000L < 300L) {
                viewModel.saveProgress(videoId, position)
            }
            delay(250)
        }
    }

    // Lifecycle observer to save progress on onPause
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                scope.launch { viewModel.saveProgress(videoId, player.currentPosition) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // UI
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                }
            }, modifier = Modifier.fillMaxSize())

            if (isBuffering) Box(modifier = Modifier.align(Alignment.Center)) { CircularProgressIndicator() }

            // Playback error overlay
            if (playbackError != null) {
                Box(modifier = Modifier.align(Alignment.Center)) {
                    Text(text = playbackError ?: "Playback error", color = MaterialTheme.colorScheme.error)
                }
            }

            // Top bar with back, PiP, speed, fullscreen
            Row(modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onBack() }) { Icon(imageVector = Icons.Default.PlayArrow, contentDescription = "Back") }

                Row {
                    IconButton(onClick = {
                        // Enter PiP
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val aspect = Rational(player.videoSize.width.takeIf { it > 0 } ?: 16, player.videoSize.height.takeIf { it > 0 } ?: 9)
                            val params = PictureInPictureParams.Builder().setAspectRatio(aspect).build()
                            activity.enterPictureInPictureMode(params)
                        }
                    }) { Icon(imageVector = Icons.Default.PictureInPictureAlt, contentDescription = "PiP") }

                    IconButton(onClick = { showSpeedMenu = true }) { Icon(imageVector = Icons.Default.MoreVert, contentDescription = "Speed") }
                    DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            DropdownMenuItem(text = { Text("${s}x") }, onClick = {
                                showSpeedMenu = false
                                player.setPlaybackParameters(PlaybackParameters(s))
                                viewModel.savePlaybackSpeed(s)
                            })
                        }
                    }

                    IconButton(onClick = {
                        // Toggle fullscreen (hide system bars) while keeping auto-rotate
                        val window = activity.window
                        val controller = WindowCompat.getInsetsController(window, window.decorView)
                        if (controller.isAppearanceLightStatusBars) {
                            controller.hide(android.view.WindowInsets.Type.systemBars())
                            controller.isAppearanceLightStatusBars = false
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        } else {
                            controller.show(android.view.WindowInsets.Type.systemBars())
                            controller.isAppearanceLightStatusBars = true
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }) { Icon(imageVector = Icons.Default.Fullscreen, contentDescription = "Fullscreen") }
                }
            }

            // Bottom controls: seek + play/pause
            Column(modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                val sliderFraction = if (duration > 0) position.toFloat() / duration.toFloat() else 0f
                Slider(value = sliderFraction, onValueChange = { frac ->
                    val seekMs = (frac * duration).toLong()
                    scope.launch { player.seekTo(seekMs) }
                })

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                        if (isPlaying) Icon(imageVector = Icons.Default.Pause, contentDescription = "Pause")
                        else Icon(imageVector = Icons.Default.PlayArrow, contentDescription = "Play")
                    }
                    Text(text = formatTime(position) + " / " + formatTime(duration), modifier = Modifier.align(Alignment.CenterVertically).padding(start = 8.dp))
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
