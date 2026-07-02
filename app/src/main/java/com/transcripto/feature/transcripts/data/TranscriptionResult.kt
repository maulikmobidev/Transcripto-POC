package com.transcripto.feature.transcripts.data

import kotlinx.serialization.Serializable

@Serializable
data class TranscriptionResult(
    val fullText: String,
    val speakerLines: List<SerializableSpeakerLine> = emptyList()
)

@Serializable
data class SerializableSpeakerLine(
    val speakerId: String,
    val displayName: String,
    val initials: String,
    val avatarColorIndex: Int,
    val text: String,
    val startTimeSeconds: Double = 0.0,
    val endTimeSeconds: Double = 0.0
)
