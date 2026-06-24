package com.example.videostreamingapp.domain.model

/**
 * The two roles supported by the MVP.
 * - [ADMIN]   : Hard-coded credentials route here, gains access to Admin Dashboard.
 * - [USER]    : Default role for everyone else signed in through Firebase Auth.
 */
enum class UserRole {
    ADMIN,
    USER
}