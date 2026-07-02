package com.transcripto.feature.home.presentation.model

/**
 * Status of a transcription job.
 * Used to drive the [StatusChip] colour and label in the UI.
 */
enum class TranscriptStatus {
    COMPLETE,
    PROCESSING,
    FAILED
}

/**
 * UI model for a transcript list item.
 * Suffixed with `Ui` per the android-presentation-mvi skill convention.
 * All fields are pre-formatted strings — no raw domain types leak into the presentation layer.
 */
data class TranscriptUi(
    val id: String,
    val title: String,
    val formattedDate: String,   // e.g. "Oct 24, 2023"
    val duration: String,        // e.g. "42 mins"
    val status: TranscriptStatus
)
