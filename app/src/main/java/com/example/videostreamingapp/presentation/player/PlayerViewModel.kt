package com.example.videostreamingapp.presentation.player

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.data.jellyfin.JellyfinRepository
import com.example.videostreamingapp.data.jellyfin.JellyfinResult
import com.example.videostreamingapp.data.local.VideoProgressRepository
import com.example.videostreamingapp.domain.model.VideoItem
import com.example.videostreamingapp.domain.repository.AuthRepository
import com.example.videostreamingapp.domain.repository.WatchHistoryRepository
import com.example.videostreamingapp.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Quality preset exposed in the settings menu. */
enum class BitratePreset(val label: String, val bitrate: Long?) {
    /** Let Jellyfin choose — DirectPlay when supported, otherwise default transcode. */
    AUTO("Auto", null),
    /** Force transcode at the source's original bitrate — no quality reduction. */
    ORIGINAL("Original", null),
    P1080("1080p", 8_000_000L),
    P720("720p", 4_000_000L),
    P480("480p", 2_000_000L);

    companion object {
        fun fromLabel(label: String): BitratePreset =
            values().firstOrNull { it.label == label } ?: AUTO
    }
}

/** Speed preset exposed in the settings menu. */
enum class SpeedPreset(val label: String, val speed: Float) {
    P0_5("0.5x", 0.5f),
    P0_75("0.75x", 0.75f),
    P1("1x", 1.0f),
    P1_25("1.25x", 1.25f),
    P1_5("1.5x", 1.5f),
    P2("2x", 2.0f);

    companion object {
        fun fromSpeed(speed: Float): SpeedPreset =
            values().minByOrNull { kotlin.math.abs(it.speed - speed) } ?: P1
    }
}

/** How the PlayerView should size the video inside its container. */
enum class FitMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
    STRETCH("Stretch");
}

data class PlayerUiState(
    val isLoading: Boolean = true,
    val video: VideoItem? = null,
    val related: List<VideoItem> = emptyList(),
    val errorMessage: String? = null,
    val playbackMethod: String? = null,
    val transcoding: Boolean = false,
    /** Where the player should seek to as soon as the track is ready. */
    val initialPositionMs: Long = 0L,
    val bitratePreset: BitratePreset = BitratePreset.AUTO,
    val speedPreset: SpeedPreset = SpeedPreset.P1,
    val upcomingEpisodes: List<VideoItem> = emptyList(),
    val nextEpisode: VideoItem? = null,
    /** Source container bitrate in bps from the most recent PlaybackInfo — used by ORIGINAL. */
    val sourceBitrate: Long? = null,
    /** Fit mode for the PlayerView. */
    val fitMode: FitMode = FitMode.FIT,
    /** When true the chrome hides and gestures are ignored until unlocked. */
    val controlsLocked: Boolean = false
)

/**
 * Loads a single Jellyfin item, resolves a playable URL, persists playback
 * progress, and exposes the chrome state (speed / bitrate / next-episode).
 *
 * Designed to be re-entrant: `loadVideo(id)` can be called repeatedly when the
 * user taps a Related row or a Next-Episode card, and the same VM survives.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val jellyfinRepository: JellyfinRepository,
    private val progressRepository: VideoProgressRepository,
    private val watchHistoryRepository: WatchHistoryRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val initialArg: String = checkNotNull(savedStateHandle[Screen.Player.ARG_VIDEO_ID])

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    @Volatile private var currentSpeed: Float = 1.0f
    @Volatile private var currentBitrate: BitratePreset = BitratePreset.AUTO

    private var lastDataStoreSaveMs: Long = 0L
    private var lastFirestoreSaveMs: Long = 0L

    init {
        Log.i("PLAYER_DEBUG", "PlayerViewModel init: videoId from SavedStateHandle='$initialArg'")
        Log.d(JellyfinRepository.LOG_TAG_VM, "PlayerViewModel init for id=$initialArg")
        viewModelScope.launch { restoreSpeed() }
        loadVideo(initialArg)
    }

    private suspend fun restoreSpeed() {
        val saved = runCatching { progressRepository.getPlaybackSpeedFlow().first() }
            .getOrDefault(1.0f)
        currentSpeed = saved
        _uiState.update { it.copy(speedPreset = SpeedPreset.fromSpeed(saved)) }
    }

    fun loadVideo(id: String) {
        viewModelScope.launch {
            Log.i("PLAYER_DEBUG", "PlayerViewModel.loadVideo: lookup id='$id'")
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    nextEpisode = null,
                    upcomingEpisodes = emptyList(),
                    sourceBitrate = null
                )
            }
            val video = when (val result = jellyfinRepository.fetchMovie(id)) {
                is JellyfinResult.Success -> result.data
                is JellyfinResult.Failure -> {
                    Log.e("PLAYER_DEBUG", "fetchMovie failure ${result.message}")
                    _uiState.update { it.copy(isLoading = false, video = null, errorMessage = result.message) }
                    return@launch
                }
            }
            if (video == null) {
                Log.w("PLAYER_DEBUG", "fetchMovie null for id='$id'")
                _uiState.update { it.copy(isLoading = false, video = null, errorMessage = "Video not found.") }
                return@launch
            }
            Log.i(
                "PLAYER_DEBUG",
                "PlayerViewModel.loadVideo: got title='${video.title}' id='${video.id}' " +
                    "jellyfinItemId='${video.jellyfinItemId}' type='${video.type}'"
            )
            val resolvedItem = withJellyfinPlayback(video, currentBitrate.bitrate)
            val related = loadRelated(resolvedItem)
            val resumeMs = readSavedProgress(resolvedItem.id)
            val (upcoming, next) = loadUpcomingEpisodes(resolvedItem)

            val isTranscode = resolvedItem.driveFileId.contains("master.m3u8", ignoreCase = true)
            val methodLabel = when {
                resolvedItem.driveFileId.startsWith("http", ignoreCase = true) ->
                    if (isTranscode) "Transcode" else "DirectPlay"
                else -> "Pending"
            }
            Log.d(
                JellyfinRepository.LOG_TAG_VM,
                "PlayerUiState ready: '${resolvedItem.title}' related=${related.size} " +
                    "resumeMs=$resumeMs method=$methodLabel upcoming=${upcoming.size} " +
                    "next='${next?.title}'"
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    video = resolvedItem,
                    related = related,
                    errorMessage = null,
                    playbackMethod = methodLabel,
                    transcoding = isTranscode,
                    initialPositionMs = resumeMs,
                    upcomingEpisodes = upcoming,
                    nextEpisode = next
                )
            }
        }
    }

    /**
     * Asks Jellyfin's PlaybackInfo which method (DirectPlay / DirectStream /
     * Transcode) is appropriate for [item], then resolves a concrete URL and
     * copies the result into [VideoItem.driveFileId]. Returns the new item AND
     * the source bitrate so callers can keep state in sync.
     */
    private suspend fun withJellyfinPlayback(item: VideoItem, videoBitrate: Long?): VideoItem {
        val jellyfinId = item.jellyfinItemId.ifBlank { item.id }
        Log.i("PLAYER_DEBUG", "withJellyfinPlayback: jellyfinItemId='$jellyfinId' videoBitrate=$videoBitrate")
        return when (val r = jellyfinRepository.resolvePlayback(jellyfinId, videoBitrate = videoBitrate)) {
            is JellyfinResult.Success -> {
                val pb = r.data
                Log.i(
                    "PLAYER_DEBUG",
                    "withJellyfinPlayback: method=${pb.method} url=${pb.url} " +
                        "srcVideo=${pb.sourceVideoCodec} srcAudio=${pb.sourceAudioCodec} -> " +
                        "tgtVideo=${pb.targetVideoCodec} tgtAudio=${pb.targetAudioCodec} " +
                        "srcBitrate=${pb.bitrate}"
                )
                _uiState.update { it.copy(sourceBitrate = pb.bitrate) }
                item.copy(driveFileId = pb.url)
            }
            is JellyfinResult.Failure -> {
                Log.e("PLAYER_DEBUG", "resolvePlayback failed: ${r.message} — falling back to direct stream URL")
                item.copy(driveFileId = jellyfinRepository.buildStreamUrl(jellyfinId))
            }
        }
    }

    private suspend fun loadRelated(current: VideoItem): List<VideoItem> {
        val all = when (val r = jellyfinRepository.fetchMovies()) {
            is JellyfinResult.Success -> r.data
            is JellyfinResult.Failure -> emptyList()
        }
        return all.filter { it.id != current.id }.take(12)
    }

    /**
     * Loads episodes for a Series item. Returns a (list, next) pair where
     * [next] is the first episode in season/episode order (used as the
     * "Next Episode" suggestion at the 90 % mark).
     */
    private suspend fun loadUpcomingEpisodes(current: VideoItem): Pair<List<VideoItem>, VideoItem?> {
        if (!current.type.equals("Series", ignoreCase = true)) {
            return emptyList<VideoItem>() to null
        }
        return when (val r = jellyfinRepository.fetchEpisodesForSeries(current.jellyfinItemId.ifBlank { current.id })) {
            is JellyfinResult.Success -> r.data to r.data.firstOrNull()
            is JellyfinResult.Failure -> emptyList<VideoItem>() to null
        }
    }

    private suspend fun readSavedProgress(itemId: String): Long {
        return runCatching { progressRepository.getProgressFlow(itemId).first() }
            .getOrDefault(0L)
            .also { Log.d("PLAYER_DEBUG", "readSavedProgress itemId='$itemId' -> ${it}ms") }
    }

    // ---------- Player-side commands ----------

    /**
     * Called from the position poll. Throttles DataStore to ~5 s and Firestore
     * to ~30 s. Final flush is handled by [flushProgress] on dispose.
     */
    fun saveProgressTick(itemId: String, positionMs: Long) {
        if (positionMs <= 0L) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (now - lastDataStoreSaveMs >= 5_000L) {
                lastDataStoreSaveMs = now
                runCatching { progressRepository.saveProgress(itemId, positionMs) }
            }
            if (now - lastFirestoreSaveMs >= 30_000L) {
                lastFirestoreSaveMs = now
                val userId = runCatching { authRepository.observeAuthState().first()?.id }.getOrNull()
                if (!userId.isNullOrBlank()) {
                    runCatching { watchHistoryRepository.saveProgress(userId, itemId, positionMs) }
                }
            }
        }
    }

    /** Best-effort synchronous-ish final write so the very last position isn't lost. */
    fun flushProgress(itemId: String, positionMs: Long) {
        if (positionMs <= 0L) return
        viewModelScope.launch {
            runCatching { progressRepository.saveProgress(itemId, positionMs) }
            val userId = runCatching { authRepository.observeAuthState().first()?.id }.getOrNull()
            if (!userId.isNullOrBlank()) {
                runCatching { watchHistoryRepository.saveProgress(userId, itemId, positionMs) }
            }
        }
    }

    /** Live-tweak playback speed. Persistence is fire-and-forget. */
    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed
        _uiState.update { it.copy(speedPreset = SpeedPreset.fromSpeed(speed)) }
        viewModelScope.launch { runCatching { progressRepository.savePlaybackSpeed(speed) } }
        Log.i("PLAYER_DEBUG", "setPlaybackSpeed: speed=$speed")
    }

    /**
     * Switch quality tier. Re-runs Jellyfin resolvePlayback:
     * - [BitratePreset.AUTO] — no bitrate override; server picks DirectPlay or default transcode.
     * - [BitratePreset.ORIGINAL] — force transcode at the source's reported bitrate (no quality loss).
     * - 1080p / 720p / 480p — force transcode at the chosen bitrate.
     */
    fun setQuality(preset: BitratePreset) {
        currentBitrate = preset
        _uiState.update { it.copy(bitratePreset = preset) }
        val current = _uiState.value.video ?: return
        Log.i("PLAYER_DEBUG", "setQuality: preset=${preset.label}")
        viewModelScope.launch {
            val (targetBitrate, forceTranscode) = when (preset) {
                BitratePreset.AUTO -> null to false
                BitratePreset.ORIGINAL -> {
                    val src = _uiState.value.sourceBitrate ?: 8_000_000L
                    src to true
                }
                else -> preset.bitrate!! to true
            }
            val jellyfinId = current.jellyfinItemId.ifBlank { current.id }
            val resolvedItem = when (val r = jellyfinRepository.resolvePlayback(jellyfinId, videoBitrate = targetBitrate, forceTranscode = forceTranscode)) {
                is JellyfinResult.Success -> {
                    val pb = r.data
                    _uiState.update { it.copy(sourceBitrate = pb.bitrate) }
                    current.copy(driveFileId = pb.url)
                }
                is JellyfinResult.Failure -> {
                    Log.e("PLAYER_DEBUG", "setQuality resolvePlayback failed: ${r.message}")
                    current
                }
            }
            val isTranscode = resolvedItem.driveFileId.contains("master.m3u8", ignoreCase = true)
            val methodLabel = when {
                resolvedItem.driveFileId.startsWith("http", ignoreCase = true) ->
                    if (isTranscode) "Transcode" else "DirectPlay"
                else -> "Pending"
            }
            _uiState.update {
                it.copy(
                    video = resolvedItem,
                    transcoding = isTranscode,
                    playbackMethod = methodLabel
                )
            }
        }
    }

    /** Switch how the PlayerView sizes the video. UI-only — no re-fetch. */
    fun setFitMode(mode: FitMode) {
        _uiState.update { it.copy(fitMode = mode) }
        Log.i("PLAYER_DEBUG", "setFitMode: $mode")
    }

    /** Lock / unlock the controls. When locked the chrome hides and gestures are ignored. */
    fun setControlsLocked(locked: Boolean) {
        _uiState.update { it.copy(controlsLocked = locked) }
        Log.i("PLAYER_DEBUG", "setControlsLocked: $locked")
    }

    /** Jump to a specific video (Related row tap or Next Episode). */
    fun playVideo(item: VideoItem) {
        val id = item.id
        Log.i("PLAYER_DEBUG", "playVideo: id='$id' title='${item.title}'")
        lastDataStoreSaveMs = 0L
        lastFirestoreSaveMs = 0L
        loadVideo(id)
    }
}