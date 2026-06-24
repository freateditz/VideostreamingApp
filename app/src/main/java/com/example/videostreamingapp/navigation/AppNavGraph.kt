package com.example.videostreamingapp.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.videostreamingapp.domain.model.UserRole
import com.example.videostreamingapp.presentation.home.HomeViewModel
import com.example.videostreamingapp.presentation.forgotpassword.ForgotPasswordViewModel
import com.example.videostreamingapp.presentation.login.LoginViewModel
import com.example.videostreamingapp.presentation.player.PlayerViewModel
import com.example.videostreamingapp.presentation.session.SessionViewModel
import com.example.videostreamingapp.ui.screens.HomeScreen
import com.example.videostreamingapp.ui.screens.ForgotPasswordScreen
import com.example.videostreamingapp.ui.screens.LoginScreen
import com.example.videostreamingapp.ui.screens.PlayerScreen
import com.example.videostreamingapp.ui.screens.SignupScreen
import com.example.videostreamingapp.ui.screens.SplashScreen
import com.example.videostreamingapp.ui.screens.AdminDashboardScreen
import com.example.videostreamingapp.presentation.signup.SignupViewModel

@Composable
fun AppNavGraph(navController: NavHostController = rememberNavController()) {
    val sessionViewModel: SessionViewModel = hiltViewModel()
    val sessionState by sessionViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(sessionState.isLoading, sessionState.user?.id, sessionState.user?.role) {
        if (sessionState.isLoading) return@LaunchedEffect

        val destination = when {
            sessionState.user == null -> Screen.Login.route
            sessionState.user?.role == UserRole.ADMIN -> Screen.AdminDashboard.route
            else -> Screen.Home.route
        }

        val currentRoute = navController.currentBackStackEntry?.destination?.route
        if (currentRoute != destination) {
            navController.navigate(destination) {
                popUpTo(navController.graph.findStartDestination().id) {
                    inclusive = true
                }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route
    ) {
        composable(Screen.Splash.route) {
            SplashScreen()
        }
        composable(Screen.Login.route) {
            val viewModel: LoginViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LoginScreen(
                uiState = uiState,
                onEmailChanged = viewModel::onEmailChanged,
                onPasswordChanged = viewModel::onPasswordChanged,
                onSignIn = viewModel::signIn,
                onSignUp = { navController.navigate(Screen.Signup.route) },
                onForgotPassword = { navController.navigate(Screen.ForgotPassword.route) }
            )
        }
        composable(Screen.Signup.route) {
            val viewModel: SignupViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            SignupScreen(
                uiState = uiState,
                onEmailChanged = viewModel::onEmailChanged,
                onPasswordChanged = viewModel::onPasswordChanged,
                onConfirmPasswordChanged = viewModel::onConfirmPasswordChanged,
                onSignUp = viewModel::signUp,
                onBackToLogin = {
                    navController.popBackStack()
                }
            )
        }
        composable(Screen.ForgotPassword.route) {
            val viewModel: ForgotPasswordViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            ForgotPasswordScreen(
                uiState = uiState,
                onEmailChanged = viewModel::onEmailChanged,
                onSendReset = viewModel::sendPasswordReset,
                onBackToLogin = {
                    navController.popBackStack()
                }
            )
        }
        composable(Screen.Home.route) {
            val homeViewModel: HomeViewModel = hiltViewModel()
            val videosViewModel: com.example.videostreamingapp.presentation.videos.VideosViewModel = hiltViewModel()
            val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
            val videosState by videosViewModel.uiState.collectAsStateWithLifecycle()

            com.example.videostreamingapp.ui.screens.HomeScreenV2(
                videosState = videosState,
                recentlyWatched = uiState.recentlyWatched,
                onRefresh = { videosViewModel.loadAll() },
                onSearch = { query -> if (query.isBlank()) videosViewModel.loadAll() else videosViewModel.search(query) },
                onVideoClick = { video ->
                    android.util.Log.i(
                        "NAV_DEBUG",
                        "AppNavGraph.onVideoClick: title='${video.title}' id='${video.id}' jellyfinItemId='${video.jellyfinItemId}'"
                    )
                    val route = Screen.Player.createRoute(video.id)
                    android.util.Log.i("NAV_DEBUG", "AppNavGraph.navigate -> $route")
                    navController.navigate(route)
                },
                onSignOut = homeViewModel::signOut
            )
        }
        composable(Screen.AdminDashboard.route) {
            AdminDashboardScreen()
        }
        composable(
            route = Screen.Player.route,
            arguments = listOf(
                navArgument(Screen.Player.ARG_VIDEO_ID) {
                    type = NavType.StringType
                }
            )
        ) {
            val viewModel: PlayerViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            PlayerScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() },
                onRelatedClick = { item ->
                    android.util.Log.i(
                        "NAV_DEBUG",
                        "AppNavGraph.onRelatedClick -> reload id='${item.id}' title='${item.title}'"
                    )
                    viewModel.playVideo(item)
                },
                onSwitchToCompatibleStream = {
                    android.util.Log.i(
                        "NAV_DEBUG",
                        "AppNavGraph.onSwitchToCompatibleStream -> re-resolve with auto bitrate"
                    )
                    viewModel.setQuality(com.example.videostreamingapp.presentation.player.BitratePreset.AUTO)
                },
                onPersistProgress = viewModel::saveProgressTick,
                onFlushProgress = viewModel::flushProgress,
                onSpeedChange = viewModel::setPlaybackSpeed,
                onQualityChange = viewModel::setQuality,
                onFitModeChange = viewModel::setFitMode,
                onLockChange = viewModel::setControlsLocked
            )
        }
    }
}