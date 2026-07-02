package com.transcripto.feature.profile.presentation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.transcripto.ui.theme.*
import com.transcripto.core.util.debouncedClickable
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.transcripto.core.auth.AuthManager
import kotlinx.coroutines.launch
import com.transcripto.R
import android.widget.Toast
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

// ─── Root Composable ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileRoot(
    fromExhaustion: Boolean = false,
    onNavigateToHome: () -> Unit = {},
    onNavigateToTranscripts: () -> Unit = {},
    onNavigateBack: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val keyboardController = LocalSoftwareKeyboardController.current
    var keyAddedTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                ProfileEvent.NavigateToHome -> onNavigateToHome()
                ProfileEvent.NavigateToTranscripts -> onNavigateToTranscripts()
                ProfileEvent.NavigateBack -> onNavigateBack()
                ProfileEvent.NavigateToLogin -> onNavigateToLogin()
                is ProfileEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                ProfileEvent.KeyAddedSuccessfully -> {
                    keyboardController?.hide()
                    keyAddedTrigger++
                    Toast.makeText(context, "API key added to Firestore successfully!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val onGoogleSignInClick = {
        coroutineScope.launch {
            try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(AuthManager.GOOGLE_WEB_CLIENT_ID)
                    .build()

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()

                val result = credentialManager.getCredential(context, request)
                val credential = result.credential
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                viewModel.onAction(ProfileAction.OnGoogleSignIn(googleIdTokenCredential.idToken))
            } catch (e: Exception) {
                Log.e("ProfileRoot", "Google sign-in error: ${e.message}", e)
                snackbarHostState.showSnackbar("Sign-in cancelled or failed")
            }
        }
        Unit
    }

    ProfileScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onGoogleSignInClick = onGoogleSignInClick,
        keyAddedTrigger = keyAddedTrigger
    )
}

// ─── Screen Composable ───────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    state: ProfileState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onAction: (ProfileAction) -> Unit,
    onGoogleSignInClick: () -> Unit = {},
    keyAddedTrigger: Int = 0
) {
    Scaffold(
        containerColor = NeutralBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ProfileTopBar(
                onMenuClick = {},
                onNotificationsClick = {}
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                ProfileBottomNav(
                    onHomeClick = { onAction(ProfileAction.OnHomeTabClick) },
                    onTranscriptsClick = { onAction(ProfileAction.OnTranscriptsTabClick) }
                )
            }
        }
    ) { innerPadding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            
            // ── Profile Header Card ──────────────────────────────────────────
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Circular initials bubble with verified checkmark shield overlap
                    Box(modifier = Modifier.size(96.dp)) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.sweepGradient(
                                        colors = listOf(Primary10, Secondary40, Primary10)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val initials = if (state.isLoggedIn && state.userName.isNotBlank()) {
                                state.userName.split(" ").filter { it.isNotBlank() }
                                    .map { it.first().uppercaseChar() }.joinToString("")
                            } else "JD"
                            Text(
                                text = initials.take(2),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp
                                ),
                                color = NeutralSurface
                            )
                        }

                        // Verified shield overlay
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(NeutralSurface)
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color(0xFF0F766E)), // Dark Teal
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "Verified Account",
                                    tint = NeutralSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // User info and Plan Badge
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val finalName = if (state.isLoggedIn && state.userName.isNotBlank()) state.userName else "John Doe"
                        val finalEmail = if (state.isLoggedIn && state.userEmail.isNotBlank()) state.userEmail else "john@example.com"
                        
                        Text(
                            text = finalName,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextHeader
                        )
                        Text(
                            text = finalEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeutralGray
                        )
                        
                        Spacer(modifier = Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFE2FDF8))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "PREMIUM PLAN",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF0D9488)
                            )
                        }
                    }
                }
            }

            // ── Preferences Card ─────────────────────────────────────────────
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Bar (Light purple background)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Primary99)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "PREFERENCES",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = TextHeader
                        )
                    }

                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // High Accuracy Switch Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "High Accuracy Default",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TextHeader
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Uses premium tier transcription",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeutralGray
                                )
                            }
                            Switch(
                                checked = state.isHighAccuracyDefault,
                                onCheckedChange = { onAction(ProfileAction.OnToggleAccuracy) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = NeutralSurface,
                                    checkedTrackColor = Primary10,
                                    uncheckedThumbColor = NeutralGray,
                                    uncheckedTrackColor = NeutralOutline
                                )
                            )
                        }

                        HorizontalDivider(color = NeutralOutline.copy(alpha = 0.5f))

                        // Language Switch Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Detect Language",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TextHeader
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Detect spoken language automatically",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeutralGray
                                )
                            }
                            Switch(
                                checked = state.isAutoLanguageDetection,
                                onCheckedChange = { onAction(ProfileAction.OnToggleAutoLanguage) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = NeutralSurface,
                                    checkedTrackColor = Primary10,
                                    uncheckedThumbColor = NeutralGray,
                                    uncheckedTrackColor = NeutralOutline
                                )
                            )
                        }
                    }
                }
            }

            // ── Developer API Key Card ───────────────────────────────────────
            if (state.isDeveloperMode) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Header Bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Primary99)
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "DEVELOPER API KEY",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = TextHeader
                            )
                        }

                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Field clears whenever keyAddedTrigger changes (key added successfully)
                            var tempKey by remember(keyAddedTrigger) { mutableStateOf("") }

                            // Key field + Save button row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = tempKey,
                                    onValueChange = { tempKey = it },
                                    placeholder = { Text("sk_...", style = MaterialTheme.typography.bodyMedium, color = TextBody.copy(alpha = 0.5f)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(50),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = NeutralSurface,
                                        unfocusedContainerColor = NeutralSurface,
                                        focusedBorderColor = Primary10,
                                        unfocusedBorderColor = NeutralOutline
                                    ),
                                    modifier = Modifier.weight(1f)
                                )

                                Button(
                                    onClick = { onAction(ProfileAction.OnSaveDeveloperKey(key = tempKey)) },
                                    enabled = tempKey.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF8B5CF6),
                                        disabledContainerColor = Color(0xFF8B5CF6).copy(alpha = 0.5f),
                                        contentColor = NeutralSurface
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                                ) {
                                    Text("Save", fontWeight = FontWeight.Bold)
                                }
                            }

                            Text(
                                text = "Key name auto-generated (Key 1, Key 2…). Activated only if no active key exists.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeutralGray,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // ── Login / Logout Button (Redesigned matching mockup) ───────────
            if (state.isLoggedIn) {
                OutlinedButton(
                    onClick = { onAction(ProfileAction.OnLogoutClick) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)), // Soft red border
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFFEF2F2), // Soft red background
                        contentColor = Color(0xFFDC2626) // Deep red text
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Log Out", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = onGoogleSignInClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Primary10,
                        contentColor = NeutralSurface
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Sign in with Google", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }

            // ── App Version ──────────────────────────────────────────────────
            Text(
                text = "Transcripto v1.0",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = NeutralGray.copy(alpha = 0.7f),
                modifier = Modifier
                    .clickable { onAction(ProfileAction.OnVersionTap) }
                    .padding(vertical = 12.dp)
            )
        }
    }
}

// ─── Sub-components ───────────────────────────────────────────────────────────

@Composable
private fun ProfileTopBar(
    onMenuClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier.statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_transcripto_app),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "Profile & Settings",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    ),
                    color = TextHeader
                )
            }
        }
    }
}

@Composable
private fun ProfileBottomNav(
    onHomeClick: () -> Unit,
    onTranscriptsClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(50),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(Icons.Default.Home,        "Home",        false),
                Triple(Icons.Default.Description, "Transcripts", false),
                Triple(Icons.Default.Person,      "Profile",     true),
            ).forEach { (icon, label, selected) ->
                val activeBgColor = Primary90
                val activeTextColor = Primary10
                
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (selected) activeBgColor else Color.Transparent)
                        .debouncedClickable {
                            when (label) {
                                "Home" -> onHomeClick()
                                "Transcripts" -> onTranscriptsClick()
                            }
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) activeTextColor else NeutralGray,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = if (selected) activeTextColor else NeutralGray
                        )
                    }
                }
            }
        }
    }
}

// ─── Previews ────────────────────────────────────────────────────────────────

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileScreenPreview() {
    TranscriptoTheme {
        ProfileScreen(
            state = ProfileState(
                isLoggedIn = true,
                userName = "John Doe",
                userEmail = "john@example.com"
            ),
            onAction = {}
        )
    }
}

