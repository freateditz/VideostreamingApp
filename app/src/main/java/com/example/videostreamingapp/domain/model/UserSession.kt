package com.example.videostreamingapp.domain.model

data class UserSession(
    val id: String,
    val email: String,
    val displayName: String? = null,
    val role: UserRole = UserRole.USER
)