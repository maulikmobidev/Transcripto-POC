package com.transcripto.feature.home.presentation

import android.R.attr.contentDescription
import android.provider.OpenableColumns
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import java.io.File
import com.transcripto.feature.home.presentation.model.TranscriptStatus
import com.transcripto.feature.home.presentation.model.TranscriptUi
import com.transcripto.ui.theme.*
import com.transcripto.ui.components.CommonTranscriptCard
import com.transcripto.core.util.debouncedClickable
import com.transcripto.core.data.AudioDurationHelper
import kotlinx.coroutines.launch
import com.transcripto.R

// ─── Route ───────────────────────────────────────────────────────────────────

// NOTE: Serializable annotation will be added when kotlinx.serialization is
// applied at the feature module level. For now the route lives in AppNavGraph.

// ─── Root Composable ─────────────────────────────────────────────────────────

/**
 * Receives the ViewModel, observes events, passes state + onAction down.
 * Per the android-presentation-mvi skill — NO UI code lives here.
 */
@Composable
fun HomeRoot(
    onNavigateToUpload: (String?) -> Unit = {},
    onNavigateToRecord: () -> Unit = {},
    onNavigateToImportUrl: () -> Unit = {},
    onNavigateToTranscripts: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToTranscriptDetail: (String) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val coroutineScope = rememberCoroutineScope()

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            val nameIndex = cursor?.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            cursor?.moveToFirst()
            val name = nameIndex?.let { cursor.getString(it) } ?: "audio_file.wav"
            cursor?.close()

            val tempFile = File(context.cacheDir, name)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                onNavigateToUpload(tempFile.absolutePath)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Observe one-time events
    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                HomeEvent.NavigateToUpload -> audioLauncher.launch(arrayOf("audio/*", "video/mp4", "video/webm"))
                HomeEvent.NavigateToRecord -> onNavigateToRecord()
                HomeEvent.NavigateToImportUrl -> onNavigateToImportUrl()
                HomeEvent.NavigateToTranscripts -> onNavigateToTranscripts()
                HomeEvent.NavigateToProfile -> onNavigateToProfile()
                is HomeEvent.NavigateToTranscriptDetail -> onNavigateToTranscriptDetail(event.id)
                is HomeEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    HomeScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction
    )
}

// ─── Screen Composable ───────────────────────────────────────────────────────

/**
 * Pure rendering composable — only state + onAction, no ViewModel reference.
 * Can be previewed independently.
 */
@Composable
fun HomeScreen(
    state: HomeState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onAction: (HomeAction) -> Unit
) {
    if (state.showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = NeutralSurface,
            titleContentColor = TextHeader,
            textContentColor = TextBody,
            title = {
                Text(
                    "Delete Transcript",
                    fontWeight = FontWeight.Bold,
                    color = TextHeader
                )
            },
            text = {
                Text(
                    "Are you sure you want to delete this transcript? This action cannot be undone.",
                    color = TextBody
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.transcriptToDeleteId?.let {
                            onAction(HomeAction.OnConfirmDelete(it))
                        }
                    }
                ) {
                    Text("Yes", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onAction(HomeAction.OnDismissDeleteDialog) }
                ) {
                    Text("Cancel", color = TextHeader)
                }
            }
        )
    }

    Scaffold(
        containerColor = NeutralBackground,
        topBar = {
            HomeTopBar(
                userName = state.userName,
                onNotificationsClick = { onAction(HomeAction.OnNotificationsClick) },
                onProfileClick = { onAction(HomeAction.OnProfileClick) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                HomeBottomNav(onAction = onAction)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 90.dp)
        ) {
            // Dashboard Greeting Row
            item {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(top = 16.dp, bottom = 8.dp)
                ) {
                    Text(
                        text = "DASHBOARD",
                        style = MaterialTheme.typography.labelSmall,
                        color = Secondary40,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val displayName = state.userName.split(" ").firstOrNull() ?: state.userName
                    Text(
                        text = "Welcome back, $displayName",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp
                        ),
                        color = TextHeader
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Secondary40)
                        )
                        Text(
                            text = "Your AI transcription workspace is ready.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextBody
                        )
                    }
                }
            }

            // Stats Cards Row
            item {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StatCard(
                        label = "Total Hours",
                        value = state.totalHoursLabel,
                        modifier = Modifier.weight(1f),
                        valueColor = Primary10
                    )
                    StatCard(
                        label = "Transcription Accuracy",
                        value = state.accuracyLabel,
                        modifier = Modifier.weight(1f),
                        valueColor = Secondary40
                    )
                }
            }

            // Upload Card
            item {
                UploadAudioCard(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(vertical = 12.dp),
                    onClick = { onAction(HomeAction.OnUploadClick) }
                )
            }

            // Recent Transcripts Header
            if (state.recentTranscripts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 16.dp, bottom = 12.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Transcripts",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            ),
                            color = TextHeader
                        )
                        Text(
                            text = "View All",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextHeader,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.debouncedClickable { onAction(HomeAction.OnViewAllTranscriptsClick) }
                        )
                    }
                }
            }

            if (state.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Secondary40, modifier = Modifier.size(36.dp))
                    }
                }
            } else {
                // Recent Transcripts List
                items(state.recentTranscripts, key = { it.id }) { transcript ->
                    val (statusLabel, statusBgColor, statusTextColor) = when (transcript.status) {
                        TranscriptStatus.COMPLETE -> Triple("COMPLETE", Color(0xFFCCFBF1), Color(0xFF0F766E))
                        TranscriptStatus.PROCESSING -> Triple("PROCESSING", Color(0xFFE0E7FF), Primary10)
                        TranscriptStatus.FAILED -> Triple("FAILED", Color(0xFFFEE2E2), Error)
                    }

                    CommonTranscriptCard(
                        title = transcript.title,
                        date = transcript.formattedDate,
                        duration = transcript.duration,
                        statusLabel = statusLabel,
                        statusBgColor = statusBgColor,
                        statusTextColor = statusTextColor,
                        onClick = { onAction(HomeAction.OnTranscriptClick(transcript.id)) },
                        onDeleteClick = { onAction(HomeAction.OnDeleteClick(transcript.id)) },
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 10.dp)
                    )
                }
            }
        }
    }
}

// ─── Components ───────────────────────────────────────────────────────────────

@Composable
private fun HomeTopBar(
    userName: String,
    onNotificationsClick: () -> Unit = {},
    onProfileClick: () -> Unit = {}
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
            // App Logo & Text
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
                    text = "Transcripto",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    ),
                    color = TextHeader
                )
            }

            // Action Items
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Notifications",
                        tint = Primary10,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Profile initials bubble
                val initials = if (userName.isNotBlank()) {
                    userName.split(" ")
                        .mapNotNull { it.firstOrNull() }
                        .joinToString("")
                        .take(2)
                        .uppercase()
                } else {
                    "JD"
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Primary90)
                        .debouncedClickable { onProfileClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        ),
                        color = NeutralSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun UploadAudioCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        val dashColor = NeutralOutline
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val strokeWidth = 1.5.dp.toPx()
                    drawRoundRect(
                        color = dashColor,
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx())
                    )
                }
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Upload icon in a soft circle
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Secondary90),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.UploadFile,
                    contentDescription = null,
                    tint = Secondary40,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Upload New Audio",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                ),
                color = TextHeader
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Drag and drop or browse files. Supports MP3, WAV, M4A, and MP4.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextBody,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Browse button (pill shape)
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary10,
                    contentColor = NeutralSurface
                )
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Browse Files",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun RecordAudioCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Primary10),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Animated mic icon with pulsing ring
            val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")

            val ringScale by infiniteTransition.animateFloat(
                initialValue = 1.0f,
                targetValue = 1.6f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "ring_scale"
            )
            val ringAlpha by infiniteTransition.animateFloat(
                initialValue = 0.5f,
                targetValue = 0.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "ring_alpha"
            )
            val iconScale by infiniteTransition.animateFloat(
                initialValue = 1.0f,
                targetValue = 1.15f,
                animationSpec = infiniteRepeatable(
                    animation = tween(800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "icon_scale"
            )
            val iconRotation by infiniteTransition.animateFloat(
                initialValue = -6f,
                targetValue = 6f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "icon_rotation"
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(36.dp)
            ) {
                // Pulsing ring behind the icon
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .graphicsLayer(
                            scaleX = ringScale,
                            scaleY = ringScale,
                            alpha = ringAlpha
                        )
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primary20.copy(alpha = 0.6f))
                )
                // Icon container
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .graphicsLayer(
                            scaleX = iconScale,
                            scaleY = iconScale
                        )
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primary20),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = NeutralSurface,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer(rotationZ = iconRotation)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Record Audio",
                style = MaterialTheme.typography.titleSmall,
                color = NeutralSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Capture live meetings directly.",
                style = MaterialTheme.typography.bodySmall,
                color = Primary80
            )
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onClick,
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = "Start Recording →",
                    style = MaterialTheme.typography.labelMedium,
                    color = Secondary80
                )
            }
        }
    }
}

@Composable
private fun ImportUrlCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NeutralVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeutralSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = Tertiary40,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Import URL",
                style = MaterialTheme.typography.titleSmall,
                color = TextHeader,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "YouTube, Zoom, or Drive links.",
                style = MaterialTheme.typography.bodySmall,
                color = TextBody
            )
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onClick,
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = "Paste Link +",
                    style = MaterialTheme.typography.labelMedium,
                    color = Secondary40
                )
            }
        }
    }
}



@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Primary10
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextBody
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                ),
                color = valueColor
            )
        }
    }
}

@Composable
private fun HomeBottomNav(onAction: (HomeAction) -> Unit) {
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
                Triple(Icons.Default.Home, "Home", "Home"),
                Triple(Icons.Default.Description, "Transcripts", "Transcripts"),
                Triple(Icons.Default.Person, "Profile", "Profile"),
            ).forEach { (icon, label, route) ->
                val selected = label == "Home"
                val activeBgColor = Primary90
                val activeTextColor = Primary10
                
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (selected) activeBgColor else Color.Transparent)
                        .debouncedClickable {
                            when (label) {
                                "Transcripts" -> onAction(HomeAction.OnViewAllTranscriptsClick)
                                "Profile" -> onAction(HomeAction.OnProfileClick)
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

// ─── Preview ──────────────────────────────────────────────────────────────────

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun HomeScreenPreview() {
    TranscriptoTheme {
        HomeScreen(
            state = HomeState(
                userName = "John Doe",
                totalHoursLabel = "12.4h",
                accuracyLabel = "99.2%",
                recentTranscripts = listOf(
                    TranscriptUi(
                        "1",
                        "Product Strategy Sync",
                        "Oct 24",
                        "42 mins",
                        TranscriptStatus.COMPLETE
                    ),
                    TranscriptUi(
                        "2",
                        "User Interview",
                        "Oct 22",
                        "15 mins",
                        TranscriptStatus.PROCESSING
                    ),
                    TranscriptUi(
                        "3",
                        "Board Meeting",
                        "Oct 20",
                        "1h 12m",
                        TranscriptStatus.FAILED
                    ),
                )
            ),
            onAction = {}
        )
    }
}

