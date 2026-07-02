package com.transcripto.feature.transcripts.domain

import com.transcripto.core.domain.DataError
import com.transcripto.core.domain.Result
import com.transcripto.feature.transcripts.data.TranscriptionResult

interface TranscriptRemoteDataSource {
    suspend fun transcribeAudio(
        fileBytes: ByteArray,
        fileName: String,
        filePath: String,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<TranscriptionResult, DataError.Network>
}
