package com.transcripto.feature.transcripts.data

import kotlinx.serialization.Serializable

@Serializable
data class TranscriptDto(
    val transcript: String,
    val request_id: String? = null
)
