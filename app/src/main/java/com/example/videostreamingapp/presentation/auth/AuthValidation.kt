package com.example.videostreamingapp.presentation.auth

data class AuthFieldErrors(
    val email: String? = null,
    val password: String? = null,
    val confirmPassword: String? = null
)

object AuthValidator {
    private val emailPattern = Regex(
        pattern = "^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$",
        option = RegexOption.IGNORE_CASE
    )

    fun validateEmail(email: String): String? {
        val value = email.trim()
        return when {
            value.isBlank() -> "Email is required."
            !emailPattern.matches(value) -> "Enter a valid email address."
            else -> null
        }
    }

    fun validatePassword(password: String): String? {
        return when {
            password.isBlank() -> "Password is required."
            password.length < 8 -> "Password must be at least 8 characters."
            !password.any(Char::isLetter) -> "Password must include at least one letter."
            !password.any(Char::isDigit) -> "Password must include at least one number."
            else -> null
        }
    }

    fun validateSignIn(email: String, password: String): AuthFieldErrors {
        return AuthFieldErrors(
            email = validateEmail(email),
            password = validatePassword(password)
        )
    }

    fun validateSignUp(email: String, password: String, confirmPassword: String): AuthFieldErrors {
        return AuthFieldErrors(
            email = validateEmail(email),
            password = validatePassword(password),
            confirmPassword = when {
                confirmPassword.isBlank() -> "Confirm your password."
                password != confirmPassword -> "Passwords do not match."
                else -> null
            }
        )
    }

    fun validateResetEmail(email: String): AuthFieldErrors {
        return AuthFieldErrors(email = validateEmail(email))
    }
}
