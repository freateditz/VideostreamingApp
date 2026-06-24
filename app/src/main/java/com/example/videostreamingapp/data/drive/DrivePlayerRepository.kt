package com.example.videostreamingapp.data.drive

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DrivePlayerRepository @Inject constructor(
    // API key can be provided via BuildConfig or a remote config; keep optional here
) {
    fun getPlayableUrl(fileIdOrUrl: String, apiKey: String? = null): String {
        return DriveUrlUtil.buildPlayableUrl(fileIdOrUrl, apiKey)
    }
}
