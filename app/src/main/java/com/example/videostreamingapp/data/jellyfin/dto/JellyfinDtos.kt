package com.example.videostreamingapp.data.jellyfin.dto

import com.google.gson.annotations.SerializedName

/** Response for GET /Users and GET /Users/Public. */
data class UsersResponse(
    @SerializedName("Items") val items: List<UserDto> = emptyList()
)

data class UserDto(
    @SerializedName("Id") val id: String?,
    @SerializedName("Name") val name: String?,
    @SerializedName("PrimaryImageAspectRatio") val primaryImageAspectRatio: Double? = null,
    @SerializedName("HasPassword") val hasPassword: Boolean = false,
    @SerializedName("EnableAutoLogin") val enableAutoLogin: Boolean = false
)

/**
 * Response for GET /Users/{userId}/Items. We only model the fields we use.
 */
data class ItemsResponse(
    @SerializedName("Items") val items: List<BaseItemDto> = emptyList(),
    @SerializedName("TotalRecordCount") val totalRecordCount: Int = 0,
    @SerializedName("StartIndex") val startIndex: Int = 0
)

/**
 * Subset of Jellyfin's BaseItemDto. Server returns many more fields; Gson
 * ignores anything we don't declare.
 */
data class BaseItemDto(
    @SerializedName("Id") val id: String?,
    @SerializedName("Name") val name: String?,
    @SerializedName("Overview") val overview: String?,
    @SerializedName("Type") val type: String?,
    @SerializedName("CollectionType") val collectionType: String? = null,
    @SerializedName("RunTimeTicks") val runTimeTicks: Long?,
    @SerializedName("Genres") val genres: List<String>? = null,
    @SerializedName("OfficialRating") val officialRating: String? = null,
    @SerializedName("CommunityRating") val communityRating: Double? = null,
    @SerializedName("ProductionYear") val productionYear: Int? = null,
    @SerializedName("ImageTags") val imageTags: ImageTags? = null,
    @SerializedName("BackdropImageTags") val backdropImageTags: List<String>? = null,
    @SerializedName("SortName") val sortName: String? = null,
    @SerializedName("IndexNumber") val indexNumber: Int? = null,
    @SerializedName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerializedName("SeriesName") val seriesName: String? = null
)

data class ImageTags(
    @SerializedName("Primary") val primary: String? = null,
    @SerializedName("Thumb") val thumb: String? = null,
    @SerializedName("Backdrop") val backdrop: String? = null
)

/**
 * GET /Users/{userId}/Views returns the libraries ("collections") the user
 * can see. We only need to identify which view represents movies so we can
 * scope subsequent /Items queries to it.
 */
data class ViewsResponse(
    @SerializedName("Items") val items: List<BaseItemDto> = emptyList(),
    @SerializedName("TotalRecordCount") val totalRecordCount: Int = 0
)

/**
 * POST /Users/AuthenticateByName — Jellyfin's username/password sign-in.
 * Returns an [AuthenticationResult] containing the access token + user id.
 */
data class AuthenticateByNameRequest(
    @SerializedName("Username") val username: String,
    @SerializedName("Pw") val pw: String
)

data class AuthenticationResult(
    @SerializedName("User") val user: UserDto? = null,
    @SerializedName("AccessToken") val accessToken: String? = null,
    @SerializedName("ServerId") val serverId: String? = null,
    @SerializedName("SessionInfo") val sessionInfo: SessionInfoDto? = null
)

data class SessionInfoDto(
    @SerializedName("Id") val id: String? = null,
    @SerializedName("UserId") val userId: String? = null,
    @SerializedName("UserName") val userName: String? = null,
    @SerializedName("ServerId") val serverId: String? = null
)

/**
 * Response for GET /Users/{userId}/Items/{id}.
 *
 * Jellyfin returns a single BaseItemDto object for this endpoint (NOT a
 * `QueryResult` wrapper). The earlier wrapper model with `Items: [...]`
 * always parsed to an empty list, which is why playback reported
 * "Video not found" even though the request succeeded.
 */
data class ItemResponse(
    @SerializedName("Id") val id: String? = null,
    @SerializedName("Name") val name: String? = null,
    @SerializedName("Overview") val overview: String? = null,
    @SerializedName("Type") val type: String? = null,
    @SerializedName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerializedName("Genres") val genres: List<String>? = null,
    @SerializedName("OfficialRating") val officialRating: String? = null,
    @SerializedName("CommunityRating") val communityRating: Double? = null,
    @SerializedName("ProductionYear") val productionYear: Int? = null,
    @SerializedName("ImageTags") val imageTags: ImageTags? = null,
    @SerializedName("BackdropImageTags") val backdropImageTags: List<String>? = null
)

/** Body for POST /Items/{id}/PlaybackInfo. */
data class PlaybackInfoRequest(
    @SerializedName("DeviceProfile") val deviceProfile: DeviceProfile
)

data class DeviceProfile(
    @SerializedName("Name") val name: String,
    @SerializedName("MaxStreamingBitrate") val maxStreamingBitrate: Long,
    @SerializedName("DirectPlayProfiles") val directPlayProfiles: List<DirectPlayProfile>,
    @SerializedName("TranscodingProfiles") val transcodingProfiles: List<TranscodingProfile> = emptyList()
)

data class DirectPlayProfile(
    @SerializedName("Container") val container: String,
    @SerializedName("Type") val type: String,
    @SerializedName("VideoCodec") val videoCodec: String,
    @SerializedName("AudioCodec") val audioCodec: String
)

data class TranscodingProfile(
    @SerializedName("Container") val container: String,
    @SerializedName("Type") val type: String,
    @SerializedName("VideoCodec") val videoCodec: String,
    @SerializedName("AudioCodec") val audioCodec: String
)

data class PlaybackInfoResponse(
    @SerializedName("MediaSources") val mediaSources: List<MediaSource> = emptyList(),
    @SerializedName("PlaySessionId") val playSessionId: String? = null
)

data class MediaSource(
    @SerializedName("Id") val id: String?,
    @SerializedName("Name") val name: String?,
    @SerializedName("Container") val container: String?,
    @SerializedName("SupportsDirectPlay") val supportsDirectPlay: Boolean = false,
    @SerializedName("SupportsDirectStream") val supportsDirectStream: Boolean = false,
    @SerializedName("SupportsTranscoding") val supportsTranscoding: Boolean = false,
    @SerializedName("Bitrate") val bitrate: Long? = null,
    @SerializedName("RunTimeTicks") val runTimeTicks: Long? = null,
    /** Optional HLS/transcode URL Jellyfin provides when transcoding. */
    @SerializedName("TranscodingURL") val transcodingUrl: String? = null,
    /** Optional direct-stream URL Jellyfin provides (e.g. /Videos/{id}/stream). */
    @SerializedName("DirectStreamURL") val directStreamUrl: String? = null,
    @SerializedName("MediaStreams") val mediaStreams: List<MediaStream> = emptyList()
)

data class MediaStream(
    @SerializedName("Type") val type: String?,
    @SerializedName("Codec") val codec: String?,
    @SerializedName("Index") val index: Int? = null,
    @SerializedName("IsDefault") val isDefault: Boolean? = null,
    @SerializedName("IsForced") val isForced: Boolean? = null,
    @SerializedName("Profile") val profile: String? = null,
    @SerializedName("BitRate") val bitrate: Long? = null,
    @SerializedName("Language") val language: String? = null,
    @SerializedName("DisplayTitle") val displayTitle: String? = null
)