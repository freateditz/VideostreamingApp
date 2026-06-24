package com.example.videostreamingapp.presentation.forgotpassword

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

data class ForgotPasswordUiState(
    val email: String = "",
    val isLoading: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null,
    val emailError: String? = null
)

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ForgotPasswordUiState())
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    fun onEmailChanged(email: String) {
        _uiState.update {
            it.copy(email = email, errorMessage = null, successMessage = null, emailError = null)
        }
    }

    fun sendPasswordReset() {
        val currentState = _uiState.value
        val emailError = AuthValidator.validateResetEmail(currentState.email).email
        if (emailError != null) {
            _uiState.update { it.copy(emailError = emailError, errorMessage = null, successMessage = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }

            val result = authRepository.sendPasswordReset(currentState.email)
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(
                        isLoading = false,
                        successMessage = "Password reset email sent. Check your inbox.",
                        errorMessage = null,
                        emailError = null
                    )
                } else {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Unable to send reset email."
                    )
                }
            }
        }
    }
}
