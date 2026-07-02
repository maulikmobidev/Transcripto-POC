package com.transcripto.feature.transcriptdetail.presentation

import androidx.compose.runtime.Stable
import com.transcripto.feature.transcripts.presentation.model.SpeakerLineUi

@Stable
data class TranscriptDetailState(
    val transcriptId: String = "",
    val title: String = "",
    val statusLabel: String = "COMPLETE",
    val dateTime: String = "",
    val meetingDuration: String = "",
    val speakerCount: Int = 0,
    val speakerLines: List<SpeakerLineUi> = emptyList(),
    val fullText: String = "",
    val isLoading: Boolean = false,
    val showDeleteDialog: Boolean = false
)

sealed interface TranscriptDetailAction {
    data object OnBackClick      : TranscriptDetailAction
    data object OnDownloadClick  : TranscriptDetailAction
    data object OnDeleteClick    : TranscriptDetailAction
    data object OnShareClick     : TranscriptDetailAction
    data object OnConfirmDelete  : TranscriptDetailAction
    data object OnDismissDeleteDialog : TranscriptDetailAction
}

sealed interface TranscriptDetailEvent {
    data object NavigateBack : TranscriptDetailEvent
    data class DownloadTxt(val fileName: String, val content: String) : TranscriptDetailEvent
    data class ShareTxt(val fileName: String, val content: String) : TranscriptDetailEvent
    data class ShowSnackbar(val message: String) : TranscriptDetailEvent
}
