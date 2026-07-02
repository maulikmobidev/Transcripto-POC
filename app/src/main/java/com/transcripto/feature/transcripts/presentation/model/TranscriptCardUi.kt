package com.transcripto.feature.transcripts.presentation.model

/** Quality tier label shown on transcript cards. */
enum class TranscriptAccuracy { HIGH, STANDARD }

/**
 * UI model for a transcript list card.
 * Two visual variants:
 *  - [isFeatured] = false → standard white card
 *  - [isFeatured] = true  → dark hero card with [featuredLabel] + [description]
 */
data class TranscriptCardUi(
    val id: String,
    val title: String,
    val date: String,           // e.g. "October 24, 2023"
    val duration: String,       // e.g. "42:15"
    val speakerCount: Int,
    val accuracy: TranscriptAccuracy,
    val isCompleted: Boolean,
    val isFeatured: Boolean = false,
    val featuredLabel: String? = null,   // e.g. "LATEST TRANSCRIPT"
    val description: String? = null,     // subtitle shown only on featured cards
    val fullText: String = "",           // real speech-to-text output
    val speakerLinesJson: String = ""    // JSON-serialized speaker lines for diarized display
)
