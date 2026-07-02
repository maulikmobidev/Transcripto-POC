package com.transcripto.feature.transcriptdetail.presentation

import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.transcripto.feature.transcripts.presentation.model.SpeakerLineUi
import com.transcripto.ui.theme.*
import com.transcripto.core.util.debouncedClickable
import java.io.File
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.clickable
import androidx.compose.runtime.rememberCoroutineScope
import java.io.OutputStream
import kotlinx.coroutines.launch

private val AvatarPalette = listOf(
    Color(0xFF3B82F6), Color(0xFFF59E0B), Color(0xFF22C55E),
    Color(0xFF8B5CF6), Color(0xFFEC4899)
)

@Composable
fun TranscriptDetailRoot(
    transcriptId: String,
    onNavigateBack: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    viewModel: TranscriptDetailViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                TranscriptDetailEvent.NavigateBack -> onNavigateBack()
                is TranscriptDetailEvent.DownloadTxt -> {
                    val success = saveTxtFile(context, event.fileName, event.content)
                    if (success) {
                        snackbarHostState.showSnackbar("Transcript saved to Downloads")
                    } else {
                        snackbarHostState.showSnackbar("Failed to save transcript")
                    }
                }
                is TranscriptDetailEvent.ShareTxt -> {
                    val file = saveTxtToCache(context, event.fileName, event.content)
                    if (file != null) {
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, event.fileName)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share transcript"))
                    } else {
                        snackbarHostState.showSnackbar("Failed to prepare file for sharing")
                    }
                }
                is TranscriptDetailEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    TranscriptDetailScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onNavigateToHome = onNavigateToHome,
        onNavigateToProfile = onNavigateToProfile,
        onAction = viewModel::onAction
    )
}

private fun saveTxtFile(context: android.content.Context, fileName: String, content: String): Boolean {
    return try {
        val outputStream: OutputStream? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            uri?.let { context.contentResolver.openOutputStream(it) }
        } else {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(downloadsDir, fileName)
            java.io.FileOutputStream(file)
        }
        outputStream?.use { stream ->
            stream.write(content.toByteArray())
            stream.flush()
        }
        outputStream != null
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

private fun saveTxtToCache(context: android.content.Context, fileName: String, content: String): File? {
    return try {
        val cacheDir = File(context.cacheDir, "shared_transcripts")
        cacheDir.mkdirs()
        val file = File(cacheDir, fileName)
        file.writeText(content)
        file
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

@Composable
fun TranscriptDetailScreen(
    state: TranscriptDetailState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNavigateToHome: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onAction: (TranscriptDetailAction) -> Unit
) {
    var selectedSpeaker by remember { mutableStateOf("All") }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollToTopButton by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0
        }
    }
    val speakers = remember(state.speakerLines) {
        listOf("All") + state.speakerLines.map { it.displayName }.distinct()
    }
    val filteredSpeakerLines = remember(state.speakerLines, selectedSpeaker) {
        if (selectedSpeaker == "All") {
            state.speakerLines
        } else {
            state.speakerLines.filter { it.displayName == selectedSpeaker }
        }
    }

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
                TextButton(onClick = { onAction(TranscriptDetailAction.OnConfirmDelete) }) {
                    Text("Yes", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(TranscriptDetailAction.OnDismissDeleteDialog) }) {
                    Text("Cancel", color = TextHeader)
                }
            }
        )
    }

    Scaffold(
        containerColor = NeutralBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = state.title,
                onBack = { onAction(TranscriptDetailAction.OnBackClick) },
                onDelete = { onAction(TranscriptDetailAction.OnDeleteClick) },
                onShare = { onAction(TranscriptDetailAction.OnShareClick) }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                TranscriptsBottomNav(
                    onHomeClick    = onNavigateToHome,
                    onProfileClick = onNavigateToProfile
                )
            }
        },
        floatingActionButton = {
            if (showScrollToTopButton) {
                FloatingActionButton(
                    onClick = {
                        coroutineScope.launch {
                            if (listState.firstVisibleItemIndex > 10) {
                                listState.scrollToItem(10)
                            }
                            listState.animateScrollToItem(0)
                        }
                    },
                    containerColor = Color(0xFFE2E8F0),
                    contentColor = Color.Black,
                    shape = CircleShape,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Scroll to top",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 90.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Card (Matching screenshot design)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFFCCFBF1))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = state.statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Secondary40,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = state.dateTime,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextBody
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = state.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp
                                ),
                                color = TextHeader,
                                lineHeight = 30.sp,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccessTime,
                                        contentDescription = null,
                                        tint = NeutralGray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Duration: ${state.meetingDuration}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextBody
                                    )
                                }
                                
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(NeutralOutline)
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.People,
                                        contentDescription = null,
                                        tint = NeutralGray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${state.speakerCount} Speakers identified",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextBody
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            // Download Button (Indigo capsule button)
                            Button(
                                onClick = { onAction(TranscriptDetailAction.OnDownloadClick) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Primary10,
                                    contentColor = NeutralSurface
                                )
                            ) {
                                Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Download transcript in .txt",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Horizontal Speaker Filter Row (Rounded pills)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Filter:",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = NeutralGray,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                        
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(speakers) { speaker ->
                                val isSelected = speaker == selectedSpeaker
                                val backgroundColor = if (isSelected) Primary10 else Primary99
                                val contentColor = if (isSelected) NeutralSurface else NeutralGray
                                
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(backgroundColor)
                                        .clickable { selectedSpeaker = speaker }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = speaker,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = contentColor
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            itemsIndexed(filteredSpeakerLines, key = { index, line -> "${line.speakerId}_$index" }) { _, line ->
                SpeakerMessage(
                    line = line,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun DetailTopBar(
    title: String,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    Column(modifier = Modifier.statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NeutralBackground)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Primary10)
            }
            Text(
                text = "Transcript Details",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                ),
                color = TextHeader,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            IconButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = "Share", tint = Primary10, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(22.dp))
            }
        }
    }
}

private fun formatTime(seconds: Double): String {
    val totalSecs = seconds.toInt()
    val mins = totalSecs / 60
    val secs = totalSecs % 60
    return String.format(java.util.Locale.getDefault(), "%d:%02d", mins, secs)
}

@Composable
private fun SpeakerMessage(
    line: SpeakerLineUi,
    modifier: Modifier = Modifier
) {
    val avatarColor = AvatarPalette.getOrElse(line.avatarColorIndex) { NeutralGray }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Speaker avatar circle initials
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(avatarColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = line.initials,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = NeutralSurface
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = line.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextHeader
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = line.text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextBody,
                lineHeight = 22.sp
            )

            if (line.startTimeSeconds != null && line.endTimeSeconds != null) {
                val timeRange = "${formatTime(line.startTimeSeconds)} - ${formatTime(line.endTimeSeconds)}"
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = timeRange,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = TextBody,
                        fontWeight = FontWeight.Normal
                    )
                }
            }
        }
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

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun TranscriptDetailScreenPreview() {
    TranscriptoTheme {
        TranscriptDetailScreen(
            state = TranscriptDetailState(
                title = "Product Strategy Synchronized Sync",
                statusLabel = "COMPLETE",
                dateTime = "MAR 14, 2024 • 12:45 PM",
                meetingDuration = "42 minutes",
                speakerCount = 4,
                speakerLines = listOf(
                    SpeakerLineUi("JD", "JOHN DOE", "JD", 0, "Alright everyone, thanks for joining today's sprint planning.", startTimeSeconds = 0.0, endTimeSeconds = 9.73),
                    SpeakerLineUi("SM", "SARAH MILLER", "SM", 1, "John, I've noticed a significant drop in latency.", startTimeSeconds = 9.73, endTimeSeconds = 15.05),
                    SpeakerLineUi("MT", "MARK THOMPSON", "MT", 2, "From an infrastructure standpoint, the scaling group is handling the load perfectly.", startTimeSeconds = 15.05, endTimeSeconds = 45.05),
                )
            ),
            onAction = {}
        )
    }
}

