package com.transcripto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.transcripto.core.network.NetworkMonitor
import com.transcripto.feature.home.presentation.NoConnectionOverlay
import com.transcripto.navigation.AppNavGraph
import com.transcripto.ui.theme.TranscriptoTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Single Activity entry point for the Transcripto app.
 *
 * @AndroidEntryPoint: required so Hilt can inject into this Activity and all
 * composables below it (via hiltViewModel()).
 *
 * The NavController is created here and passed to AppNavGraph, which owns
 * all feature-level NavGraphBuilder wiring per the android-navigation skill.
 */
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import com.transcripto.navigation.HomeRoute
import com.transcripto.navigation.TranscriptDetailRoute
import com.transcripto.navigation.ProcessingRoute

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var networkMonitor: NetworkMonitor

    private var transcriptIdFromNotification by mutableStateOf<String?>(null)
    private var filePathFromNotification by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val permission = "android.permission.POST_NOTIFICATIONS"
            if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(permission), 101)
            }
        }

        setContent {
            TranscriptoTheme {
                val isOnline by networkMonitor.isOnline.collectAsState(initial = true)
                TranscriptoAppNav(
                    isOnline = isOnline,
                    initialTranscriptId = transcriptIdFromNotification,
                    onTranscriptIdConsumed = { transcriptIdFromNotification = null },
                    initialFilePath = filePathFromNotification,
                    onFilePathConsumed = { filePathFromNotification = null }
                )
            }   
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getStringExtra("transcriptId")
        if (!id.isNullOrEmpty()) {
            transcriptIdFromNotification = id
            intent.putExtra("transcriptId", null as String?)
        }
        val path = intent?.getStringExtra("filePath")
        if (!path.isNullOrEmpty()) {
            filePathFromNotification = path
            intent.putExtra("filePath", null as String?)
        }
    }
}

@Composable
private fun TranscriptoAppNav(
    isOnline: Boolean,
    initialTranscriptId: String?,
    onTranscriptIdConsumed: () -> Unit,
    initialFilePath: String?,
    onFilePathConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    
    val isLoginScreen = currentBackStackEntry?.destination?.route?.contains("LoginRoute") == true

    LaunchedEffect(initialTranscriptId, initialFilePath) {
        if (initialTranscriptId != null) {
            navController.navigate(HomeRoute) {
                popUpTo(0) { inclusive = true }
            }
            navController.navigate(TranscriptDetailRoute(initialTranscriptId))
            onTranscriptIdConsumed()
        } else if (initialFilePath != null) {
            // Navigate to Home first, then navigate to Processing screen
            navController.navigate(HomeRoute) {
                popUpTo(0) { inclusive = true }
            }
            navController.navigate(ProcessingRoute(filePath = initialFilePath))
            onFilePathConsumed()
        }
    }
    
    Box(modifier = Modifier.fillMaxSize()) {
        Surface(modifier = Modifier.fillMaxSize()) {
            AppNavGraph(navController = navController)
        }
        
        if (!isOnline && !isLoginScreen) {
            NoConnectionOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}