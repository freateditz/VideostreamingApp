package com.example.videostreamingapp.data.repository

import com.example.videostreamingapp.domain.model.UserRole
import com.example.videostreamingapp.domain.model.UserSession
import com.example.videostreamingapp.domain.repository.AuthRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class FirebaseAuthRepository(
    private val firebaseAuth: FirebaseAuth
) : AuthRepository {

    companion object {
        // MVP admin credentials – role is detected by exact email match.
        const val ADMIN_EMAIL = "admin123@gmail.com"
        const val ADMIN_PASSWORD = "admin123@"
    }

    /**
     * Initial value is read SYNCHRONOUSLY from FirebaseAuth. Firebase Auth
     * persists sessions natively, so `currentUser` is non-null on app launch
     * for anyone who previously signed in (admin or user).
     */
    private val authState = MutableStateFlow(firebaseAuth.currentUser?.toSession())

    init {
        // Listens for any subsequent sign-in / sign-out / token-refresh events.
        firebaseAuth.addAuthStateListener { auth ->
            authState.value = auth.currentUser?.toSession()
        }
    }

    override fun observeAuthState(): Flow<UserSession?> = authState.asStateFlow()

    override suspend fun signIn(email: String, password: String): Result<UserSession> {
        if (email.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Email and password are required."))
        }

        val normalizedEmail = email.trim()

        // Always go through Firebase Auth so the session persists across launches.
        // For the MVP admin we attempt sign-in first; if the account does not exist
        // yet we create it, then sign in. Subsequent launches restore via currentUser.
        return runCatching {
            firebaseAuth.signInWithEmailAndPassword(normalizedEmail, password).await()
            firebaseAuth.currentUser?.toSession()
        }.recoverCatching { signInError ->
            val isAdminShortcut = normalizedEmail.equals(ADMIN_EMAIL, ignoreCase = true) &&
                password == ADMIN_PASSWORD
            val isInvalidUser = signInError is FirebaseAuthInvalidUserException ||
                signInError is FirebaseAuthInvalidCredentialsException ||
                signInError.message?.contains("no user record", ignoreCase = true) == true

            if (isAdminShortcut && isInvalidUser) {
                // First-time admin: create the account, then sign in.
                firebaseAuth.createUserWithEmailAndPassword(normalizedEmail, password).await()
                firebaseAuth.signInWithEmailAndPassword(normalizedEmail, password).await()
                firebaseAuth.currentUser?.toSession()
            } else {
                throw IllegalStateException(signInError.toFriendlyMessage(), signInError)
            }
        }.fold(
            onSuccess = { session ->
                if (session != null) {
                    authState.value = session
                    Result.success(session)
                } else {
                    Result.failure(IllegalStateException("Unable to sign in right now."))
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun signUp(email: String, password: String): Result<UserSession> {
        if (email.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Email and password are required."))
        }

        return runCatching {
            firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
            firebaseAuth.currentUser?.toSession()
        }.fold(
            onSuccess = { session ->
                if (session != null) {
                    authState.value = session
                    Result.success(session)
                } else {
                    Result.failure(IllegalStateException("Unable to register right now."))
                }
            },
            onFailure = { Result.failure(IllegalStateException(it.toFriendlyMessage(), it)) }
        )
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        if (email.isBlank()) {
            return Result.failure(IllegalArgumentException("Email is required."))
        }

        return runCatching { firebaseAuth.sendPasswordResetEmail(email.trim()).await() }
            .fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(IllegalStateException(it.toFriendlyMessage(), it)) }
            )
    }

    override fun signOut() {
        firebaseAuth.signOut()
        authState.value = null
    }

    /**
     * Builds a [UserSession] from a Firebase [FirebaseUser]. The role is
     * derived from the email so that the persisted session (which only stores
     * the FirebaseUser) maps to the correct role on every app launch.
     */
    private fun com.google.firebase.auth.FirebaseUser.toSession(): UserSession {
        val userEmail = email.orEmpty()
        val role = if (userEmail.equals(ADMIN_EMAIL, ignoreCase = true)) {
            UserRole.ADMIN
        } else {
            UserRole.USER
        }
        return UserSession(
            id = uid,
            email = userEmail,
            displayName = displayName ?: userEmail.substringBefore("@"),
            role = role
        )
    }

    private fun Throwable.toFriendlyMessage(): String {
        return when (this) {
            is FirebaseAuthInvalidCredentialsException -> "Check your email and password and try again."
            is FirebaseAuthInvalidUserException -> "No account exists for that email."
            is FirebaseAuthUserCollisionException -> "An account already exists with that email."
            is FirebaseAuthWeakPasswordException -> "Use a stronger password with at least 8 characters."
            is FirebaseAuthException -> message ?: "Firebase authentication failed."
            else -> message ?: "Authentication failed."
        }
    }
}