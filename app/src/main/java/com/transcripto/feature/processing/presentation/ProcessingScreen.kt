package com.transcripto.feature.processing.presentation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.transcripto.feature.transcripts.presentation.model.SpeakerLineUi
import com.transcripto.ui.theme.*
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.transcripto.R

// Avatar palette — matches what we use in the detail screen
private val AvatarPalette = listOf(
    Color(0xFF3B82F6), // blue  — index 0
    Color(0xFF22C55E), // green — index 1
    Color(0xFFF59E0B), // amber — index 2
    Color(0xFFEC4899), // pink  — index 3
    Color(0xFF8B5CF6)  // purple— index 4
)

// ─── Root ─────────────────────────────────────────────────────────────────────

@Composable
fun ProcessingRoot(
    filePath: String? = null,
    onNavigateToHome: () -> Unit = {},
    onCancelled: () -> Unit = {},
    onNavigateToDetail: (String) -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    viewModel: ProcessingViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(filePath) {
        if (filePath != null) {
            val serviceIntent = Intent(context, TranscriptionService::class.java).apply {
                putExtra("filePath", filePath)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
    }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                ProcessingEvent.NavigateToHome          -> onNavigateToHome()
                ProcessingEvent.Cancelled               -> onCancelled()
                is ProcessingEvent.NavigateToDetail     -> onNavigateToDetail(event.id)
                ProcessingEvent.NavigateToProfile       -> onNavigateToProfile()
            }
        }
    }

    ProcessingScreen(state = state, onAction = viewModel::onAction)
}

// ─── Screen ───────────────────────────────────────────────────────────────────

@Composable
fun ProcessingScreen(
    state: ProcessingState,
    onAction: (ProcessingAction) -> Unit
) {
    if (state.showCancelConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { onAction(ProcessingAction.OnDismissCancelConfirmation) },
            containerColor = NeutralSurface,
            titleContentColor = TextHeader,
            textContentColor = TextBody,
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Error
                )
            },
            title = {
                Text(
                    text = "Cancel Transcription?",
                    fontWeight = FontWeight.Bold,
                    color = TextHeader
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to cancel the current audio transcription process?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextBody
                )
            },
            confirmButton = {
                Button(
                    onClick = { onAction(ProcessingAction.OnConfirmCancel) },
                    colors = ButtonDefaults.buttonColors(containerColor = Error),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Yes, Cancel", color = NeutralSurface)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ProcessingAction.OnDismissCancelConfirmation) }) {
                    Text("No, Keep Going", color = TextHeader)
                }
            }
        )
    }

    if (state.showCreditExhaustedDialog) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = NeutralSurface,
            titleContentColor = TextHeader,
            textContentColor = TextBody,
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Error
                )
            },
            title = {
                Text(
                    text = if (state.isLastKey) "No API Keys Left" else "API Key Exhausted",
                    fontWeight = FontWeight.Bold,
                    color = TextHeader
                )
            },
            text = {
                Text(
                    text = state.creditExhaustedMessage ?: "Your API key has run out of credits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextBody
                )
            },
            confirmButton = {
                if (state.isLastKey) {
                    if (state.isDeveloperMode) {
                        Button(
                            onClick = { onAction(ProcessingAction.OnGoToProfile) },
                            colors = ButtonDefaults.buttonColors(containerColor = Primary10),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Go to Profile", color = NeutralSurface)
                        }
                    } else {
                        Button(
                            onClick = { onAction(ProcessingAction.OnDismissCreditExhausted) },
                            colors = ButtonDefaults.buttonColors(containerColor = Primary10),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("OK", color = NeutralSurface)
                        }
                    }
                } else {
                    Button(
                        onClick = { onAction(ProcessingAction.OnRetryWithNextKey) },
                        colors = ButtonDefaults.buttonColors(containerColor = Primary10),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Try Again", color = NeutralSurface)
                    }
                }
            },
            dismissButton = {
                if (!state.isLastKey || state.isDeveloperMode) {
                    TextButton(onClick = { onAction(ProcessingAction.OnDismissCreditExhausted) }) {
                        Text("Close", color = TextHeader)
                    }
                }
            }
        )
    }

    val animatedSweep by animateFloatAsState(
        targetValue   = state.progressPercent / 100f * 300f,
        animationSpec = tween(durationMillis = 1000),
        label         = "progress_sweep"
    )

    Scaffold(
        containerColor = NeutralBackground,
        topBar = {
            ProcessingTopBar(
                onNotificationsClick = {},
                onProfileClick = { onAction(ProcessingAction.OnGoToProfile) }
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .background(NeutralBackground)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Go to Home Button (Sticky primary)
                Button(
                    onClick  = { onAction(ProcessingAction.OnGoHomeClick) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape    = RoundedCornerShape(50),
                    colors   = ButtonDefaults.buttonColors(containerColor = Primary20, contentColor = NeutralSurface)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Go to Home", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }

                // Cancel Button (Sticky warning)
                OutlinedButton(
                    onClick  = { onAction(ProcessingAction.OnCancelClick) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape    = RoundedCornerShape(50),
                    border   = BorderStroke(1.dp, Error.copy(alpha = 0.5f)),
                    colors   = ButtonDefaults.outlinedButtonColors(contentColor = Error)
                ) {
                    Text("Cancel Process", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {

            // ── Status badge (Redesigned matching screenshot) ─────────────────
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFCCFBF1))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Secondary40))
                Text(
                    text = "GENERATING TRANSCRIPT",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = Secondary40
                )
            }

            // Header titles
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text       = "Processing Your Audio",
                    style      = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color      = TextHeader,
                    textAlign  = TextAlign.Center
                )
                Text(
                    text      = "Our AI is converting speech to text with high precision.",
                    style     = MaterialTheme.typography.bodyMedium,
                    color     = TextBody,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            // ── Circular progress card ────────────────────────────────────────
            Card(
                modifier  = Modifier.fillMaxWidth(),
                shape     = RoundedCornerShape(28.dp),
                colors    = CardDefaults.cardColors(containerColor = NeutralSurface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(
                    modifier            = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Box(
                        modifier         = Modifier.size(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 14.dp.toPx()
                            val padding     = strokeWidth / 2
                            val arcSize     = Size(size.width - strokeWidth, size.height - strokeWidth)
                            val topLeft     = Offset(padding, padding)

                            // Track (background arc)
                            drawArc(
                                color      = NeutralOutline,
                                startAngle = 120f,
                                sweepAngle = 300f,
                                useCenter  = false,
                                topLeft    = topLeft,
                                size       = arcSize,
                                style      = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            // Progress arc with premium indigo-to-teal gradient sweep
                            val gradient = Brush.linearGradient(
                                colors = listOf(Secondary40, Primary10)
                            )
                            drawArc(
                                brush      = gradient,
                                startAngle = 120f,
                                sweepAngle = animatedSweep,
                                useCenter  = false,
                                topLeft    = topLeft,
                                size       = arcSize,
                                style      = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }

                        // Percentage label
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text       = "${state.progressPercent}%",
                                style      = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp
                                ),
                                color      = Primary10
                            )
                            Text(
                                text  = "COMPLETE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = NeutralGray,
                                letterSpacing = 1.sp
                            )
                        }
                    }

                    // Circular step tracker
                    ProcessingStepTabs(currentStep = state.currentStep)
                }
            }

            // ── File Info cards (Redesigned metadata list cards) ─────────────
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoCard(
                    badgeColor = Primary99,
                    icon = Icons.AutoMirrored.Filled.Article,
                    iconTint = Primary10,
                    title = state.fileName,
                    subtitle = "Audio File",
                    rightIcon = Icons.Default.MoreVert
                )

                InfoCard(
                    badgeColor = Secondary90,
                    icon = Icons.Default.AccessTime,
                    iconTint = Secondary40,
                    title = state.duration,
                    subtitle = "Duration",
                    rightIcon = Icons.Default.Timer
                )
            }

            // ── Real-time snippet card (Live Preview Section) ─────────────────
            if (state.snippetLines.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "LIVE PREVIEW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = NeutralGray,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Card(
                        modifier  = Modifier.fillMaxWidth(),
                        shape     = RoundedCornerShape(24.dp),
                        colors    = CardDefaults.cardColors(containerColor = NeutralSurface),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    val strokeWidth = 1.5.dp.toPx()
                                    drawRoundRect(
                                        color = NeutralOutline,
                                        style = Stroke(
                                            width = strokeWidth,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                                        ),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx())
                                    )
                                }
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            state.snippetLines.forEach { line ->
                                SnippetLine(line = line)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// ─── Sub-components ───────────────────────────────────────────────────────────

@Composable
private fun ProcessingTopBar(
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_transcripto_app),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "Transcript Processing",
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
private fun ProcessingStepTabs(currentStep: ProcessingStep) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Step 1: Uploading
        val uploadCompleted = currentStep.ordinal > ProcessingStep.UPLOADING.ordinal
        val uploadActive = currentStep == ProcessingStep.UPLOADING
        StepItem(
            label = "Uploading",
            completed = uploadCompleted,
            active = uploadActive,
            activeIcon = Icons.Default.Sync,
            inactiveIcon = Icons.Default.UploadFile
        )

        // Line 1-2
        DividerLine(active = uploadCompleted)

        // Step 2: Transcribing
        val transcribingCompleted = currentStep.ordinal > ProcessingStep.ANALYZING.ordinal
        val transcribingActive = currentStep == ProcessingStep.ANALYZING
        StepItem(
            label = "Transcribing",
            completed = transcribingCompleted,
            active = transcribingActive,
            activeIcon = Icons.Default.Sync,
            inactiveIcon = Icons.Default.Description
        )

        // Line 2-3
        DividerLine(active = transcribingCompleted)

        // Step 3: Diarizing
        val diarizingCompleted = false
        val diarizingActive = currentStep == ProcessingStep.FINALIZING
        StepItem(
            label = "Diarizing",
            completed = diarizingCompleted,
            active = diarizingActive,
            activeIcon = Icons.Default.Sync,
            inactiveIcon = Icons.Default.People
        )
    }
}

@Composable
private fun RowScope.StepItem(
    label: String,
    completed: Boolean,
    active: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f)
    ) {
        val (bgColor, tintColor) = when {
            completed -> Pair(Color(0xFFCCFBF1), Secondary40)
            active -> Pair(Primary90, Primary10)
            else -> Pair(NeutralVariant, NeutralGray)
        }
        
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            if (completed) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Secondary40,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = if (active) activeIcon else inactiveIcon,
                    contentDescription = null,
                    tint = tintColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active || completed) FontWeight.Bold else FontWeight.Normal,
                fontSize = 11.sp
            ),
            color = if (active || completed) Secondary40 else NeutralGray
        )
    }
}

@Composable
private fun DividerLine(active: Boolean) {
    Box(
        modifier = Modifier
            .width(36.dp)
            .height(2.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(if (active) Secondary40 else NeutralOutline)
    )
}

@Composable
private fun InfoCard(
    badgeColor: Color,
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    rightIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier  = modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(20.dp),
        colors    = CardDefaults.cardColors(containerColor = NeutralSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier          = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = TextHeader)
                Spacer(modifier = Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextBody)
            }
            if (rightIcon != null) {
                Icon(rightIcon, contentDescription = null, tint = NeutralGray, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SnippetLine(line: SpeakerLineUi) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Speaker initials avatar
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(AvatarPalette.getOrElse(line.avatarColorIndex) { Secondary40 }),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = line.initials,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = NeutralSurface
            )
        }
        
        // Text bubble (light purple/violet background)
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Primary99)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (line.isLoading) {
                Text(
                    text = "AI transcribing...",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                    color = TextBody
                )
            } else {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextBody
                )
            }
        }
    }
}

// ─── Preview ──────────────────────────────────────────────────────────────────

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProcessingScreenPreview() {
    TranscriptoTheme {
        ProcessingScreen(
            state = ProcessingState(
                fileName        = "quarterly_planning.mp3",
                duration        = "42 minutes",
                progressPercent = 85,
                currentStep     = ProcessingStep.ANALYZING,
                snippetLines    = listOf(
                    SpeakerLineUi("JD", "JOHN DOE", "JD", 0, "Welcome everyone to our Q3 planning session. Let's look at the growth metrics."),
                    SpeakerLineUi("SM", "SARAH MILLER", "SM", 1, "Sarah here, I've noticed a significant increase in user retention since June..."),
                    SpeakerLineUi("JD", "JOHN DOE", "JD", 0, "", isLoading = true)
                )
            ),
            onAction = {}
        )
    }
}

