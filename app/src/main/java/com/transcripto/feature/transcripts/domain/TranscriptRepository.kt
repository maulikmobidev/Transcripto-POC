package com.transcripto.feature.transcripts.domain

import com.transcripto.core.domain.DataError
import com.transcripto.core.domain.Result
import com.transcripto.feature.transcripts.presentation.model.TranscriptCardUi
import kotlinx.coroutines.flow.Flow

sealed interface TranscriptionState {
    val filePath: String

    data class Progress(override val filePath: String, val percent: Int, val completed: Int, val total: Int) : TranscriptionState
    data class Success(override val filePath: String, val transcriptId: String) : TranscriptionState
    data class Error(override val filePath: String, val error: DataError) : TranscriptionState
}

interface TranscriptRepository {
    val transcriptionState: Flow<TranscriptionState?>
    fun cancelTranscription()
    suspend fun transcribeFile(
        filePath: String,
        fileName: String,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<TranscriptCardUi, DataError>
    fun getTranscriptsFlow(): Flow<List<TranscriptCardUi>>
    suspend fun getTranscriptById(id: String): TranscriptCardUi?
    suspend fun deleteTranscriptById(id: String)
}
