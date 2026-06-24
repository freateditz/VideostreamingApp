package com.example.videostreamingapp.data.jellyfin

import android.util.Log
import com.example.videostreamingapp.BuildConfig

/**
 * Runtime configuration for the Jellyfin REST client.
 *
 * Sourced from [BuildConfig] (which is populated from `local.properties` at
 * compile time), so credentials never live in source files. The base URL,
 * API key, and the internal service-account credentials used to obtain an
 * authenticated Jellyfin session all flow through here.
 *
 * Jellyfin user credentials are for an internal service account only —
 * Firebase remains the end-user authentication system.
 */
data class JellyfinConfig(
    val baseUrl: String,
    val apiKey: String,
    val username: String,
    val password: String
) {
    /** Trim trailing slash so URL concatenation is predictable. */
    val normalizedBaseUrl: String = baseUrl.trimEnd('/')

    companion object {
        fun fromBuildConfig(): JellyfinConfig {
            val user = BuildConfig.JELLYFIN_USERNAME
            val pass = BuildConfig.JELLYFIN_PASSWORD
            Log.d("JELLYFIN_CONFIG", "username='$user'")
            Log.d("JELLYFIN_CONFIG", "passwordPresent=${pass.isNotBlank()} passwordLen=${pass.length}")
            Log.i(
                "JELLYFIN_CONFIG",
                "Loaded baseUrl=${BuildConfig.JELLYFIN_BASE_URL} " +
                    "apiKeyLen=${BuildConfig.JELLYFIN_API_KEY.length} " +
                    "username='$user' " +
                    "passwordLen=${pass.length}"
            )
            return JellyfinConfig(
                baseUrl = BuildConfig.JELLYFIN_BASE_URL,
                apiKey = BuildConfig.JELLYFIN_API_KEY,
                username = user,
                password = pass
            )
        }

        /**
         * Jellyfin expects a MediaBrowser / API-key style auth header value:
         *   MediaBrowser Client="<name>", Device="<device>", DeviceId="<id>", Version="<ver>"
         * We use the API key value as the token so the call is recognized.
         */
        fun authHeaderValue(apiKey: String, client: String = "StreamVault"): String {
            val deviceId = "android-streamvault"
            val version = "1.0.0"
            // MediaBrowser auth scheme — Jellyfin also accepts the raw token in this header.
            return "MediaBrowser Client=\"$client\", Device=\"Android\", DeviceId=\"$deviceId\", Version=\"$version\", Token=\"$apiKey\""
        }
    }
}