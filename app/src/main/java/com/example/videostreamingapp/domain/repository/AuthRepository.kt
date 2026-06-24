package com.example.videostreamingapp.domain.repository

import com.example.videostreamingapp.domain.model.UserSession
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    fun observeAuthState(): Flow<UserSession?>
    suspend fun signIn(email: String, password: String): Result<UserSession>
    suspend fun signUp(email: String, password: String): Result<UserSession>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    fun signOut()
}