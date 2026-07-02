package com.transcripto.feature.transcripts.presentation

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import java.io.File
import com.transcripto.feature.transcripts.presentation.model.TranscriptAccuracy
import com.transcripto.feature.transcripts.presentation.model.TranscriptCardUi
import com.transcripto.ui.theme.*
import com.transcripto.ui.components.CommonTranscriptCard
import com.transcripto.core.util.debouncedClickable
import com.transcripto.core.data.AudioDurationHelper
import kotlinx.coroutines.launch
import com.transcripto.R

// ─── Root ─────────────────────────────────────────────────────────────────────

@Composable
fun TranscriptsRoot(
    onNavigateToDetail: (String) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToUpload: (String?) -> Unit = {},
    viewModel: TranscriptsViewModel = hiltViewModel()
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
            val nameIndex = cursor?.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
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

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is TranscriptsEvent.NavigateToDetail  -> onNavigateToDetail(event.id)
                TranscriptsEvent.NavigateToHome       -> onNavigateToHome()
                TranscriptsEvent.NavigateToProfile    -> onNavigateToProfile()
                TranscriptsEvent.NavigateToUpload     -> audioLauncher.launch(arrayOf("audio/*", "video/mp4", "video/webm"))
                is TranscriptsEvent.ShowSnackbar      -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    TranscriptsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction
    )
}

// ─── Screen ───────────────────────────────────────────────────────────────────

@Composable
fun TranscriptsScreen(
    state: TranscriptsState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onAction: (TranscriptsAction) -> Unit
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
                    onClick = { state.transcriptToDeleteId?.let { onAction(TranscriptsAction.OnConfirmDelete(it)) } }
                ) {
                    Text("Yes", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onAction(TranscriptsAction.OnDismissDeleteDialog) }
                ) {
                    Text("Cancel", color = TextHeader)
                }
            }
        )
    }

    if (state.showFilterBottomSheet) {
        TranscriptsFilterBottomSheet(
            state = state,
            onDismiss = { onAction(TranscriptsAction.OnDismissFilters) },
            onApply = { speaker, duration, accuracy, date, start, end ->
                onAction(TranscriptsAction.OnApplyFilters(speaker, duration, accuracy, date, start, end))
            },
            onReset = { onAction(TranscriptsAction.OnResetFilters) }
        )
    }

    Scaffold(
        containerColor = NeutralBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TranscriptsTopBar()
        },
        floatingActionButton = {
            if (state.allTranscripts.isNotEmpty()) {
                FloatingActionButton(
                    onClick            = { onAction(TranscriptsAction.OnAddClick) },
                    containerColor     = Secondary80,
                    contentColor       = Primary10,
                    shape              = CircleShape,
                    modifier           = Modifier.size(56.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New transcript", modifier = Modifier.size(28.dp))
                }
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                TranscriptsBottomNav(
                    onHomeClick    = { onAction(TranscriptsAction.OnHomeTabClick) },
                    onProfileClick = { onAction(TranscriptsAction.OnProfileTabClick) }
                )
            }
        }
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Secondary40)
            }
        } else if (state.allTranscripts.isEmpty()) {
            TranscriptsEmptyState(
                onUploadClick = { onAction(TranscriptsAction.OnAddClick) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                // ── Search bar ────────────────────────────────────────────────────
                item {
                    SearchBar(
                        query    = state.searchQuery,
                        onQuery  = { onAction(TranscriptsAction.OnSearchQueryChange(it)) },
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 12.dp, bottom = 4.dp)
                    )
                }

                // ── List header ───────────────────────────────────────────────────
                val hasActiveFilters = state.selectedSpeakerFilter != SpeakerFilter.ALL ||
                        state.selectedDurationFilter != DurationFilter.ALL ||
                        state.selectedAccuracyFilter != AccuracyFilter.ALL ||
                        state.selectedDateFilter != DateFilter.ALL ||
                        state.startDateMillis != null ||
                        state.endDateMillis != null

                item {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Text(
                            text       = "Transcripts",
                            style      = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp
                            ),
                            color      = TextHeader
                        )

                        Button(
                            onClick = { onAction(TranscriptsAction.OnFiltersClick) },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Primary10),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasActiveFilters) Primary90 else Color.White,
                                contentColor = Primary10
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector        = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint               = Primary10,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text  = if (hasActiveFilters) "Filters (Active)" else "Filters",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextHeader
                            )
                        }
                    }
                }

                if (state.filteredTranscripts.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 60.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top
                        ) {
                            EmptyStateIllustration()

                            Spacer(modifier = Modifier.height(20.dp))

                            val emptyTitle = when {
                                state.searchQuery.isNotEmpty() -> "No Results Found"
                                hasActiveFilters -> "No Matching Transcripts"
                                else -> "No Transcripts Yet"
                            }
                            Text(
                                text = emptyTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextHeader,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            val emptyMessage = when {
                                state.searchQuery.isNotEmpty() -> "No results found for \"${state.searchQuery}\". Try a different search term."
                                hasActiveFilters -> "No transcripts match the selected filters. Try adjusting or resetting your filters."
                                else -> "Upload your first audio file or voice recording to see transcripts appear here."
                            }
                            Text(
                                text = emptyMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextBody,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp),
                                lineHeight = 22.sp
                            )
                        }
                    }
                } else {
                    // ── Transcript cards ──────────────────────────────────────────────
                    items(state.filteredTranscripts, key = { it.id }) { card ->
                        if (card.isFeatured) {
                            FeaturedTranscriptCard(
                                card     = card,
                                onClick  = { onAction(TranscriptsAction.OnTranscriptClick(card.id)) },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 14.dp)
                            )
                        } else {
                            val (statusLabel, statusBgColor, statusTextColor) = when (card.accuracy) {
                                TranscriptAccuracy.HIGH -> Triple("COMPLETE", Color(0xFFCCFBF1), Color(0xFF0F766E))
                                TranscriptAccuracy.STANDARD -> Triple("PROCESSING", Color(0xFFE0E7FF), Primary10)
                            }
                            CommonTranscriptCard(
                                title = card.title,
                                date = card.date,
                                duration = card.duration,
                                statusLabel = statusLabel,
                                statusBgColor = statusBgColor,
                                statusTextColor = statusTextColor,
                                onClick = { onAction(TranscriptsAction.OnTranscriptClick(card.id)) },
                                onDeleteClick = { onAction(TranscriptsAction.OnDeleteClick(card.id)) },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Components ───────────────────────────────────────────────────────────────

@Composable
private fun TranscriptsTopBar() {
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
                    text = "Transcripto",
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
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value           = query,
        onValueChange   = onQuery,
        modifier        = modifier.fillMaxWidth(),
        placeholder     = {
            Text(
                "Search transcripts by title or date...",
                style = MaterialTheme.typography.bodyMedium,
                color = NeutralGray
            )
        },
        leadingIcon     = {
            Icon(Icons.Default.Search, contentDescription = null, tint = NeutralGray, modifier = Modifier.size(20.dp))
        },
        singleLine      = true,
        shape           = RoundedCornerShape(50),
        colors          = OutlinedTextFieldDefaults.colors(
            focusedContainerColor   = NeutralSurface,
            unfocusedContainerColor = NeutralSurface,
            focusedBorderColor      = Primary10,
            unfocusedBorderColor    = NeutralOutline
        )
    )
}

@Composable
private fun TranscriptsEmptyState(
    onUploadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.weight(0.2f))

        // Center Content Block
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.weight(1f)
        ) {
            EmptyStateIllustration()

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "No Transcripts Yet",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                ),
                color = TextHeader,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Upload your first audio file or voice recording to see professional AI-powered transcripts appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextBody,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
                lineHeight = 22.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Upload Button
            Button(
                onClick = onUploadClick,
                modifier = Modifier.height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Primary10,
                    contentColor = NeutralSurface
                ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AddCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Upload New Audio",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Pro Tip Card at Bottom
        ProTipCard(
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun EmptyStateIllustration() {
    Box(
        modifier = Modifier.size(160.dp),
        contentAlignment = Alignment.Center
    ) {
        // Soft background glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.04f }
                .background(Primary10, shape = CircleShape)
        )
        // Main white circle card
        Card(
            shape = CircleShape,
            colors = CardDefaults.cardColors(containerColor = NeutralSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.size(120.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                // Background overlapping circular elements in light blue
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .offset(x = 10.dp, y = 10.dp)
                        .clip(CircleShape)
                        .background(Primary90.copy(alpha = 0.5f))
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .offset(x = (-16).dp, y = (-16).dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primary90.copy(alpha = 0.3f))
                )
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = Primary10,
                    modifier = Modifier.size(56.dp)
                )
            }
        }
    }
}

@Composable
private fun ProTipCard(modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9).copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, NeutralVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lightbulb,
                contentDescription = null,
                tint = Secondary40,
                modifier = Modifier.size(24.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pro Tip",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextHeader
                )
                Text(
                    text = "You can also record live meetings directly from the mobile app for instant transcription.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeutralGray,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun FeaturedTranscriptCard(
    card: TranscriptCardUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "featured_scale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Background Watermark on top-right
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Article,
                contentDescription = null,
                tint = Primary10.copy(alpha = 0.05f),
                modifier = Modifier
                    .size(120.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 16.dp, y = (-12).dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Secondary90)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text       = card.featuredLabel ?: "RECOMMENDED",
                            style      = MaterialTheme.typography.labelSmall,
                            color      = Secondary40,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }

                    Text(
                        text = "•  ${card.duration}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextBody
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text       = card.title,
                    style      = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color      = TextHeader,
                )
                
                card.description?.let { desc ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextBody,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Play circle button
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Primary10)
                            .clickable { onClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Share button
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(1.dp, NeutralOutline, CircleShape)
                            .clickable { /* share action */ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share",
                            tint = NeutralGray,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccuracyChip(accuracy: TranscriptAccuracy) {
    val (label, bg, text) = when (accuracy) {
        TranscriptAccuracy.HIGH     -> Triple("COMPLETE", Color(0xFFCCFBF1), Color(0xFF0F766E))
        TranscriptAccuracy.STANDARD -> Triple("PROCESSING", Color(0xFFE0E7FF), Primary10)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = text,
            letterSpacing = 0.3.sp
        )
    }
}

@Composable
private fun TranscriptsBottomNav(
    onHomeClick: () -> Unit,
    onProfileClick: () -> Unit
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
                Triple(Icons.Default.Description, "Transcripts", true),
                Triple(Icons.Default.Person,      "Profile",     false),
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
                                "Profile" -> onProfileClick()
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

// ─── Previews ──────────────────────────────────────────────────────────────────

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun TranscriptsScreenPreview() {
    TranscriptoTheme {
        TranscriptsScreen(
            state = TranscriptsState(
                filteredTranscripts = listOf(
                    TranscriptCardUi("1", "Project Alpha Sync", "Yesterday, 4:15 PM", "12:45", 4, TranscriptAccuracy.HIGH, true),
                    TranscriptCardUi("2", "User Interview #102", "Oct 24, 2023", "45:10", 2, TranscriptAccuracy.HIGH, true),
                    TranscriptCardUi("3", "Executive Board Meeting Q3", "Oct 20", "24 mins", 0, TranscriptAccuracy.HIGH, true,
                        isFeatured = true, featuredLabel = "RECOMMENDED",
                        description = "Discussion regarding global expansion strategies, infrastructure scaling, and th..."),
                    TranscriptCardUi("4", "AI Ethics Lecture", "Oct 22, 2023", "1:24:00", 3, TranscriptAccuracy.STANDARD, true),
                )
            ),
            onAction = {}
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun TranscriptsScreenEmptyPreview() {
    TranscriptoTheme {
        TranscriptsScreen(
            state = TranscriptsState(
                allTranscripts = emptyList(),
                filteredTranscripts = emptyList()
            ),
            onAction = {}
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TranscriptsFilterBottomSheet(
    state: TranscriptsState,
    onDismiss: () -> Unit,
    onApply: (SpeakerFilter, DurationFilter, AccuracyFilter, DateFilter, Long?, Long?) -> Unit,
    onReset: () -> Unit
) {
    var tempSpeaker by remember { mutableStateOf(state.selectedSpeakerFilter) }
    var tempDuration by remember { mutableStateOf(state.selectedDurationFilter) }
    var tempAccuracy by remember { mutableStateOf(state.selectedAccuracyFilter) }
    var tempDate by remember { mutableStateOf(state.selectedDateFilter) }

    // Custom date states
    var startDateVal by remember { mutableStateOf(state.startDateMillis) }
    var endDateVal by remember { mutableStateOf(state.endDateMillis) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val isDateRangeInvalid = startDateVal != null && endDateVal != null && startDateVal!! > endDateVal!!

    val startText = startDateVal?.let {
        java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).format(java.util.Date(it))
    } ?: "mm/dd/yyyy"

    val endText = endDateVal?.let {
        java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).format(java.util.Date(it))
    } ?: "mm/dd/yyyy"

    val customDatePickerColors = DatePickerDefaults.colors(
        containerColor = NeutralSurface,
        titleContentColor = TextBody,
        headlineContentColor = TextHeader,
        weekdayContentColor = TextBody,
        subheadContentColor = TextBody,
        navigationContentColor = TextHeader,
        yearContentColor = TextHeader,
        disabledYearContentColor = TextBody.copy(alpha = 0.38f),
        currentYearContentColor = Secondary40,
        selectedYearContentColor = NeutralSurface,
        selectedYearContainerColor = Secondary40,
        dayContentColor = TextHeader,
        disabledDayContentColor = TextBody.copy(alpha = 0.38f),
        selectedDayContentColor = NeutralSurface,
        disabledSelectedDayContentColor = NeutralSurface.copy(alpha = 0.38f),
        selectedDayContainerColor = Secondary40,
        disabledSelectedDayContainerColor = Secondary40.copy(alpha = 0.38f),
        todayContentColor = Secondary40,
        todayDateBorderColor = Secondary40,
        dayInSelectionRangeContentColor = TextHeader,
        dayInSelectionRangeContainerColor = Secondary40.copy(alpha = 0.12f)
    )

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = startDateVal ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        startDateVal = datePickerState.selectedDateMillis
                        showStartDatePicker = false
                    }
                ) {
                    Text("OK", color = TextHeader, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("Cancel", color = TextHeader)
                }
            },
            colors = DatePickerDefaults.colors(containerColor = NeutralSurface)
        ) {
            DatePicker(state = datePickerState, colors = customDatePickerColors)
        }
    }

    if (showEndDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = endDateVal ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endDateVal = datePickerState.selectedDateMillis
                        showEndDatePicker = false
                    }
                ) {
                    Text("OK", color = TextHeader, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text("Cancel", color = TextHeader)
                }
            },
            colors = DatePickerDefaults.colors(containerColor = NeutralSurface)
        ) {
            DatePicker(state = datePickerState, colors = customDatePickerColors)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NeutralSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter Transcripts",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextHeader
                )
            }

            // Speaker Count
            FilterCategory(title = "Speaker") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterOptionChip(
                        label = "All",
                        selected = tempSpeaker == SpeakerFilter.ALL,
                        onClick = { tempSpeaker = SpeakerFilter.ALL }
                    )
                    FilterOptionChip(
                        label = "Single Speaker",
                        selected = tempSpeaker == SpeakerFilter.SINGLE,
                        onClick = { tempSpeaker = SpeakerFilter.SINGLE }
                    )
                    FilterOptionChip(
                        label = "Multi Speaker",
                        selected = tempSpeaker == SpeakerFilter.MULTIPLE,
                        onClick = { tempSpeaker = SpeakerFilter.MULTIPLE }
                    )
                }
            }

            // Audio Duration
            FilterCategory(title = "Duration") {
                var expanded by remember { mutableStateOf(false) }
                val currentText = when (tempDuration) {
                    DurationFilter.ALL -> "Any length"
                    DurationFilter.SHORT -> "< 5 min"
                    DurationFilter.MEDIUM -> "5-15 min"
                    DurationFilter.LONG -> "> 15 min"
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, NeutralOutline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = NeutralVariant,
                            contentColor = Primary10
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(currentText, style = MaterialTheme.typography.bodyMedium, color = TextHeader)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = NeutralGray)
                        }
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth(0.9f).background(NeutralSurface)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Any length") },
                            onClick = { tempDuration = DurationFilter.ALL; expanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("< 5 min") },
                            onClick = { tempDuration = DurationFilter.SHORT; expanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("5-15 min") },
                            onClick = { tempDuration = DurationFilter.MEDIUM; expanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("> 15 min") },
                            onClick = { tempDuration = DurationFilter.LONG; expanded = false }
                        )
                    }
                }
            }

            // Accuracy Level
            FilterCategory(title = "Accuracy Level") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterOptionChip(
                        label = "All",
                        selected = tempAccuracy == AccuracyFilter.ALL,
                        onClick = { tempAccuracy = AccuracyFilter.ALL }
                    )
                    FilterOptionChip(
                        label = "High (95%+)",
                        selected = tempAccuracy == AccuracyFilter.HIGH,
                        onClick = { tempAccuracy = AccuracyFilter.HIGH }
                    )
                    FilterOptionChip(
                        label = "Standard",
                        selected = tempAccuracy == AccuracyFilter.STANDARD,
                        onClick = { tempAccuracy = AccuracyFilter.STANDARD }
                    )
                }
            }

            // Date Recorded
            FilterCategory(title = "Date Recorded") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Start date box
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NeutralVariant)
                            .border(1.dp, if (isDateRangeInvalid) Error else NeutralOutline, RoundedCornerShape(12.dp))
                            .clickable { showStartDatePicker = true }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(startText, color = if (startDateVal != null) TextHeader else TextBody, style = MaterialTheme.typography.bodyMedium)
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = NeutralGray, modifier = Modifier.size(16.dp))
                        }
                    }

                    Text("to", color = TextBody, style = MaterialTheme.typography.bodyMedium)

                    // End date box
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NeutralVariant)
                            .border(1.dp, if (isDateRangeInvalid) Error else NeutralOutline, RoundedCornerShape(12.dp))
                            .clickable { showEndDatePicker = true }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(endText, color = if (endDateVal != null) TextHeader else TextBody, style = MaterialTheme.typography.bodyMedium)
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = NeutralGray, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (isDateRangeInvalid) {
                    Text(
                        text = "Start date cannot be after end date.",
                        color = Error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action row: Reset & Apply
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    startDateVal = null
                    endDateVal = null
                    onReset()
                }) {
                    Text("Reset Filters", color = TextBody, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }

                Button(
                    onClick = { onApply(tempSpeaker, tempDuration, tempAccuracy, tempDate, startDateVal, endDateVal) },
                    enabled = !isDateRangeInvalid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Primary10,
                        disabledContainerColor = Primary10.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(48.dp).width(160.dp)
                ) {
                    Text("Apply Filters", color = NeutralSurface, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FilterCategory(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = TextHeader
        )
        content()
    }
}

@Composable
private fun FilterOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) Primary10 else NeutralSurface
    val textColor = if (selected) NeutralSurface else TextBody
    val borderStroke = if (selected) null else BorderStroke(1.dp, NeutralOutline)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = borderStroke,
        modifier = Modifier.height(38.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

