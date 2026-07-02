package com.transcripto.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.transcripto.feature.home.presentation.HomeRoot
import com.transcripto.feature.login.presentation.LoginRoot
import com.transcripto.feature.processing.presentation.ProcessingRoot
import com.transcripto.feature.profile.presentation.ProfileRoot
import com.transcripto.feature.transcriptdetail.presentation.TranscriptDetailRoot
import com.transcripto.feature.transcripts.presentation.TranscriptsRoot
import kotlinx.serialization.Serializable
import com.google.firebase.auth.FirebaseAuth

// ─── Routes ───────────────────────────────────────────────────────────────────

@Serializable data object LoginRoute
@Serializable data object HomeRoute
@Serializable data object TranscriptsRoute
@Serializable data class  ProcessingRoute(val filePath: String? = null)
@Serializable data class  ProfileRoute(val fromExhaustion: Boolean = false)
@Serializable data class  TranscriptDetailRoute(val transcriptId: String)

/**
 * Root navigation graph — single assembly point for all feature nav graphs.
 * Per the android-navigation skill:
 *   - Each feature is wired here via composable<Route> { FeatureRoot(...) }
 *   - Cross-feature navigation is always expressed as lambda callbacks
 *   - No feature module imports routes from another feature
 */
@Composable
fun AppNavGraph(
    navController: NavHostController,
    startDestination: Any = if (FirebaseAuth.getInstance().currentUser != null) HomeRoute else LoginRoute
) {
    NavHost(
        navController    = navController,
        startDestination = startDestination
    ) {
        // ── Welcome / Login ──────────────────────────────────────────────────
        composable<LoginRoute> {
            LoginRoot(
                onNavigateToHome = {
                    navController.navigate(HomeRoute) {
                        popUpTo(LoginRoute) { inclusive = true }
                    }
                }
            )
        }

        // ── Home ──────────────────────────────────────────────────────────────
        composable<HomeRoute> {
            HomeRoot(
                onNavigateToUpload          = { path -> navController.navigate(ProcessingRoute(filePath = path)) },
                onNavigateToRecord          = { navController.navigate(ProcessingRoute()) },
                onNavigateToImportUrl       = { navController.navigate(ProcessingRoute()) },
                onNavigateToTranscripts     = {
                    navController.navigate(TranscriptsRoute) {
                        launchSingleTop = true
                    }
                },
                onNavigateToProfile         = {
                    navController.navigate(ProfileRoute()) {
                        launchSingleTop = true
                    }
                },
                onNavigateToTranscriptDetail = { id -> navController.navigate(TranscriptDetailRoute(id)) }
            )
        }

        // ── Transcripts list ──────────────────────────────────────────────────
        composable<TranscriptsRoute> {
            TranscriptsRoot(
                onNavigateToDetail  = { id -> navController.navigate(TranscriptDetailRoute(id)) },
                onNavigateToHome    = {
                    navController.navigate(HomeRoute) {
                        launchSingleTop = true
                    }
                },
                onNavigateToProfile = {
                    navController.navigate(ProfileRoute()) {
                        launchSingleTop = true
                    }
                },
                onNavigateToUpload  = { path -> navController.navigate(ProcessingRoute(filePath = path)) }
            )
        }

        // ── Processing ────────────────────────────────────────────────────────
        composable<ProcessingRoute> {
            val route = it.toRoute<ProcessingRoute>()
            ProcessingRoot(
                filePath         = route.filePath,
                onNavigateToHome = {
                    navController.navigate(HomeRoute) {
                        launchSingleTop = true
                    }
                },
                onCancelled      = { navController.popBackStack() },
                onNavigateToProfile = {
                    navController.navigate(ProfileRoute(fromExhaustion = true)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToDetail = { id ->
                    navController.navigate(TranscriptDetailRoute(id)) {
                        popUpTo(HomeRoute) { saveState = false }
                    }
                }
            )
        }

        // ── Transcript Detail ─────────────────────────────────────────────────
        composable<TranscriptDetailRoute> {
            val route = it.toRoute<TranscriptDetailRoute>()
            TranscriptDetailRoot(
                transcriptId    = route.transcriptId,
                onNavigateBack  = { navController.popBackStack() },
                onNavigateToHome = {
                    navController.navigate(HomeRoute) {
                        launchSingleTop = true
                    }
                },
                onNavigateToProfile = {
                    navController.navigate(ProfileRoute()) {
                        launchSingleTop = true
                    }
                }
            )
        }

        // ── Profile & Settings ────────────────────────────────────────────────
        composable<ProfileRoute> {
            val route = it.toRoute<ProfileRoute>()
            ProfileRoot(
                fromExhaustion          = route.fromExhaustion,
                onNavigateToHome        = {
                    navController.navigate(HomeRoute) {
                        launchSingleTop = true
                    }
                },
                onNavigateToTranscripts = {
                    navController.navigate(TranscriptsRoute) {
                        launchSingleTop = true
                    }
                },
                onNavigateBack          = { navController.popBackStack() },
                onNavigateToLogin       = {
                    navController.navigate(LoginRoute) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
    }
}

