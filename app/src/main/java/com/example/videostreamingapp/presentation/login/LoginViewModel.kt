package com.example.videostreamingapp.presentation.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videostreamingapp.domain.repository.AuthRepository
import com.example.videostreamingapp.presentation.auth.AuthValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChanged(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null, emailError = null) }
    }

    fun onPasswordChanged(password: String) {
        _uiState.update { it.copy(password = password, errorMessage = null, passwordError = null) }
    }

    fun signIn() {
        val currentState = _uiState.value
        val validationErrors = AuthValidator.validateSignIn(currentState.email, currentState.password)
        if (validationErrors.email != null || validationErrors.password != null) {
            _uiState.update {
                it.copy(
                    emailError = validationErrors.email,
                    passwordError = validationErrors.password,
                    errorMessage = null
                )
            }
            return
        }

        authenticate { email, password -> authRepository.signIn(email, password) }
    }

    fun signUp() {
        authenticate { email, password -> authRepository.signUp(email, password) }
    }

    private fun authenticate(action: suspend (String, String) -> Result<*>) {
        viewModelScope.launch {
            val currentState = _uiState.value
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val result = action(currentState.email, currentState.password)
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        emailError = null,
                        passwordError = null
                    )
                } else {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Authentication failed."
                    )
                }
            }
        }
    }
}
