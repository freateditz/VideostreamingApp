package com.example.videostreamingapp.data.drive

object DriveUrlUtil {
    /**
     * Build a playable URL for a Google Drive file id.
     * If an API key is provided, uses the Drive v3 download endpoint, otherwise falls
     * back to the public `uc?export=download&id=` endpoint which works for public files.
     */
    fun buildPlayableUrl(fileIdOrUrl: String, apiKey: String? = null): String {
        val candidate = fileIdOrUrl.trim()
        if (candidate.startsWith("http://") || candidate.startsWith("https://")) return candidate

        return if (!apiKey.isNullOrBlank()) {
            "https://www.googleapis.com/drive/v3/files/${candidate}?alt=media&key=${apiKey}"
        } else {
            "https://drive.google.com/uc?export=download&id=${candidate}"
        }
    }
}
