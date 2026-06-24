package com.example.videostreamingapp.data.jellyfin

import android.util.Log
import com.example.videostreamingapp.data.jellyfin.dto.BaseItemDto
import com.example.videostreamingapp.data.jellyfin.dto.ItemResponse
import com.example.videostreamingapp.data.jellyfin.dto.ItemsResponse
import com.example.videostreamingapp.data.jellyfin.dto.PlaybackInfoResponse
import com.example.videostreamingapp.data.jellyfin.dto.UsersResponse
import com.example.videostreamingapp.data.jellyfin.dto.ViewsResponse
import com.example.videostreamingapp.data.jellyfin.UserDtoEnvelope
import com.example.videostreamingapp.domain.model.VideoItem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val TAG_AUTH = "JELLYFIN_AUTH"
private const val TAG_SESSION = "JELLYFIN_SESSION"
private const val TAG_REPO = "JELLYFIN_REPO"
private const val TAG_API = "JELLYFIN_API"
private const val TAG_VM = "JELLYFIN_VM"
private const val TAG_UI = "JELLYFIN_UI"
private const val TAG_PLAYER = "JELLYFIN_PLAYER"

/**
 * Result wrapper for repository calls so error handling is uniform.
 */
sealed class JellyfinResult<out T> {
    data class Success<T>(val data: T) : JellyfinResult<T>()
    data class Failure(val message: String, val cause: Throwable? = null) : JellyfinResult<Nothing>()
}

/** How Jellyfin agreed to serve the media. */
enum class PlaybackMethod {
    /** Server signed off on native playback — we hit /stream?Static=true. */
    DIRECT_PLAY,
    /** Server passes the original file through unchanged as HLS. */
    DIRECT_STREAM,
    /** Server transcodes video/audio on the fly to H264/AAC/MP4-HLS. */
    TRANSCODE,
    /** Server reported no supported method — we forced transcoding anyway. */
    TRANSCODE_FALLBACK
}

/**
 * Result of a successful Jellyfin playback negotiation. [url] is the URL
 * ExoPlayer should consume; the rest is metadata for UI + logging.
 */
data class ResolvedPlayback(
    val url: String,
    val method: PlaybackMethod,
    val sourceContainer: String?,
    val sourceVideoCodec: String?,
    val sourceAudioCodec: String?,
    val targetVideoCodec: String?,
    val targetAudioCodec: String?,
    val targetContainer: String?,
    val mediaSourceId: String,
    val playSessionId: String?,
    val bitrate: Long?
)

private data class PlaybackChoice(
    val url: String,
    val method: PlaybackMethod,
    val targetVideoCodec: String?,
    val targetAudioCodec: String?,
    val targetContainer: String?
)

/**
 * Domain wrapper around [JellyfinApiService]. Resolves a usable user id via
 * the [JellyfinSessionManager], discovers the Movies library via /Views,
 * maps Jellyfin DTOs into [VideoItem], and builds Jellyfin playback URLs.
 *
 * All calls are routed through OkHttp interceptors that inject the session
 * token; the repository focuses on URL building, library discovery and DTO
 * mapping.
 */
@Singleton
class JellyfinRepository @Inject constructor(
    private val apiProvider: Provider<JellyfinApiService>,
    private val config: JellyfinConfig,
    private val sessionProvider: Provider<JellyfinSessionManager>
) {

    private val api: JellyfinApiService get() = apiProvider.get()
    private val session: JellyfinSessionManager get() = sessionProvider.get()

    private val userIdMutex = Mutex()
    private val libraryMutex = Mutex()

    @Volatile private var cachedUserId: String? = null
    @Volatile private var cachedMovieLibraryId: String? = null
    @Volatile private var cachedShowLibraryId: String? = null

    /** Stable device id; used for stream URLs so Jellyfin can attribute playback. */
    private val deviceId: String = UUID.randomUUID().toString()

    init {
        Log.i(
            TAG_REPO,
            "Initialized baseUrl=${config.normalizedBaseUrl} " +
                "user='${config.username}' deviceId=$deviceId"
        )
    }

    // ---------- User / session resolution ----------

    suspend fun resolveUserId(): String {
        cachedUserId?.let {
            Log.d(TAG_REPO, "resolveUserId: cached=$it")
            return it
        }
        return userIdMutex.withLock {
            cachedUserId?.let { return@withLock it }
            // Ensure a valid session first — this is the only path that
            // actually authenticates with Jellyfin.
            val s = session.ensureSession()
            Log.i(TAG_REPO, "resolveUserId: from session userId=${s.userId}")
            cachedUserId = s.userId
            s.userId
        }
    }

    // ---------- Library (View) discovery ----------

    suspend fun resolveMovieLibraryId(): String? {
        cachedMovieLibraryId?.let { return it }
        return libraryMutex.withLock {
            cachedMovieLibraryId?.let { return@withLock it }
            val userId = resolveUserId()
            val views = fetchViews(userId) ?: return@withLock null
            val movieView = views.firstOrNull {
                it.collectionType.equals("movies", ignoreCase = true)
            }
            val resolved = movieView?.id
            Log.i(TAG_REPO, "resolveMovieLibraryId -> $resolved (out of ${views.size} views)")
            cachedMovieLibraryId = resolved
            resolved
        }
    }

    suspend fun resolveShowLibraryId(): String? {
        cachedShowLibraryId?.let { return it }
        return libraryMutex.withLock {
            cachedShowLibraryId?.let { return@withLock it }
            val userId = resolveUserId()
            val views = fetchViews(userId) ?: return@withLock null
            val tvView = views.firstOrNull {
                it.collectionType.equals("tvshows", ignoreCase = true)
            }
            val resolved = tvView?.id
            Log.i(TAG_REPO, "resolveShowLibraryId -> $resolved (out of ${views.size} views)")
            cachedShowLibraryId = resolved
            resolved
        }
    }

    private suspend fun fetchViews(userId: String): List<BaseItemDto>? = runCatching {
        val response: ViewsResponse = api.getViews(userId = userId)
        Log.i(TAG_API, "GET /Users/$userId/Views -> count=${response.items.size}")
        response.items.forEach { v ->
            Log.d(TAG_API, "  View id=${v.id} name='${v.name}' type='${v.type}' collectionType='${v.collectionType}'")
        }
        response.items
    }.getOrElse {
        Log.e(TAG_API, "GET /Users/$userId/Views failed: ${it.message}", it)
        null
    }

    // ---------- Item queries ----------

    suspend fun fetchMovies(): JellyfinResult<List<VideoItem>> = runCatching {
        val userId = resolveUserId()
        val parentId = resolveMovieLibraryId()
        Log.d(TAG_REPO, "fetchMovies: userId=$userId parentId=$parentId includeItemTypes=Movie recursive=true")
        val response: ItemsResponse = api.getItems(
            userId = userId,
            includeItemTypes = "Movie",
            parentId = parentId
        )
        Log.i(TAG_API, "GET /Users/$userId/Items (movies, parentId=$parentId) -> count=${response.items.size} totalRecordCount=${response.totalRecordCount}")
        response.items.firstOrNull()?.let {
            Log.d(TAG_VM, "First movie: id=${it.id} title='${it.name}' type=${it.type}")
        }
        response.items.mapNotNull { it.toVideoItemOrNull() }
    }.fold(
        onSuccess = { items ->
            Log.i(TAG_REPO, "fetchMovies: mapped ${items.size} VideoItem entries")
            JellyfinResult.Success(items)
        },
        onFailure = {
            Log.e(TAG_REPO, "fetchMovies: failed ${it.message}", it)
            JellyfinResult.Failure(it.userMessage(), it)
        }
    )

    suspend fun fetchShows(): JellyfinResult<List<VideoItem>> = runCatching {
        val userId = resolveUserId()
        val parentId = resolveShowLibraryId()
        Log.d(TAG_REPO, "fetchShows: userId=$userId parentId=$parentId includeItemTypes=Series recursive=true")
        val response: ItemsResponse = api.getItems(
            userId = userId,
            includeItemTypes = "Series",
            parentId = parentId
        )
        Log.i(TAG_API, "GET /Users/$userId/Items (series, parentId=$parentId) -> count=${response.items.size}")
        response.items.mapNotNull { it.toVideoItemOrNull() }
    }.fold(
        onSuccess = { JellyfinResult.Success(it) },
        onFailure = { JellyfinResult.Failure(it.userMessage(), it) }
    )

    /**
     * Returns all episodes for a series, sorted by season/episode number.
     * Used by the player to populate the "Next Episode" overlay.
     */
    suspend fun fetchEpisodesForSeries(seriesId: String): JellyfinResult<List<VideoItem>> = runCatching {
        val userId = resolveUserId()
        Log.d(TAG_REPO, "fetchEpisodesForSeries: seriesId=$seriesId userId=$userId")
        val response: ItemsResponse = api.getItems(
            userId = userId,
            includeItemTypes = "Episode",
            parentId = seriesId
        )
        Log.i(TAG_API, "GET /Users/$userId/Items (episodes, parentId=$seriesId) -> count=${response.items.size}")
        // Sort by season then episode index before mapping so we don't need
        // those ints on the VideoItem model.
        val sortedItems = response.items.sortedWith(
            compareBy<com.example.videostreamingapp.data.jellyfin.dto.BaseItemDto>(
                { it.parentIndexNumber ?: 0 },
                { it.indexNumber ?: 0 }
            )
        )
        val episodes = sortedItems.mapNotNull { it.toEpisodeVideoItemOrNull() }
        Log.i(TAG_REPO, "fetchEpisodesForSeries: mapped ${episodes.size} episodes")
        JellyfinResult.Success(episodes)
    }.fold(
        onSuccess = { it },
        onFailure = {
            Log.e(TAG_REPO, "fetchEpisodesForSeries failed: ${it.message}", it)
            JellyfinResult.Failure(it.userMessage(), it)
        }
    )

    suspend fun searchMovies(query: String): JellyfinResult<List<VideoItem>> = runCatching {
        val userId = resolveUserId()
        val response: ItemsResponse = api.searchItems(userId = userId, searchTerm = query)
        Log.i(TAG_API, "GET /Users/$userId/Items?SearchTerm='$query' -> count=${response.items.size}")
        response.items.mapNotNull { it.toVideoItemOrNull() }
    }.fold(
        onSuccess = { JellyfinResult.Success(it) },
        onFailure = { JellyfinResult.Failure(it.userMessage(), it) }
    )

    suspend fun fetchMovie(itemId: String): JellyfinResult<VideoItem?> = runCatching {
        val userId = resolveUserId()
        Log.i(TAG_PLAYER, "fetchMovie: lookup id='$itemId' userId=$userId")
        val response: ItemResponse = api.getItem(userId = userId, itemId = itemId)
        Log.d(TAG_PLAYER, "fetchMovie: response id='${response.id}' name='${response.name}' type='${response.type}' runtime=${response.runTimeTicks}")
        val mapped = if (response.id.isNullOrBlank() || response.name.isNullOrBlank()) {
            Log.w(TAG_PLAYER, "fetchMovie: empty/invalid response for id='$itemId'")
            null
        } else {
            response.toVideoItemOrNull()
        }
        mapped
    }.fold(
        onSuccess = {
            Log.i(TAG_PLAYER, "fetchMovie: result ${if (it == null) "NULL" else "OK title='${it.title}' jellyfinItemId='${it.jellyfinItemId}'"}")
            JellyfinResult.Success(it)
        },
        onFailure = {
            Log.e(TAG_PLAYER, "fetchMovie: failed ${it.message}", it)
            JellyfinResult.Failure(it.userMessage(), it)
        }
    )

    suspend fun fetchPlaybackInfo(itemId: String): JellyfinResult<PlaybackInfoResponse> = runCatching {
        val userId = resolveUserId()
        Log.i(TAG_PLAYER, "fetchPlaybackInfo: id='$itemId' userId=$userId")
        val info = api.postPlaybackInfo(
            itemId = itemId,
            userId = userId,
            body = playbackInfoRequest()
        )
        Log.i(
            TAG_PLAYER,
            "fetchPlaybackInfo: playSessionId=${info.playSessionId} sources=${info.mediaSources.size} " +
                "first=${info.mediaSources.firstOrNull()?.name} container=${info.mediaSources.firstOrNull()?.container}"
        )
        info
    }.fold(
        onSuccess = { JellyfinResult.Success(it) },
        onFailure = { JellyfinResult.Failure(it.userMessage(), it) }
    )

    /** Force a re-sync by clearing cached ids and re-fetching. */
    suspend fun refreshLibrary(): JellyfinResult<List<VideoItem>> {
        Log.d(TAG_REPO, "refreshLibrary: clearing caches")
        userIdMutex.withLock { cachedUserId = null }
        libraryMutex.withLock {
            cachedMovieLibraryId = null
            cachedShowLibraryId = null
        }
        return fetchMovies()
    }

    /** Force a full re-authentication (e.g. admin "Rescan"). */
    suspend fun reauthenticate(): JellyfinResult<List<VideoItem>> {
        Log.i(TAG_AUTH, "reauthenticate: invalidating session")
        session.invalidate()
        userIdMutex.withLock { cachedUserId = null }
        libraryMutex.withLock {
            cachedMovieLibraryId = null
            cachedShowLibraryId = null
        }
        return fetchMovies()
    }

    // ---------- URL helpers ----------

    // ---------- Playback resolution ----------

    suspend fun resolvePlayback(
        itemId: String,
        videoBitrate: Long? = null,
        forceTranscode: Boolean = false
    ): JellyfinResult<ResolvedPlayback> = runCatching {
        val userId = resolveUserId()
        Log.i(TAG_PLAYER, "resolvePlayback: itemId='$itemId' userId=$userId videoBitrate=$videoBitrate forceTranscode=$forceTranscode")
        val info = api.postPlaybackInfo(
            itemId = itemId,
            userId = userId,
            body = playbackInfoRequest()
        )
        val source = info.mediaSources.firstOrNull()
            ?: error("Jellyfin returned no MediaSources for itemId='$itemId'")
        val playSessionId = info.playSessionId

        val videoStream = source.mediaStreams.firstOrNull { it.type.equals("Video", ignoreCase = true) }
        val audioStream = source.mediaStreams.firstOrNull { it.type.equals("Audio", ignoreCase = true) }
        val videoCodec = videoStream?.codec
        val audioCodec = audioStream?.codec
        val container = source.container
        Log.i(
            TAG_PLAYER,
            "resolvePlayback: source='${source.name}' container=$container " +
                "videoCodec=$videoCodec audioCodec=$audioCodec " +
                "supportsDirectPlay=${source.supportsDirectPlay} " +
                "supportsDirectStream=${source.supportsDirectStream} " +
                "supportsTranscoding=${source.supportsTranscoding} " +
                "playSessionId=$playSessionId bitrate=${source.bitrate}"
        )

        val mediaSourceId = source.id ?: itemId
        val chosen = when {
            // When user picked a specific bitrate, transcode regardless of
            // what the server's profile says (direct play has no bitrate knob).
            forceTranscode || (videoBitrate != null && videoBitrate > 0) -> {
                val url = buildTranscodingMasterUrl(itemId, mediaSourceId, playSessionId, videoBitrate ?: 8_000_000L)
                Log.i(TAG_PLAYER, "resolvePlayback: method=Transcode(url) url=$url")
                PlaybackChoice(
                    url = url,
                    method = PlaybackMethod.TRANSCODE,
                    targetVideoCodec = "h264",
                    targetAudioCodec = "aac",
                    targetContainer = "mp4"
                )
            }
            // Direct play: server has signed off on this exact container+codec combo.
            source.supportsDirectPlay -> {
                val url = buildDirectStreamUrl(itemId, mediaSourceId, playSessionId, static = true)
                Log.i(TAG_PLAYER, "resolvePlayback: method=DirectPlay url=$url")
                PlaybackChoice(
                    url = url,
                    method = PlaybackMethod.DIRECT_PLAY,
                    targetVideoCodec = videoCodec,
                    targetAudioCodec = audioCodec,
                    targetContainer = container
                )
            }
            // Direct stream: same file, but Jellyfin may rewrap on the fly.
            source.supportsDirectStream -> {
                val url = buildDirectStreamUrl(itemId, mediaSourceId, playSessionId, static = false)
                Log.i(TAG_PLAYER, "resolvePlayback: method=DirectStream url=$url")
                PlaybackChoice(
                    url = url,
                    method = PlaybackMethod.DIRECT_STREAM,
                    targetVideoCodec = videoCodec,
                    targetAudioCodec = audioCodec,
                    targetContainer = container
                )
            }
            // Transcode: ask Jellyfin to remux to HLS with H264 video + AAC audio + MP4 segments.
            source.supportsTranscoding -> {
                val url = buildTranscodingMasterUrl(itemId, mediaSourceId, playSessionId, videoBitrate ?: 8_000_000L)
                Log.i(TAG_PLAYER, "resolvePlayback: method=Transcode url=$url")
                PlaybackChoice(
                    url = url,
                    method = PlaybackMethod.TRANSCODE,
                    targetVideoCodec = "h264",
                    targetAudioCodec = "aac",
                    targetContainer = "mp4"
                )
            }
            // Last resort: server explicitly says "no" — fall back to transcode anyway.
            else -> {
                val url = buildTranscodingMasterUrl(itemId, mediaSourceId, playSessionId, videoBitrate ?: 8_000_000L)
                Log.w(TAG_PLAYER, "resolvePlayback: no play method supported; forcing transcode url=$url")
                PlaybackChoice(
                    url = url,
                    method = PlaybackMethod.TRANSCODE_FALLBACK,
                    targetVideoCodec = "h264",
                    targetAudioCodec = "aac",
                    targetContainer = "mp4"
                )
            }
        }
        ResolvedPlayback(
            url = chosen.url,
            method = chosen.method,
            sourceContainer = container,
            sourceVideoCodec = videoCodec,
            sourceAudioCodec = audioCodec,
            targetVideoCodec = chosen.targetVideoCodec,
            targetAudioCodec = chosen.targetAudioCodec,
            targetContainer = chosen.targetContainer,
            mediaSourceId = mediaSourceId,
            playSessionId = playSessionId,
            bitrate = source.bitrate
        )
    }.fold(
        onSuccess = {
            Log.i(
                TAG_PLAYER,
                "resolvePlayback OK: url=${it.url} method=${it.method} " +
                    "srcVideo=${it.sourceVideoCodec} srcAudio=${it.sourceAudioCodec} srcContainer=${it.sourceContainer} -> " +
                    "tgtVideo=${it.targetVideoCodec} tgtAudio=${it.targetAudioCodec} tgtContainer=${it.targetContainer}"
            )
            JellyfinResult.Success(it)
        },
        onFailure = {
            Log.e(TAG_PLAYER, "resolvePlayback failed: ${it.message}", it)
            JellyfinResult.Failure(it.userMessage(), it)
        }
    )

    private fun buildDirectStreamUrl(
        itemId: String,
        mediaSourceId: String,
        playSessionId: String?,
        static: Boolean
    ): String = buildString {
        append(config.normalizedBaseUrl).append("/Videos/").append(itemId).append("/stream")
        append("?MediaSourceId=").append(mediaSourceId)
        append("&DeviceId=").append(deviceId)
        append("&api_key=").append(config.apiKey)
        if (static) append("&Static=true")
        if (!playSessionId.isNullOrBlank()) append("&PlaySessionId=").append(playSessionId)
    }

    private fun buildTranscodingMasterUrl(
        itemId: String,
        mediaSourceId: String,
        playSessionId: String?,
        videoBitrate: Long
    ): String = buildString {
        append(config.normalizedBaseUrl).append("/Videos/").append(itemId).append("/master.m3u8")
        append("?MediaSourceId=").append(mediaSourceId)
        append("&DeviceId=").append(deviceId)
        append("&api_key=").append(config.apiKey)
        // H264 + AAC in MP4 is the broadest-compatible transcode target.
        append("&VideoCodec=h264")
        append("&AudioCodec=aac")
        append("&MaxAudioChannels=2")
        append("&TranscodingContainer=mp4")
        append("&TranscodingProtocol=hls")
        append("&VideoBitrate=").append(videoBitrate)
        append("&AudioBitrate=192000")
        if (!playSessionId.isNullOrBlank()) append("&PlaySessionId=").append(playSessionId)
    }

    fun buildStreamUrl(itemId: String): String {
        val url = "${config.normalizedBaseUrl}/Videos/$itemId/stream?Static=true&api_key=${config.apiKey}&DeviceId=$deviceId"
        Log.i(TAG_PLAYER, "buildStreamUrl: jellyfinItemId='$itemId' url=$url")
        return url
    }

    fun buildImageUrl(itemId: String, maxHeight: Int = 600): String =
        "${config.normalizedBaseUrl}/Items/$itemId/Images/Primary?maxHeight=$maxHeight&api_key=${config.apiKey}"

    fun buildBackdropUrl(itemId: String, maxWidth: Int = 1280): String =
        "${config.normalizedBaseUrl}/Items/$itemId/Images/Backdrop?maxWidth=$maxWidth&api_key=${config.apiKey}"

    // ---------- Mapping ----------

    private fun BaseItemDto.toVideoItemOrNull(): VideoItem? {
        val itemId = id ?: return null
        val itemName = name ?: return null
        val ticks = runTimeTicks ?: 0L
        val runtimeMinutes = if (ticks > 0) (ticks / 600_000_000L).toInt() else 0
        val resolvedType = when {
            type.equals("Series", ignoreCase = true) -> "Series"
            type.equals("Episode", ignoreCase = true) -> "Episode"
            type.equals("Movie", ignoreCase = true) -> "Movie"
            else -> type ?: "Movie"
        }
        val backdropUrl = if (!backdropImageTags.isNullOrEmpty()) buildBackdropUrl(itemId) else ""
        return VideoItem(
            id = itemId,
            title = itemName,
            description = overview.orEmpty(),
            thumbnailUrl = buildImageUrl(itemId),
            driveFileId = "",
            category = genres?.firstOrNull() ?: when (resolvedType) { "Series" -> "TV Shows"; else -> "Movies" },
            durationLabel = formatDurationLabel(runtimeMinutes),
            createdAt = 0L,
            jellyfinItemId = itemId,
            runtimeMinutes = runtimeMinutes,
            backdropUrl = backdropUrl,
            genres = genres.orEmpty(),
            rating = communityRating ?: officialRating?.toDoubleOrNull() ?: 0.0,
            year = productionYear ?: 0,
            type = resolvedType
        )
    }

    private fun BaseItemDto.toEpisodeVideoItemOrNull(): VideoItem? {
        val itemId = id ?: return null
        val itemName = name ?: return null
        val ticks = runTimeTicks ?: 0L
        val runtimeMinutes = if (ticks > 0) (ticks / 600_000_000L).toInt() else 0
        val seasonIdx = parentIndexNumber ?: 0
        val epIdx = indexNumber ?: 0
        val seasonEpisodeTag = "S%02dE%02d".format(seasonIdx, epIdx)
        val backdropUrl = if (!backdropImageTags.isNullOrEmpty()) buildBackdropUrl(itemId) else ""
        return VideoItem(
            id = itemId,
            title = itemName,
            description = "$seasonEpisodeTag · ${overview.orEmpty()}",
            thumbnailUrl = buildImageUrl(itemId),
            driveFileId = "",
            category = seasonEpisodeTag,
            durationLabel = formatDurationLabel(runtimeMinutes),
            createdAt = 0L,
            jellyfinItemId = itemId,
            runtimeMinutes = runtimeMinutes,
            backdropUrl = backdropUrl,
            genres = genres.orEmpty(),
            rating = communityRating ?: officialRating?.toDoubleOrNull() ?: 0.0,
            year = productionYear ?: 0,
            type = "Episode"
        )
    }

    private fun ItemResponse.toVideoItemOrNull(): VideoItem? {
        val itemId = id ?: return null
        val itemName = name ?: return null
        val ticks = runTimeTicks ?: 0L
        val runtimeMinutes = if (ticks > 0) (ticks / 600_000_000L).toInt() else 0
        val resolvedType = when {
            type.equals("Series", ignoreCase = true) -> "Series"
            type.equals("Episode", ignoreCase = true) -> "Episode"
            type.equals("Movie", ignoreCase = true) -> "Movie"
            else -> type ?: "Movie"
        }
        val backdropUrl = if (!backdropImageTags.isNullOrEmpty()) buildBackdropUrl(itemId) else ""
        return VideoItem(
            id = itemId,
            title = itemName,
            description = overview.orEmpty(),
            thumbnailUrl = buildImageUrl(itemId),
            driveFileId = "",
            category = genres?.firstOrNull() ?: when (resolvedType) { "Series" -> "TV Shows"; else -> "Movies" },
            durationLabel = formatDurationLabel(runtimeMinutes),
            createdAt = 0L,
            jellyfinItemId = itemId,
            runtimeMinutes = runtimeMinutes,
            backdropUrl = backdropUrl,
            genres = genres.orEmpty(),
            rating = communityRating ?: officialRating?.toDoubleOrNull() ?: 0.0,
            year = productionYear ?: 0,
            type = resolvedType
        )
    }

    private fun formatDurationLabel(totalMinutes: Int): String {
        if (totalMinutes <= 0) return ""
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }

    private fun Throwable.userMessage(): String {
        val raw = message
        return when {
            raw.isNullOrBlank() -> "Jellyfin request failed."
            raw.contains("Unable to resolve host", ignoreCase = true) ->
                "No internet connection."
            raw.contains("401") || raw.contains("Unauthorized", ignoreCase = true) ->
                "Jellyfin rejected the credentials."
            raw.contains("404") -> "Jellyfin endpoint not found."
            raw.contains("failed to connect", ignoreCase = true) ->
                "Jellyfin server is unavailable."
            else -> raw
        }
    }

    companion object {
        const val LOG_TAG_API = TAG_API
        const val LOG_TAG_AUTH = TAG_AUTH
        const val LOG_TAG_SESSION = TAG_SESSION
        const val LOG_TAG_REPO = TAG_REPO
        const val LOG_TAG_VM = TAG_VM
        const val LOG_TAG_UI = TAG_UI
        const val LOG_TAG_PLAYER = TAG_PLAYER
    }
}