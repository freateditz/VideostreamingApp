package com.example.videostreamingapp.presentation.signup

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

data class SignupUiState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null
)

@HiltViewModel
class SignupViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignupUiState())
    val uiState: StateFlow<SignupUiState> = _uiState.asStateFlow()

    fun onEmailChanged(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null, emailError = null) }
    }

    fun onPasswordChanged(password: String) {
        _uiState.update {
            it.copy(password = password, errorMessage = null, passwordError = null, confirmPasswordError = null)
        }
    }

    fun onConfirmPasswordChanged(confirmPassword: String) {
        _uiState.update {
            it.copy(confirmPassword = confirmPassword, errorMessage = null, confirmPasswordError = null)
        }
    }

    fun signUp() {
        val currentState = _uiState.value
        val validationErrors = AuthValidator.validateSignUp(
            email = currentState.email,
            password = currentState.password,
            confirmPassword = currentState.confirmPassword
        )

        if (validationErrors.email != null || validationErrors.password != null || validationErrors.confirmPassword != null) {
            _uiState.update {
                it.copy(
                    emailError = validationErrors.email,
                    passwordError = validationErrors.password,
                    confirmPasswordError = validationErrors.confirmPassword,
                    errorMessage = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val result = authRepository.signUp(currentState.email, currentState.password)
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        emailError = null,
                        passwordError = null,
                        confirmPasswordError = null
                    )
                } else {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Unable to create your account right now."
                    )
                }
            }
        }
    }
}
