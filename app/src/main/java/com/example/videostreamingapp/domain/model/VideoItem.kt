package com.example.videostreamingapp.domain.model

/**
 * Single source-of-truth video document.
 *
 * Migration notes:
 *  - [driveFileId] is preserved for backward compatibility (Firestore rows that
 *    still reference Drive files). New Jellyfin-sourced items set it to "".
 *  - [jellyfinItemId] is the Jellyfin BaseItem id; the stream URL is built
 *    lazily from this.
 *  - [streamUrl] is now primarily a Jellyfin playback URL; legacy Drive ids
 *    still resolve through `DriveUrlUtil` so old Firestore rows continue to
 *    play until the admin re-syncs.
 */
data class VideoItem(
    val id: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String,
    val driveFileId: String,
    val category: String,
    val durationLabel: String,
    val createdAt: Long = 0L,
    val jellyfinItemId: String = "",
    val runtimeMinutes: Int = 0,
    val backdropUrl: String = "",
    val genres: List<String> = emptyList(),
    val rating: Double = 0.0,
    val year: Int = 0,
    val type: String = "Movie"
) {
    val streamUrl: String
        get() = when {
            driveFileId.isNotBlank() && driveFileId.startsWith("http", ignoreCase = true) ->
                driveFileId
            driveFileId.isNotBlank() ->
                com.example.videostreamingapp.data.drive.DriveUrlUtil.buildPlayableUrl(driveFileId)
            jellyfinItemId.isNotBlank() ->
                "jellyfin://item/${jellyfinItemId}"
            else -> ""
        }
}