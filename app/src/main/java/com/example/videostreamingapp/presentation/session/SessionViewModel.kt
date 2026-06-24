package com.example.videostreamingapp.presentation.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.domain.model.UserRole
import com.example.videostreamingapp.domain.model.UserSession
import com.example.videostreamingapp.domain.repository.AuthRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class SessionUiState(
    val isLoading: Boolean = true,
    val user: UserSession? = null
)

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val firebaseAuth: FirebaseAuth
) : ViewModel() {

    companion object {
        // Must match the value in FirebaseAuthRepository.
        const val ADMIN_EMAIL = "admin123@gmail.com"
    }

    /**
     * Synchronous lookup so callers can read the persisted session before the
     * first StateFlow emission.
     */
    fun currentSession(): UserSession? {
        val user = firebaseAuth.currentUser ?: return null
        val email = user.email.orEmpty()
        val role = if (email.equals(ADMIN_EMAIL, ignoreCase = true)) UserRole.ADMIN else UserRole.USER
        return UserSession(
            id = user.uid,
            email = email,
            displayName = user.displayName ?: email.substringBefore("@"),
            role = role
        )
    }

    val uiState: StateFlow<SessionUiState> = authRepository.observeAuthState()
        .map { user ->
            // Re-derive role defensively in case the AuthStateListener path
            // emits a stale role.
            val resolved = user?.let { session ->
                val role = if (session.email.equals(ADMIN_EMAIL, ignoreCase = true)) {
                    UserRole.ADMIN
                } else {
                    UserRole.USER
                }
                session.copy(role = role)
            }
            SessionUiState(isLoading = false, user = resolved)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SessionUiState(
                isLoading = false,
                user = currentSession()
            )
        )
}