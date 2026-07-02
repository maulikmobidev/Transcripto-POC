package com.transcripto.feature.transcripts.presentation.model

/**
 * A single speaker turn in a transcript conversation.
 * Used in both the Real-time Snippet (ProcessingScreen) and the full Transcript Detail.
 */
data class SpeakerLineUi(
    val speakerId: String,   // e.g. "S1", "S2", "JD"
    val displayName: String, // e.g. "JOHN DOE" — empty for anonymous speakers during processing
    val initials: String,    // e.g. "JD", "SM", "S1"
    val avatarColorIndex: Int, // 0-4, used to pick from a fixed palette
    val text: String,
    val isLoading: Boolean = false, // true when line is still streaming in
    val startTimeSeconds: Double? = null,
    val endTimeSeconds: Double? = null
)
