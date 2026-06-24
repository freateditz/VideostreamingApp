package com.example.videostreamingapp.navigation

sealed class Screen(val route: String) {
    data object Splash : Screen("splash")
    data object Login : Screen("login")
    data object Signup : Screen("signup")
    data object ForgotPassword : Screen("forgot_password")
    data object Home : Screen("home")
    data object AdminDashboard : Screen("admin_dashboard")
    data object Player : Screen("player/{videoId}") {
        const val ARG_VIDEO_ID = "videoId"

        fun createRoute(videoId: String): String = "player/$videoId"
    }
}