package com.example.videostreamingapp.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.presentation.player.BitratePreset
import com.example.videostreamingapp.presentation.player.FitMode
import com.example.videostreamingapp.presentation.player.PlayerUiState
import com.example.videostreamingapp.presentation.player.SpeedPreset
import com.example.videostreamingapp.ui.components.MetaChip
import com.example.videostreamingapp.ui.components.PosterCard
import com.example.videostreamingapp.ui.components.RatingChip
import com.example.videostreamingapp.ui.theme.OnSurfaceMid
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val TAG = "JELLYFIN_PLAYER_UI"
private const val AUTO_HIDE_MS = 5_000L
private const val NEXT_EPISODE_THRESHOLD = 0.9f
private const val NEXT_EPISODE_COUNTDOWN_MS = 5_000L

/** Returns `true` while the user is actively dragging brightness/volume. */
private const val BRIGHTNESS_BADGE_MS = 1_200L
private const val VOLUME_BADGE_MS = 1_200L

/**
 * Premium streaming player built on Media3 / ExoPlayer.
 *
 * Features:
 *  - Single-tap toggle, double-tap to seek ±10 s on left/right halves.
 *  - Vertical drag on left half adjusts window brightness.
 *  - Vertical drag on right half adjusts media stream volume.
 *  - Lock button that suppresses gestures until unlocked.
 *  - Auto-hide chrome after 5 s of inactivity (alpha-animated, never removed).
 *  - True immersive landscape (status + nav bars hidden with transient swipe reveal).
 *  - Fit modes (Fit / Fill / Zoom / Stretch) drive PlayerView.resizeMode.
 *  - Settings menu: playback speed (6 presets), quality (Auto / Original / 1080p / 720p / 480p), fit mode.
 *  - Resume from saved position, save every ~5 s (DataStore) and ~30 s (Firestore).
 *  - 90 % Next Episode overlay for Series items.
 *  - Related videos below the player in portrait.
 */
@Composable
fun PlayerScreen(
    uiState: PlayerUiState,
    onBack: () -> Unit,
    onRelatedClick: (VideoItem) -> Unit = {},
    onSwitchToCompatibleStream: () -> Unit = {},
    onPersistProgress: (itemId: String, positionMs: Long) -> Unit = { _, _ -> },
    onFlushProgress: (itemId: String, positionMs: Long) -> Unit = { _, _ -> },
    onSpeedChange: (Float) -> Unit = {},
    onQualityChange: (BitratePreset) -> Unit = {},
    onFitModeChange: (FitMode) -> Unit = {},
    onLockChange: (Boolean) -> Unit = {}
) {
    val configuration = LocalConfiguration.current
    val isFullscreen = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val context = LocalContext.current
    val activity = context as Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(isFullscreen) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isFullscreen) {
            // Hide both status and navigation bars; transient swipe from the
            // top or bottom edge will reveal them temporarily.
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = true
            controller.isAppearanceLightNavigationBars = true
        }
        onDispose { /* nothing to undo */ }
    }

    when {
        uiState.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        uiState.video != null -> PlayerContent(
            uiState = uiState,
            isFullscreen = isFullscreen,
            onEnterFullscreen = {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            },
            onExitFullscreen = {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            },
            onBack = onBack,
            onRelatedClick = onRelatedClick,
            onSwitchToCompatibleStream = onSwitchToCompatibleStream,
            onPersistProgress = onPersistProgress,
            onFlushProgress = onFlushProgress,
            onSpeedChange = onSpeedChange,
            onQualityChange = onQualityChange,
            onFitModeChange = onFitModeChange,
            onLockChange = onLockChange,
            lifecycleOwner = lifecycleOwner,
            modifier = Modifier.fillMaxSize()
        )
        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = uiState.errorMessage ?: "Video not available.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
private fun PlayerContent(
    uiState: PlayerUiState,
    isFullscreen: Boolean,
    onEnterFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    onBack: () -> Unit,
    onRelatedClick: (VideoItem) -> Unit,
    onSwitchToCompatibleStream: () -> Unit,
    onPersistProgress: (itemId: String, positionMs: Long) -> Unit,
    onFlushProgress: (itemId: String, positionMs: Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onQualityChange: (BitratePreset) -> Unit,
    onFitModeChange: (FitMode) -> Unit,
    onLockChange: (Boolean) -> Unit,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    modifier: Modifier = Modifier
) {
    val video = uiState.video ?: return
    val context = LocalContext.current
    val activity = context as Activity
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val currentVolumeProvider: () -> Int = { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }
    val streamUrl = video.streamUrl

    var forceTranscode by remember { mutableStateOf(false) }
    val effectiveUrl = remember(streamUrl, forceTranscode) {
        if (forceTranscode) {
            streamUrl
                .replace("/stream?", "/master.m3u8?")
                .let { url ->
                    if ("MediaSourceId=" in url) url
                    else url + "&MediaSourceId=${video.jellyfinItemId.ifBlank { video.id }}"
                }
        } else streamUrl
    }

    val player = remember(effectiveUrl) {
        val renderersFactory = DefaultRenderersFactory(context).apply {
            setEnableDecoderFallback(true)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(effectiveUrl))
                playWhenReady = true
                prepare()
            }
    }

    LaunchedEffect(uiState.speedPreset.speed) {
        if (player.playbackParameters.speed != uiState.speedPreset.speed) {
            player.playbackParameters = PlaybackParameters(uiState.speedPreset.speed)
            Log.i(TAG, "applied playbackParameters.speed=${uiState.speedPreset.speed}")
        }
    }

    var seekOnReadyApplied by remember(effectiveUrl) { mutableStateOf(false) }
    val initialPositionMs = uiState.initialPositionMs
    LaunchedEffect(player, effectiveUrl, initialPositionMs) {
        if (seekOnReadyApplied) return@LaunchedEffect
        if (initialPositionMs <= 0L) { seekOnReadyApplied = true; return@LaunchedEffect }
        while (player.playbackState != Player.STATE_READY && isActive) {
            delay(150)
        }
        if (isActive) {
            player.seekTo(initialPositionMs)
            seekOnReadyApplied = true
            Log.i(TAG, "resumed at ${initialPositionMs}ms for item='${video.title}'")
        }
    }

    var playbackError by remember { mutableStateOf<String?>(null) }
    var isBuffering by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }

    // ---- Auto-hide controls state ----
    var controlsVisible by remember(effectiveUrl) { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "controlsAlpha"
    )

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    JellyfinRepository.LOG_TAG_PLAYER,
                    "onPlayerError code=${error.errorCode} ${error.errorCodeName} msg=${error.message}",
                    error
                )
                playbackError = friendlyErrorMessage(error)
                controlsVisible = true
                lastInteractionMs = System.currentTimeMillis()
            }

            override fun onTracksChanged(tracks: Tracks) {
                val selectedVideo = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
                    ?.let { grp -> grp.mediaTrackGroup.getFormat(0) }
                val selectedAudio = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
                    ?.let { grp -> grp.mediaTrackGroup.getFormat(0) }
                Log.i(
                    JellyfinRepository.LOG_TAG_PLAYER,
                    "onTracksChanged: video codec=${selectedVideo?.codecs} " +
                        "size=${selectedVideo?.width}x${selectedVideo?.height} " +
                        "audio codec=${selectedAudio?.codecs} " +
                        "channels=${selectedAudio?.channelCount}"
                )
            }
        }
        player.addListener(listener)
        onDispose {
            try { onFlushProgress(video.id, positionMs) } catch (_: Throwable) {}
            // Restore system-controlled brightness if we forced it.
            val attrs = activity.window.attributes
            if (attrs.screenBrightness >= 0f) {
                val restore = WindowManager.LayoutParams().apply {
                    copyFrom(attrs)
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                activity.window.attributes = restore
            }
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(controlsVisible, lastInteractionMs) {
        if (!controlsVisible) return@LaunchedEffect
        while (isActive && System.currentTimeMillis() - lastInteractionMs < AUTO_HIDE_MS) {
            delay(250)
        }
        if (isActive) controlsVisible = false
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> player.playWhenReady = false
                Lifecycle.Event.ON_RESUME -> player.playWhenReady = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(player) {
        while (isActive) {
            val pos = player.currentPosition
            val dur = if (player.duration <= 0) 0L else player.duration
            positionMs = pos
            durationMs = dur
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            isPlaying = player.isPlaying
            onPersistProgress(video.id, pos)
            delay(500)
        }
    }

    LaunchedEffect(effectiveUrl) { playbackError = null }

    // ---- Next-episode state ----
    val nextEpisode = uiState.nextEpisode
    var nextEpisodeShown by remember(effectiveUrl) { mutableStateOf(false) }
    var nextEpisodeDeadlineMs by remember { mutableStateOf(0L) }
    val showNextEpisode = nextEpisode != null &&
        durationMs > 0 &&
        positionMs / durationMs.toFloat() >= NEXT_EPISODE_THRESHOLD
    LaunchedEffect(showNextEpisode, nextEpisode?.id) {
        if (showNextEpisode && !nextEpisodeShown && nextEpisode != null) {
            nextEpisodeShown = true
            nextEpisodeDeadlineMs = System.currentTimeMillis() + NEXT_EPISODE_COUNTDOWN_MS
            controlsVisible = true
            Log.i(TAG, "nextEpisode prompt shown for '${nextEpisode.title}'")
        }
    }
    LaunchedEffect(nextEpisodeShown) {
        if (!nextEpisodeShown) return@LaunchedEffect
        while (isActive && System.currentTimeMillis() < nextEpisodeDeadlineMs) {
            delay(250)
        }
        if (nextEpisodeShown && isActive && nextEpisode != null) {
            Log.i(TAG, "auto-advancing to nextEpisode '${nextEpisode.title}'")
            onRelatedClick(nextEpisode)
            nextEpisodeShown = false
        }
    }

    // ---- Brightness + volume gesture state ----
    var brightness by remember { mutableFloatStateOf(-1f) }
    var brightnessBadgeShownUntilMs by remember { mutableStateOf(0L) }
    var volume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var volumeBadgeShownUntilMs by remember { mutableStateOf(0L) }

    val currentBrightness: () -> Float = {
        val attrs = activity.window.attributes
        if (attrs.screenBrightness >= 0f) attrs.screenBrightness else 0.5f
    }
    val setBrightness: (Float) -> Unit = { v ->
        val clamped = v.coerceIn(0.01f, 1f)
        brightness = clamped
        brightnessBadgeShownUntilMs = System.currentTimeMillis() + BRIGHTNESS_BADGE_MS
        val attrs = activity.window.attributes
        activity.window.attributes = WindowManager.LayoutParams().apply {
            copyFrom(attrs)
            screenBrightness = clamped
        }
    }
    val setVolume: (Int) -> Unit = { v ->
        val clamped = v.coerceIn(0, maxVolume)
        volume = clamped
        volumeBadgeShownUntilMs = System.currentTimeMillis() + VOLUME_BADGE_MS
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
    }

    val onUserInteraction: () -> Unit = {
        controlsVisible = true
        lastInteractionMs = System.currentTimeMillis()
    }

    val togglePlay: () -> Unit = {
        if (player.isPlaying) player.pause() else player.play()
        onUserInteraction()
    }
    val seekBy: (Long) -> Unit = { delta ->
        val target = (player.currentPosition + delta).coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        onUserInteraction()
    }
    val onSeek: (Long) -> Unit = { ms ->
        player.seekTo(ms.coerceIn(0L, durationMs))
        onUserInteraction()
    }

    // When the screen enters locked state, hide the chrome immediately.
    LaunchedEffect(uiState.controlsLocked) {
        if (uiState.controlsLocked) {
            controlsVisible = false
            // Clear any leftover badges.
            brightnessBadgeShownUntilMs = 0L
            volumeBadgeShownUntilMs = 0L
        } else {
            controlsVisible = true
            lastInteractionMs = System.currentTimeMillis()
        }
    }

    if (isFullscreen) {
        FullscreenPlayerSurface(
            player = player,
            video = video,
            uiState = uiState,
            fitMode = uiState.fitMode,
            controlsAlpha = controlsAlpha,
            brightness = brightness,
            volume = volume,
            maxVolume = maxVolume,
            brightnessBadgeShownUntilMs = brightnessBadgeShownUntilMs,
            volumeBadgeShownUntilMs = volumeBadgeShownUntilMs,
            currentBrightnessProvider = currentBrightness,
            currentVolumeProvider = currentVolumeProvider,
            setBrightness = setBrightness,
            setVolume = setVolume,
            controlsLocked = uiState.controlsLocked,
            onToggleControls = {
                if (!uiState.controlsLocked) {
                    controlsVisible = !controlsVisible
                    lastInteractionMs = System.currentTimeMillis()
                }
            },
            onUserInteraction = onUserInteraction,
            onBack = onBack,
            onEnterFullscreen = onEnterFullscreen,
            onExitFullscreen = onExitFullscreen,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            playbackError = playbackError,
            positionMs = positionMs,
            durationMs = durationMs,
            onTogglePlay = togglePlay,
            onSeekBy = seekBy,
            onSeek = onSeek,
            onSwitchToCompatibleStream = {
                forceTranscode = true
                onUserInteraction()
                onSwitchToCompatibleStream()
            },
            nextEpisode = nextEpisode,
            nextEpisodeShown = nextEpisodeShown,
            nextEpisodeDeadlineMs = nextEpisodeDeadlineMs,
            onPlayNextEpisode = {
                nextEpisode?.let(onRelatedClick)
                nextEpisodeShown = false
                onUserInteraction()
            },
            onCancelNextEpisode = {
                nextEpisodeShown = false
                onUserInteraction()
            },
            onSpeedChange = { speed ->
                player.playbackParameters = PlaybackParameters(speed)
                onSpeedChange(speed)
                onUserInteraction()
            },
            onQualityChange = { preset ->
                onQualityChange(preset)
                onUserInteraction()
            },
            onFitModeChange = { mode ->
                onFitModeChange(mode)
                onUserInteraction()
            },
            onLockToggle = {
                val next = !uiState.controlsLocked
                onLockChange(next)
            },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        val configuration = LocalConfiguration.current
        val playerHeight = (configuration.screenHeightDp * 0.38f).dp
        Column(
            modifier = modifier
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(playerHeight)
            ) {
                PlayerControlsBox(
                    player = player,
                    video = video,
                    uiState = uiState,
                    fitMode = uiState.fitMode,
                    controlsAlpha = controlsAlpha,
                    brightness = brightness,
                    volume = volume,
                    maxVolume = maxVolume,
                    brightnessBadgeShownUntilMs = brightnessBadgeShownUntilMs,
                    volumeBadgeShownUntilMs = volumeBadgeShownUntilMs,
                    currentBrightnessProvider = currentBrightness,
                    setBrightness = setBrightness,
                    setVolume = setVolume,
                    controlsLocked = uiState.controlsLocked,
                    onToggleControls = {
                        if (!uiState.controlsLocked) {
                            controlsVisible = !controlsVisible
                            lastInteractionMs = System.currentTimeMillis()
                        }
                    },
                    onUserInteraction = onUserInteraction,
                    onBack = onBack,
                    onEnterFullscreen = onEnterFullscreen,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    playbackError = playbackError,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onTogglePlay = togglePlay,
                    onSeekBy = seekBy,
                    onSeek = onSeek,
                    onSwitchToCompatibleStream = {
                        forceTranscode = true
                        onUserInteraction()
                        onSwitchToCompatibleStream()
                    },
                    nextEpisode = nextEpisode,
                    nextEpisodeShown = nextEpisodeShown,
                    nextEpisodeDeadlineMs = nextEpisodeDeadlineMs,
                    onPlayNextEpisode = {
                        nextEpisode?.let(onRelatedClick)
                        nextEpisodeShown = false
                        onUserInteraction()
                    },
                    onCancelNextEpisode = {
                        nextEpisodeShown = false
                        onUserInteraction()
                    },
                    onSpeedChange = { speed ->
                        player.playbackParameters = PlaybackParameters(speed)
                        onSpeedChange(speed)
                        onUserInteraction()
                    },
                    onQualityChange = { preset ->
                        onQualityChange(preset)
                        onUserInteraction()
                    },
                    onFitModeChange = { mode ->
                        onFitModeChange(mode)
                        onUserInteraction()
                    },
                    onLockToggle = {
                        val next = !uiState.controlsLocked
                        onLockChange(next)
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                VideoDetailSection(
                    video = video,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )

                if (uiState.related.isNotEmpty()) {
                    Text(
                        text = "Related",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 8.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(uiState.related, key = { it.id }) { item ->
                            PosterCard(item = item, onClick = { onRelatedClick(item) })
                        }
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Surface + controls
// ---------------------------------------------------------------------------

@Composable
private fun PlayerSurface(
    player: ExoPlayer,
    fitMode: FitMode,
    modifier: Modifier = Modifier
) {
    val resizeMode = when (fitMode) {
        FitMode.FIT, FitMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        FitMode.FILL, FitMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }
    val scale = if (fitMode == FitMode.ZOOM) 1.10f else 1.0f
    AndroidView(
        modifier = modifier.scale(scale),
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                this.player = player
                useController = false
                this.resizeMode = resizeMode
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                useArtwork = false
                defaultArtwork = null
                keepScreenOn = true
            }
        },
        update = { view ->
            view.player = player
            view.resizeMode = resizeMode
        }
    )
}

/**
 * Surface-wide gesture handler.
 *  - Single tap toggles controls (caller handles chrome visibility).
 *  - Double-tap seeks ±10 s based on which half of the screen was tapped.
 *  - Vertical drag on the LEFT half adjusts screen brightness via the window attribute.
 *  - Vertical drag on the RIGHT half adjusts media stream volume via AudioManager.
 *
 * All gestures are no-ops when [locked] is true.
 */
@Composable
private fun Modifier.playerGestures(
    locked: Boolean,
    onSingleTap: () -> Unit,
    onDoubleTap: (deltaMs: Long) -> Unit,
    setBrightness: (Float) -> Unit,
    setVolume: (Int) -> Unit,
    currentBrightness: () -> Float,
    currentVolume: () -> Int,
    maxVolume: Int
): Modifier {
    if (locked) return this
    return this
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { onSingleTap() },
                onDoubleTap = { offset: androidx.compose.ui.geometry.Offset ->
                    val delta = if (offset.x < size.width / 2f) -10_000L else 10_000L
                    onDoubleTap(delta)
                }
            )
        }
        .pointerInput(Unit) {
            var draggingLeft = true
            detectVerticalDragGestures(
                onDragStart = { startOffset: androidx.compose.ui.geometry.Offset ->
                    draggingLeft = startOffset.x < size.width / 2f
                },
                onDragEnd = { },
                onDragCancel = { },
                onVerticalDrag = { _: androidx.compose.ui.input.pointer.PointerInputChange, dragAmount: Float ->
                    val fraction = -dragAmount / size.height.toFloat()
                    if (draggingLeft) {
                        setBrightness(currentBrightness() + fraction)
                    } else {
                        // Full screen height ≈ 30% of max volume.
                        val delta = (fraction * maxVolume * 0.30f).toInt()
                        val current = currentVolume()
                        val targetVol = (current + delta).coerceIn(0, maxVolume)
                        setVolume(targetVol)
                    }
                }
            )
        }
}

@Composable
private fun PlayerControlsBox(
    player: ExoPlayer,
    video: VideoItem,
    uiState: PlayerUiState,
    fitMode: FitMode,
    controlsAlpha: Float,
    brightness: Float,
    volume: Int,
    maxVolume: Int,
    brightnessBadgeShownUntilMs: Long,
    volumeBadgeShownUntilMs: Long,
    currentBrightnessProvider: () -> Float,
    setBrightness: (Float) -> Unit,
    setVolume: (Int) -> Unit,
    controlsLocked: Boolean,
    onToggleControls: () -> Unit,
    onUserInteraction: () -> Unit,
    onBack: () -> Unit,
    onEnterFullscreen: () -> Unit,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackError: String?,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSwitchToCompatibleStream: () -> Unit,
    nextEpisode: VideoItem?,
    nextEpisodeShown: Boolean,
    nextEpisodeDeadlineMs: Long,
    onPlayNextEpisode: () -> Unit,
    onCancelNextEpisode: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onQualityChange: (BitratePreset) -> Unit,
    onFitModeChange: (FitMode) -> Unit,
    onLockToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val currentVolumeProvider: () -> Int = { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }
    Box(
        modifier = modifier
            .background(Color.Black)
            .playerGestures(
                locked = controlsLocked,
                onSingleTap = onToggleControls,
                onDoubleTap = { delta -> onSeekBy(delta); onUserInteraction() },
                setBrightness = setBrightness,
                setVolume = { v -> setVolume(v) },
                currentBrightness = currentBrightnessProvider,
                currentVolume = currentVolumeProvider,
                maxVolume = maxVolume
            )
    ) {
        PlayerSurface(player = player, fitMode = fitMode, modifier = Modifier.fillMaxSize())
        if (isBuffering) {
            Box(modifier = Modifier.align(Alignment.Center)) {
                CircularProgressIndicator(color = Color.White)
            }
        }
        playbackError?.let { err -> PlaybackErrorOverlay(err, onSwitchToCompatibleStream) }
        if (nextEpisode != null && nextEpisodeShown) {
            NextEpisodeOverlay(
                episode = nextEpisode,
                deadlineMs = nextEpisodeDeadlineMs,
                onPlayNow = onPlayNextEpisode,
                onCancel = onCancelNextEpisode,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        BrightnessVolumeBadges(
            brightness = brightness,
            volume = volume,
            maxVolume = maxVolume,
            brightnessBadgeShownUntilMs = brightnessBadgeShownUntilMs,
            volumeBadgeShownUntilMs = volumeBadgeShownUntilMs,
            modifier = Modifier.align(Alignment.Center)
        )
        if (controlsLocked) {
            // When locked, render only the lock pill (centered).
            LockUnlockPill(
                locked = true,
                onUnlock = onLockToggle,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            ControlsOverlay(
                player = player,
                video = video,
                uiState = uiState,
                fitMode = fitMode,
                isFullscreen = false,
                controlsAlpha = controlsAlpha,
                onBack = onBack,
                onToggleFullscreen = onEnterFullscreen,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                onTogglePlay = onTogglePlay,
                onSeekBy = onSeekBy,
                onSeek = onSeek,
                onSpeedChange = onSpeedChange,
                onQualityChange = onQualityChange,
                onFitModeChange = onFitModeChange,
                onLockToggle = onLockToggle,
                onUserInteraction = onUserInteraction
            )
        }
    }
}

@Composable
private fun FullscreenPlayerSurface(
    player: ExoPlayer,
    video: VideoItem,
    uiState: PlayerUiState,
    fitMode: FitMode,
    controlsAlpha: Float,
    brightness: Float,
    volume: Int,
    maxVolume: Int,
    brightnessBadgeShownUntilMs: Long,
    volumeBadgeShownUntilMs: Long,
    currentBrightnessProvider: () -> Float,
    currentVolumeProvider: () -> Int,
    setBrightness: (Float) -> Unit,
    setVolume: (Int) -> Unit,
    controlsLocked: Boolean,
    onToggleControls: () -> Unit,
    onUserInteraction: () -> Unit,
    onBack: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackError: String?,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSwitchToCompatibleStream: () -> Unit,
    nextEpisode: VideoItem?,
    nextEpisodeShown: Boolean,
    nextEpisodeDeadlineMs: Long,
    onPlayNextEpisode: () -> Unit,
    onCancelNextEpisode: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onQualityChange: (BitratePreset) -> Unit,
    onFitModeChange: (FitMode) -> Unit,
    onLockToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color.Black)
            .playerGestures(
                locked = controlsLocked,
                onSingleTap = onToggleControls,
                onDoubleTap = { delta -> onSeekBy(delta); onUserInteraction() },
                setBrightness = setBrightness,
                setVolume = { v -> setVolume(v) },
                currentBrightness = currentBrightnessProvider,
                currentVolume = currentVolumeProvider,
                maxVolume = maxVolume
            )
    ) {
        PlayerSurface(player = player, fitMode = fitMode, modifier = Modifier.fillMaxSize())
        if (isBuffering) {
            Box(modifier = Modifier.align(Alignment.Center)) {
                CircularProgressIndicator(color = Color.White)
            }
        }
        playbackError?.let { err -> PlaybackErrorOverlay(err, onSwitchToCompatibleStream) }
        if (nextEpisode != null && nextEpisodeShown) {
            NextEpisodeOverlay(
                episode = nextEpisode,
                deadlineMs = nextEpisodeDeadlineMs,
                onPlayNow = onPlayNextEpisode,
                onCancel = onCancelNextEpisode,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        BrightnessVolumeBadges(
            brightness = brightness,
            volume = volume,
            maxVolume = maxVolume,
            brightnessBadgeShownUntilMs = brightnessBadgeShownUntilMs,
            volumeBadgeShownUntilMs = volumeBadgeShownUntilMs,
            modifier = Modifier.align(Alignment.Center)
        )
        if (controlsLocked) {
            LockUnlockPill(
                locked = true,
                onUnlock = onLockToggle,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            ControlsOverlay(
                player = player,
                video = video,
                uiState = uiState,
                fitMode = fitMode,
                isFullscreen = true,
                controlsAlpha = controlsAlpha,
                onBack = onBack,
                onToggleFullscreen = onExitFullscreen,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                onTogglePlay = onTogglePlay,
                onSeekBy = onSeekBy,
                onSeek = onSeek,
                onSpeedChange = onSpeedChange,
                onQualityChange = onQualityChange,
                onFitModeChange = onFitModeChange,
                onLockToggle = onLockToggle,
                onUserInteraction = onUserInteraction
            )
        }
    }
}

@Composable
private fun LockUnlockPill(
    locked: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(50),
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onUnlock
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (locked) "Tap to unlock" else "Tap to lock",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun BrightnessVolumeBadges(
    brightness: Float,
    volume: Int,
    maxVolume: Int,
    brightnessBadgeShownUntilMs: Long,
    volumeBadgeShownUntilMs: Long,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val showBrightness = brightness > 0f && now < brightnessBadgeShownUntilMs
    val showVolume = now < volumeBadgeShownUntilMs
    if (!showBrightness && !showVolume) return
    Box(
        modifier = modifier
            .padding(horizontal = 24.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (showBrightness) {
                GestureBadge(
                    icon = Icons.Default.Brightness6,
                    label = "Brightness",
                    value = (brightness * 100).toInt().coerceIn(0, 100).toString() + "%",
                    trackFraction = brightness.coerceIn(0f, 1f)
                )
            }
            if (showVolume) {
                GestureBadge(
                    icon = Icons.Default.VolumeUp,
                    label = "Volume",
                    value = "$volume / $maxVolume",
                    trackFraction = if (maxVolume > 0) volume.toFloat() / maxVolume else 0f
                )
            }
        }
    }
}

@Composable
private fun GestureBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    trackFraction: Float
) {
    Surface(
        color = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width((120.dp * trackFraction.coerceIn(0f, 1f)))
                        .background(Color.White)
                )
            }
        }
    }
}

@Composable
private fun ControlsOverlay(
    player: ExoPlayer,
    video: VideoItem,
    uiState: PlayerUiState,
    fitMode: FitMode,
    isFullscreen: Boolean,
    controlsAlpha: Float,
    onBack: () -> Unit,
    onToggleFullscreen: () -> Unit,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onQualityChange: (BitratePreset) -> Unit,
    onFitModeChange: (FitMode) -> Unit,
    onLockToggle: () -> Unit,
    onUserInteraction: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(controlsAlpha)
    ) {
        // Top + bottom gradient dim the surface so chrome reads.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                    )
                )
        )

        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Text(
                text = video.title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            IconButton(onClick = onLockToggle) {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = "Lock controls",
                    tint = Color.White
                )
            }
            var menuOpen by remember { mutableStateOf(false) }
            IconButton(onClick = { menuOpen = true; onUserInteraction() }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White
                )
            }
            SettingsMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false; onUserInteraction() },
                currentSpeed = uiState.speedPreset,
                currentQuality = uiState.bitratePreset,
                currentFit = uiState.fitMode,
                onSpeedSelected = { speed ->
                    onSpeedChange(speed)
                    menuOpen = false
                },
                onQualitySelected = { preset ->
                    onQualityChange(preset)
                    menuOpen = false
                },
                onFitSelected = { mode ->
                    onFitModeChange(mode)
                    menuOpen = false
                }
            )
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                    tint = Color.White
                )
            }
        }

        // Center controls
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            IconButton(onClick = { onSeekBy(-10_000); onUserInteraction() }) {
                Icon(
                    imageVector = Icons.Default.Replay10,
                    contentDescription = "Rewind 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
            Surface(
                color = Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(50)
            ) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
            IconButton(onClick = { onSeekBy(10_000); onUserInteraction() }) {
                Icon(
                    imageVector = Icons.Default.Forward10,
                    contentDescription = "Forward 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // Bottom bar — slider + time + a fit-mode pill (small hint of the current mode)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            val sliderPosition = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f
            Slider(
                value = sliderPosition.coerceIn(0f, 1f),
                onValueChange = { fraction ->
                    val seekMs = (fraction * durationMs).toLong()
                    onSeek(seekMs)
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTime(positionMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AspectRatio,
                        contentDescription = "Fit mode",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = fitMode.label,
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Text(
                    text = formatTime(durationMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun SettingsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    currentSpeed: SpeedPreset,
    currentQuality: BitratePreset,
    currentFit: FitMode,
    onSpeedSelected: (Float) -> Unit,
    onQualitySelected: (BitratePreset) -> Unit,
    onFitSelected: (FitMode) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Text(
            text = "Playback speed",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        SpeedPreset.values().forEach { preset ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = preset.label + if (preset == currentSpeed) "  •" else "",
                        fontWeight = if (preset == currentSpeed) FontWeight.Bold else FontWeight.Normal
                    )
                },
                onClick = { onSpeedSelected(preset.speed) }
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
            text = "Quality",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        BitratePreset.values().forEach { preset ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = preset.label + if (preset == currentQuality) "  •" else "",
                        fontWeight = if (preset == currentQuality) FontWeight.Bold else FontWeight.Normal
                    )
                },
                onClick = { onQualitySelected(preset) }
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
            text = "Fit",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        FitMode.values().forEach { mode ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = mode.label + if (mode == currentFit) "  •" else "",
                        fontWeight = if (mode == currentFit) FontWeight.Bold else FontWeight.Normal
                    )
                },
                onClick = { onFitSelected(mode) }
            )
        }
    }
}

@Composable
private fun PlaybackErrorOverlay(error: String, onSwitchToCompatibleStream: () -> Unit) {
    val codecProblem = error.contains("compatible stream", ignoreCase = true)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Playback error: $error",
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                if (codecProblem) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onSwitchToCompatibleStream) {
                        Text("Switch to compatible stream")
                    }
                }
            }
        }
    }
}

@Composable
private fun NextEpisodeOverlay(
    episode: VideoItem,
    deadlineMs: Long,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val remainingMs = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
    val remainingSec = (remainingMs / 1000L).toInt()
    Surface(
        color = Color.Black.copy(alpha = 0.85f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.padding(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Next Episode",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = episode.title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (episode.category.isNotBlank()) {
                Text(
                    text = episode.category,
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Playing in ${remainingSec}s…",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onPlayNow) { Text("Play now") }
                androidx.compose.material3.OutlinedButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun VideoDetailSection(video: VideoItem, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (video.thumbnailUrl.isNotBlank()) {
                    androidx.compose.foundation.Image(
                        painter = coil.compose.rememberAsyncImagePainter(video.thumbnailUrl),
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                if (video.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = video.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnSurfaceMid,
                        maxLines = 4
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (video.rating > 0.0) {
                        RatingChip(rating = video.rating)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (video.year > 0) {
                        MetaChip(label = video.year.toString())
                        Spacer(Modifier.width(8.dp))
                    }
                    if (video.runtimeMinutes > 0) {
                        MetaChip(label = "${video.runtimeMinutes} min")
                    }
                }
                if (video.genres.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.wrapContentWidth()) {
                        video.genres.take(3).forEach { g ->
                            MetaChip(label = g)
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable { /* playback already active */ }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("My List")
                    }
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
    val hours = minutes / 60
    val mm = minutes % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, mm, seconds)
    else "%d:%02d".format(mm, seconds)
}

private fun friendlyErrorMessage(error: PlaybackException): String {
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            "This device cannot play the original format. Switching to compatible stream…"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Network problem. Check your connection and try again."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            "The server returned an error for this video (${error.message ?: "unknown"})."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "Video file not found on the server."
        else -> error.message ?: "Playback error"
    }
}
