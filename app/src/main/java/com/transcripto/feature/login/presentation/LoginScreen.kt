package com.transcripto.feature.login.presentation

import android.util.Log
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.ui.res.painterResource
import com.transcripto.R
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.transcripto.core.auth.AuthManager
import com.transcripto.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun LoginRoot(
    onNavigateToHome: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                LoginEvent.NavigateToHome -> onNavigateToHome()
                is LoginEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    var isSigningInWithGoogle by remember { mutableStateOf(false) }

    val onGoogleSignInClick = {
        if (!isSigningInWithGoogle) {
            isSigningInWithGoogle = true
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
                    viewModel.onAction(LoginAction.OnGoogleSignIn(googleIdTokenCredential.idToken))
                } catch (e: Exception) {
                    Log.e("LoginRoot", "Google sign-in error: ${e.message}", e)
                    snackbarHostState.showSnackbar("Sign-in cancelled or failed")
                } finally {
                    isSigningInWithGoogle = false
                }
            }
        }
        Unit
    }

    LoginScreen(
        state = state,
        isGoogleSigningIn = isSigningInWithGoogle,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        onGoogleSignInClick = onGoogleSignInClick
    )
}

@Composable
fun LoginScreen(
    state: LoginState,
    isGoogleSigningIn: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onAction: (LoginAction) -> Unit,
    onGoogleSignInClick: () -> Unit
) {
    Scaffold(
        containerColor = NeutralBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            NeutralBackground,
                            Primary40.copy(alpha = 0.08f),
                            NeutralBackground
                        )
                    )
                )
        ) {
            // Ambient glow elements
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 80.dp, y = (-40).dp)
                    .background(Secondary80.copy(alpha = 0.15f), shape = CircleShape)
                    .blur(60.dp)
            )
            Box(
                modifier = Modifier
                    .size(320.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-100).dp, y = 100.dp)
                    .background(Primary80.copy(alpha = 0.2f), shape = CircleShape)
                    .blur(70.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Header (Icon & Brand Tag)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Transcripto",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 38.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        ),
                        color = TextHeader
                    )
                    Text(
                        text = "SPEAK. TRANSCRIBE. SYNC.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        ),
                        color = TextBody
                    )
                }

                // ── Animated Pulsing Microphone Waveform ────────────────────────
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(220.dp)
                ) {
                    val infiniteTransition = rememberInfiniteTransition(label = "pulsing")

                    // Outer ripple wave 1
                    val waveScale1 by infiniteTransition.animateFloat(
                        initialValue = 1.0f,
                        targetValue = 2.6f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "scale1"
                    )
                    val waveAlpha1 by infiniteTransition.animateFloat(
                        initialValue = 0.55f,
                        targetValue = 0.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "alpha1"
                    )

                    // Outer ripple wave 2 (staggered)
                    val waveScale2 by infiniteTransition.animateFloat(
                        initialValue = 1.0f,
                        targetValue = 2.6f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = FastOutSlowInEasing, delayMillis = 667),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "scale2"
                    )
                    val waveAlpha2 by infiniteTransition.animateFloat(
                        initialValue = 0.55f,
                        targetValue = 0.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = LinearEasing, delayMillis = 667),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "alpha2"
                    )

                    // Outer ripple wave 3 (staggered)
                    val waveScale3 by infiniteTransition.animateFloat(
                        initialValue = 1.0f,
                        targetValue = 2.6f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = FastOutSlowInEasing, delayMillis = 1334),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "scale3"
                    )
                    val waveAlpha3 by infiniteTransition.animateFloat(
                        initialValue = 0.55f,
                        targetValue = 0.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = LinearEasing, delayMillis = 1334),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "alpha3"
                    )

                    // Mic icon breathing scale
                    val micScale by infiniteTransition.animateFloat(
                        initialValue = 1.0f,
                        targetValue = 1.12f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(900, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "micScale"
                    )

                    // Mic icon subtle rotation wiggle
                    val micRotation by infiniteTransition.animateFloat(
                        initialValue = -8f,
                        targetValue = 8f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1400, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "micRotation"
                    )

                    // Ripple wave 1
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .graphicsLayer(
                                scaleX = waveScale1,
                                scaleY = waveScale1,
                                alpha = waveAlpha1
                            )
                            .clip(CircleShape)
                            .background(Secondary80.copy(alpha = 0.3f))
                    )

                    // Ripple wave 2
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .graphicsLayer(
                                scaleX = waveScale2,
                                scaleY = waveScale2,
                                alpha = waveAlpha2
                            )
                            .clip(CircleShape)
                            .background(Secondary80.copy(alpha = 0.3f))
                    )

                    // Ripple wave 3
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .graphicsLayer(
                                scaleX = waveScale3,
                                scaleY = waveScale3,
                                alpha = waveAlpha3
                            )
                            .clip(CircleShape)
                            .background(Primary40.copy(alpha = 0.15f))
                    )

                    // Outer teal border ring
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .border(1.dp, Secondary40.copy(alpha = 0.3f), CircleShape)
                    )

                    // Center Mic Hub — animated scale + rotation
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .graphicsLayer(
                                scaleX = micScale,
                                scaleY = micScale
                            )
                            .shadow(12.dp, CircleShape)
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(Primary10, Secondary40)
                                ),
                                shape = CircleShape
                            )
                            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Microphone",
                            tint = Color.White,
                            modifier = Modifier
                                .size(38.dp)
                                .graphicsLayer(
                                    rotationZ = micRotation
                                )
                        )
                    }
                }

                // ── Action Dialog Panel (Modern Rounded Card per Mockup) ─────────
                Card(
                    shape = RoundedCornerShape(32.dp),
                    colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Welcome to Transcripto",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            ),
                            color = TextHeader,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Sign in to synchronize your transcriptions and API keys across all your devices.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextBody,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp),
                            lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        if (state.isLoading || isGoogleSigningIn) {
                            CircularProgressIndicator(
                                color = Secondary40,
                                modifier = Modifier.size(36.dp)
                            )
                        } else {
                            // Sign in with Google Button (Rounded Pill shape with Outline)
                            Button(
                                onClick = onGoogleSignInClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, NeutralOutline),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Primary10
                                ),
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = 0.dp,
                                    pressedElevation = 0.dp
                                )
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_google),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = Color.Unspecified
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Sign in with Google",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = TextHeader
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Terms & Privacy Policy link from mockup
                        Text(
                            text = "TERMS & PRIVACY POLICY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                fontSize = 11.sp
                            ),
                            color = TextBody,
                            modifier = Modifier
                                .clickable { /* visual link placeholder */ }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
