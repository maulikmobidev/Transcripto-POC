package com.transcripto.feature.home.presentation

import androidx.compose.runtime.Stable
import com.transcripto.feature.home.presentation.model.TranscriptUi

@Stable
data class HomeState(
    val userName: String = "User",
    val recentTranscripts: List<TranscriptUi> = emptyList(),
    val totalHoursLabel: String = "0h",
    val accuracyLabel: String = "—",
    val isLoading: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val transcriptToDeleteId: String? = null
)
