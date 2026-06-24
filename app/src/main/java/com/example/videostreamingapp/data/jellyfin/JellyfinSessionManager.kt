package com.example.videostreamingapp.data.jellyfin

import android.util.Log
import com.example.videostreamingapp.data.jellyfin.dto.AuthenticateByNameRequest
import com.example.videostreamingapp.data.jellyfin.dto.AuthenticationResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

private const val TAG_AUTH = "JELLYFIN_AUTH"
private const val TAG_SESSION = "JELLYFIN_SESSION"

/**
 * Owns the Jellyfin session for the lifetime of the app process.
 *
 * - Login is attempted lazily on the first call to [ensureSession].
 * - The token + userId are cached and reused.
 * - If a request returns HTTP 401, the session is discarded and one
 *   re-login is attempted transparently.
 *
 * Credentials come from [JellyfinConfig] (BuildConfig -> local.properties).
 * No Jellyfin login UI is exposed — this is an internal service account.
 */
@Singleton
class JellyfinSessionManager @Inject constructor(
    private val apiProvider: Provider<JellyfinApiService>,
    private val config: JellyfinConfig
) {

    data class Session(
        val userId: String,
        val token: String,
        val serverId: String?
    )

    private val mutex = Mutex()
    @Volatile private var current: Session? = null
    private var attempts: Int = 0

    /** Stable device id; Jellyfin uses it for transcoding decisions. */
    val deviceId: String = UUID.randomUUID().toString()

    /**
     * Returns a valid [Session], signing in if necessary. Safe to call from
     * any coroutine; concurrent callers serialize on [mutex].
     */
    suspend fun ensureSession(): Session {
        current?.let {
            Log.d(TAG_SESSION, "ensureSession: cached userId=${it.userId} token=${maskToken(it.token)}")
            return it
        }
        return mutex.withLock {
            current?.let {
                Log.d(TAG_SESSION, "ensureSession: cached-after-lock userId=${it.userId}")
                return@withLock it
            }
            signIn()
        }
    }

    /** Returns the current session if it exists, otherwise null. */
    fun currentSession(): Session? = current

    /** Force a fresh sign-in (e.g. after HTTP 401 from a downstream call). */
    suspend fun refresh(): Session = mutex.withLock {
        current = null
        signIn()
    }

    /** Drop the cached session — used when the API reports a token failure. */
    suspend fun invalidate() {
        mutex.withLock { current = null }
        Log.w(TAG_SESSION, "Session invalidated")
    }

    private suspend fun signIn(): Session {
        attempts++
        val username = config.username
        val password = config.password
        if (username.isBlank() || password.isBlank()) {
            Log.e(TAG_AUTH, "Missing Jellyfin credentials in BuildConfig (username='$username' passwordLen=${password.length})")
            throw IllegalStateException(
                "Jellyfin credentials are not configured. Set JELLYFIN_USERNAME and JELLYFIN_PASSWORD in local.properties."
            )
        }
        Log.i(TAG_AUTH, "Authenticating as '$username' (attempt=$attempts) at ${config.normalizedBaseUrl}")
        val authHeader = JellyfinConfig.authHeaderValue(config.apiKey)
        val result: AuthenticationResult = apiProvider.get().authenticateByName(
            authHeader = authHeader,
            body = AuthenticateByNameRequest(username = username, pw = password)
        )
        val token = result.accessToken
        val userId = result.user?.id
        if (token.isNullOrBlank() || userId.isNullOrBlank()) {
            Log.e(TAG_AUTH, "Authentication returned no token/user: token=${maskToken(token)} userId=$userId")
            throw IllegalStateException(
                "Jellyfin authentication failed (no access token). Status returned 200 but the body was incomplete."
            )
        }
        Log.i(TAG_AUTH, "Authentication success userId=$userId token=${maskToken(token)} serverId=${result.serverId}")
        val session = Session(userId = userId, token = token, serverId = result.serverId)
        current = session
        return session
    }

    private fun maskToken(token: String?): String {
        if (token.isNullOrBlank()) return "<empty>"
        if (token.length <= 8) return "***"
        return token.take(4) + "…" + token.takeLast(4)
    }
}