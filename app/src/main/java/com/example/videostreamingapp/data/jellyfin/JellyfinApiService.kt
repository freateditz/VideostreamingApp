package com.example.videostreamingapp.data.jellyfin

import com.example.videostreamingapp.data.jellyfin.dto.DeviceProfile
import com.example.videostreamingapp.data.jellyfin.dto.DirectPlayProfile
import com.example.videostreamingapp.data.jellyfin.dto.ItemResponse
import com.example.videostreamingapp.data.jellyfin.dto.ItemsResponse
import com.example.videostreamingapp.data.jellyfin.dto.PlaybackInfoRequest
import com.example.videostreamingapp.data.jellyfin.dto.PlaybackInfoResponse
import com.example.videostreamingapp.data.jellyfin.dto.UsersResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit interface for Jellyfin's public REST API.
 *
 * Authorization is provided by an OkHttp interceptor that injects
 * `X-Emby-Token` on every request, so individual methods do not need
 * to thread the key through.
 */
interface JellyfinApiService {

    @GET("Users/Public")
    suspend fun getPublicUser(): UserDtoEnvelope

    @GET("Users")
    suspend fun getUsers(): UsersResponse

    /** Jellyfin username/password sign-in. Returns access token + user id. */
    @retrofit2.http.POST("Users/AuthenticateByName")
    suspend fun authenticateByName(
        @retrofit2.http.Header("X-Emby-Authorization") authHeader: String,
        @retrofit2.http.Body body: com.example.videostreamingapp.data.jellyfin.dto.AuthenticateByNameRequest
    ): com.example.videostreamingapp.data.jellyfin.dto.AuthenticationResult

    @GET("Users/{userId}/Items")
    suspend fun getItems(
        @Path("userId") userId: String,
        @Query("Recursive") recursive: Boolean = true,
        @Query("IncludeItemTypes") includeItemTypes: String = "Movie",
        @Query("Fields") fields: String = "Overview,RunTimeTicks,Genres,OfficialRating,CommunityRating,ProductionYear,PrimaryImageAspectRatio,ImageTags,BackdropImageTags",
        @Query("SortBy") sortBy: String = "SortName,ProductionYear",
        @Query("Limit") limit: Int = 200,
        @Query("ParentId") parentId: String? = null
    ): ItemsResponse

    /** List the libraries (e.g. "Movies", "TV Shows") visible to the user. */
    @GET("Users/{userId}/Views")
    suspend fun getViews(
        @Path("userId") userId: String
    ): com.example.videostreamingapp.data.jellyfin.dto.ViewsResponse

    @GET("Users/{userId}/Items")
    suspend fun searchItems(
        @Path("userId") userId: String,
        @Query("Recursive") recursive: Boolean = true,
        @Query("IncludeItemTypes") includeItemTypes: String = "Movie",
        @Query("SearchTerm") searchTerm: String,
        @Query("Fields") fields: String = "Overview,RunTimeTicks,Genres,OfficialRating,CommunityRating,ProductionYear,PrimaryImageAspectRatio,ImageTags,BackdropImageTags",
        @Query("Limit") limit: Int = 200
    ): ItemsResponse

    @GET("Users/{userId}/Items/{itemId}")
    suspend fun getItem(
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    ): ItemResponse

    @POST("Items/{itemId}/PlaybackInfo")
    suspend fun postPlaybackInfo(
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Body body: PlaybackInfoRequest
    ): PlaybackInfoResponse

    @GET("System/Info/Public")
    suspend fun getPublicSystemInfo(): Map<String, Any?>
}

/** Wrapper around a single UserDto for /Users/Public. */
data class UserDtoEnvelope(
    @com.google.gson.annotations.SerializedName("Id") val id: String?,
    @com.google.gson.annotations.SerializedName("Name") val name: String?,
    @com.google.gson.annotations.SerializedName("PrimaryImageAspectRatio") val primaryImageAspectRatio: Double? = null,
    @com.google.gson.annotations.SerializedName("HasPassword") val hasPassword: Boolean = false
)

/** Helper to build a permissive DeviceProfile for PlaybackInfo requests. */
internal fun defaultDeviceProfile(): DeviceProfile = DeviceProfile(
    name = "AndroidExoPlayer",
    maxStreamingBitrate = 120_000_000,
    directPlayProfiles = listOf(
        DirectPlayProfile(container = "mp4", type = "Video", videoCodec = "h264,hevc,vp9,av1", audioCodec = "aac,mp3,opus,flac"),
        DirectPlayProfile(container = "mkv", type = "Video", videoCodec = "h264,hevc,vp9,av1", audioCodec = "aac,mp3,opus,flac"),
        DirectPlayProfile(container = "webm", type = "Video", videoCodec = "vp8,vp9,av1", audioCodec = "opus,vorbis")
    )
)

internal fun playbackInfoRequest(): PlaybackInfoRequest =
    PlaybackInfoRequest(deviceProfile = defaultDeviceProfile())