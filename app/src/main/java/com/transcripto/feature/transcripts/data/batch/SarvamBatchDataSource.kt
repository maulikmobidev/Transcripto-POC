package com.transcripto.feature.transcripts.data.batch

import android.util.Log
import com.transcripto.core.apikey.ApiKeyManager
import com.transcripto.core.data.AppJson
import com.transcripto.core.data.safeCall
import com.transcripto.core.domain.DataError
import com.transcripto.core.domain.Result
import com.transcripto.feature.transcripts.data.SerializableSpeakerLine
import com.transcripto.feature.transcripts.data.TranscriptionResult
import com.transcripto.feature.transcripts.domain.TranscriptRemoteDataSource
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext

class SarvamBatchDataSource @Inject constructor(
    private val httpClient: HttpClient,
    @ApplicationContext private val context: Context,
    private val apiKeyManager: ApiKeyManager
) : TranscriptRemoteDataSource {

    companion object {
        private const val TAG = "SarvamBatchDataSource"
        private const val BASE_URL = "https://api.sarvam.ai/speech-to-text/job/v1"
        private const val POLL_DELAY_MS = 10000L
    }

    private val lenientJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val requestJson = kotlinx.serialization.json.Json {
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun transcribeAudio(
        fileBytes: ByteArray,
        fileName: String,
        filePath: String,
        onProgress: (completed: Int, total: Int) -> Unit
    ): Result<TranscriptionResult, DataError.Network> = withContext(Dispatchers.IO) {

        Log.d(TAG, "Starting batch transcription for: $fileName (${fileBytes.size} bytes)")
        onProgress(0, 100)

        val apiKey = apiKeyManager.getCurrentKey()
        if (apiKey.isBlank()) {
            Log.e(TAG, "No API key available")
            return@withContext Result.Error(DataError.Network.UNAUTHORIZED)
        }

        // Step 1: Initiate batch job
        onProgress(5, 100)
        val initiateResult = initiateJob(apiKey)
        val jobId = when (initiateResult) {
            is Result.Error -> return@withContext Result.Error(initiateResult.error)
            is Result.Success -> initiateResult.data.jobId
        }
        Log.d(TAG, "Job created: $jobId")

        // Step 2: Get presigned upload URL for the original file
        onProgress(10, 100)
        val uploadResponse = when (val result = getUploadUrls(jobId, listOf(fileName), apiKey)) {
            is Result.Error -> return@withContext Result.Error(result.error)
            is Result.Success -> result.data
        }
        val signedUrl = uploadResponse.uploadUrls[fileName]?.fileUrl
            ?: return@withContext Result.Error(DataError.Network.UNKNOWN)
        Log.d(TAG, "Got presigned URL for: $fileName")

        // Step 3: Upload original file to presigned URL
        onProgress(20, 100)
        when (val result = uploadToPresignedUrl(signedUrl, fileBytes, fileName)) {
            is Result.Error -> return@withContext Result.Error(result.error)
            is Result.Success -> { /* continue */ }
        }
        Log.d(TAG, "File uploaded successfully")

        // Step 4: Start the job
        onProgress(70, 100)
        when (val result = startJob(jobId, apiKey)) {
            is Result.Error -> return@withContext Result.Error(result.error)
            is Result.Success -> { /* continue */ }
        }
        Log.d(TAG, "Job started")

        // Step 5: Poll status until completed
        var lastStatus: JobStatusResponse? = null
        var attempt = 0
        while (true) {
            attempt++
            delay(POLL_DELAY_MS)
            
            // Progress climbs from 70% towards 95% asymptotically
            val percent = 70 + (25 * (1.0 - Math.pow(0.98, attempt.toDouble()))).toInt()
            onProgress(percent, 100)

            when (val result = getJobStatus(jobId, apiKey)) {
                is Result.Error -> return@withContext Result.Error(result.error)
                is Result.Success -> {
                    val status = result.data
                    lastStatus = status
                    Log.d(TAG, "Poll $attempt: state=${status.jobState}, " +
                            "completed=${status.successfulFilesCount}/${status.totalFiles}")

                    when (status.jobState) {
                        "Completed" -> break
                        "Failed" -> {
                            Log.e(TAG, "Job failed: ${status.errorMessage}")
                            return@withContext Result.Error(DataError.Network.UNKNOWN)
                        }
                        else -> { /* continue polling */ }
                    }
                }
            }
        }

        // Step 6: Collect output filenames from job details
        val outputFiles = lastStatus?.jobDetails
            ?.flatMap { it.outputs }
            ?.map { it.fileName }
            ?: emptyList()

        if (outputFiles.isEmpty()) {
            Log.e(TAG, "No output files found in job details")
            return@withContext Result.Error(DataError.Network.UNKNOWN)
        }
        Log.d(TAG, "Output files: $outputFiles")

        // Step 7: Get presigned download URLs
        onProgress(95, 100)
        val downloadResponse = when (val result = downloadResults(jobId, outputFiles, apiKey)) {
            is Result.Error -> return@withContext Result.Error(result.error)
            is Result.Success -> result.data
        }
        Log.d(TAG, "Got ${downloadResponse.downloadUrls.size} download URL(s)")

        // Step 8: Fetch and parse each output file
        val allEntries = mutableListOf<TranscriptEntry>()
        for ((fileName, signedUrl) in downloadResponse.downloadUrls) {
            when (val result = fetchOutputContent(signedUrl.fileUrl)) {
                is Result.Error -> return@withContext Result.Error(result.error)
                is Result.Success -> {
                    Log.d(TAG, "Output file '$fileName' (${result.data.length} chars)")
                    val transcript = parseDiarizedTranscript(result.data)
                    Log.d(TAG, "Parsed ${transcript.entries.size} entries from '$fileName'")
                    allEntries.addAll(transcript.entries)
                }
            }
        }

        allEntries.sortBy { it.startTimeSeconds }

        if (allEntries.isEmpty()) {
            Log.w(TAG, "No transcript entries found")
            return@withContext Result.Error(DataError.Network.UNKNOWN)
        }

        // Step 9: Build speaker lines from entries
        val speakerLines = buildSpeakerLines(allEntries)
        val fullText = speakerLines.joinToString(" ") { it.text }

        Log.d(TAG, "Done: ${speakerLines.size} speaker lines, ${allEntries.size} entries")
        onProgress(100, 100)
        return@withContext Result.Success(TranscriptionResult(fullText, speakerLines))
    }

    // ─── API calls ─────────────────────────────────────────────────────────────

    private suspend fun initiateJob(apiKey: String): Result<JobInitResponse, DataError.Network> {
        val request = JobInitRequest(
            jobParameters = JobParameters(
                withDiarization = true,
                numSpeakers = null
            )
        )
        return safeCall {
            httpClient.post("$BASE_URL") {
                header("api-subscription-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestJson.encodeToString(JobInitRequest.serializer(), request))
            }
        }
    }

    private suspend fun getUploadUrls(
        jobId: String,
        fileNames: List<String>,
        apiKey: String
    ): Result<UploadFilesResponse, DataError.Network> {
        val request = FilesRequest(jobId = jobId, files = fileNames)
        Log.d(TAG, "Requesting upload URLs for ${fileNames.size} file(s): job_id=$jobId")
        val result = safeCall<UploadFilesResponse> {
            httpClient.post("$BASE_URL/upload-files") {
                header("api-subscription-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestJson.encodeToString(FilesRequest.serializer(), request))
            }
        }
        if (result is Result.Success) {
            Log.d(TAG, "Upload URLs response: jobState=${result.data.jobState}, " +
                    "container=${result.data.storageContainerType}, " +
                    "urlCount=${result.data.uploadUrls.size}")
            for ((name, details) in result.data.uploadUrls) {
                Log.d(TAG, "  URL for '$name': ${details.fileUrl.take(80)}...")
            }
        }
        return result
    }

    private suspend fun uploadToPresignedUrl(
        presignedUrl: String,
        audioBytes: ByteArray,
        fileName: String
    ): Result<Unit, DataError.Network> = withContext(Dispatchers.IO) {
        try {
            val contentType = when {
                fileName.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
                fileName.endsWith(".wav", ignoreCase = true) -> "audio/wav"
                fileName.endsWith(".m4a", ignoreCase = true) -> "audio/mp4"
                fileName.endsWith(".mp4", ignoreCase = true) -> "audio/mp4"
                fileName.endsWith(".ogg", ignoreCase = true) -> "audio/ogg"
                fileName.endsWith(".flac", ignoreCase = true) -> "audio/flac"
                fileName.endsWith(".webm", ignoreCase = true) -> "audio/webm"
                fileName.endsWith(".opus", ignoreCase = true) -> "audio/opus"
                fileName.endsWith(".aac", ignoreCase = true) -> "audio/aac"
                fileName.endsWith(".amr", ignoreCase = true) -> "audio/amr"
                fileName.endsWith(".wma", ignoreCase = true) -> "audio/x-ms-wma"
                else -> "application/octet-stream"
            }

            val url = java.net.URL(presignedUrl)
            val connection = url.openConnection() as java.net.HttpURLConnection
            connection.requestMethod = "PUT"
            connection.doOutput = true
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("x-ms-blob-type", "BlockBlob")
            connection.setRequestProperty("Content-Type", contentType)

            val outputStream = connection.outputStream
            outputStream.write(audioBytes)
            outputStream.flush()
            outputStream.close()

            val status = connection.responseCode
            val responseBody = try {
                connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: Exception) {
                try {
                    connection.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                } catch (_: Exception) {
                    ""
                }
            }
            connection.disconnect()

            Log.d(TAG, "Upload PUT response: $status, body=$responseBody")

            if (status in 200..299) {
                Result.Success(Unit)
            } else {
                Log.e(TAG, "Upload PUT failed: $status $responseBody")
                Result.Error(DataError.Network.UNKNOWN)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Upload to presigned URL failed: ${e.message}", e)
            Result.Error(DataError.Network.UNKNOWN)
        }
    }

    private suspend fun startJob(jobId: String, apiKey: String): Result<Unit, DataError.Network> {
        return try {
            val result: Result<JobStatusResponse, DataError.Network> = safeCall {
                httpClient.post("$BASE_URL/$jobId/start") {
                    header("api-subscription-key", apiKey)
                    contentType(ContentType.Application.Json)
                    setBody("{}")
                }
            }
            when (result) {
                is Result.Success -> Result.Success(Unit)
                is Result.Error -> Result.Error(result.error)
            }
        } catch (e: Exception) {
            Result.Error(DataError.Network.UNKNOWN)
        }
    }

    private suspend fun getJobStatus(jobId: String, apiKey: String): Result<JobStatusResponse, DataError.Network> {
        return safeCall {
            httpClient.get("$BASE_URL/$jobId/status") {
                header("api-subscription-key", apiKey)
            }
        }
    }

    private suspend fun downloadResults(
        jobId: String,
        outputFiles: List<String>,
        apiKey: String
    ): Result<DownloadFilesResponse, DataError.Network> {
        val request = FilesRequest(jobId = jobId, files = outputFiles)
        return safeCall {
            httpClient.post("$BASE_URL/download-files") {
                header("api-subscription-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(requestJson.encodeToString(FilesRequest.serializer(), request))
            }
        }
    }

    private fun fetchOutputContent(presignedUrl: String): Result<String, DataError.Network> {
        return try {
            val url = java.net.URL(presignedUrl)
            val connection = url.openConnection() as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Accept-Encoding", "identity")
            val inputStream = connection.inputStream
            val bytes = inputStream.readBytes()
            inputStream.close()
            connection.disconnect()

            // Download file first into application cache folder
            val cacheDir = java.io.File(context.cacheDir, "transcripts_download")
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            val tempFile = java.io.File(cacheDir, "temp_transcript_${System.currentTimeMillis()}.json")
            tempFile.writeBytes(bytes)
            Log.d(TAG, "Downloaded file to: ${tempFile.absolutePath} (${bytes.size} bytes)")

            // Open and read from the saved file
            val fileContent = tempFile.readText(Charsets.UTF_8)

            // Clean up the temp file after reading
            try {
                tempFile.delete()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete temp file: ${e.message}")
            }

            Log.d(TAG, "Fetched ${bytes.size} bytes (${fileContent.length} chars) from local file")
            Result.Success(fileContent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch and write output: ${e.message}", e)
            Result.Error(DataError.Network.UNKNOWN)
        }
    }

    private fun parseDiarizedTranscript(json: String): DiarizedTranscript {
        val diarizedTranscript = try {
            val output = lenientJson.decodeFromString(BatchOutputFile.serializer(), json)
            val diarized = output.diarizedTranscript
            if (diarized != null && diarized.entries.isNotEmpty()) {
                diarized
            } else {
                // Fallback 1: Use timestamps
                val ts = output.timestamps
                if (ts != null && ts.words.isNotEmpty()) {
                    val entries = mutableListOf<TranscriptEntry>()
                    val words = ts.words
                    val starts = ts.startTimeSeconds
                    val ends = ts.endTimeSeconds
                    for (i in words.indices) {
                        val start = starts.getOrNull(i) ?: 0.0
                        val end = ends.getOrNull(i) ?: 0.0
                        entries.add(
                            TranscriptEntry(
                                speakerId = "1",
                                transcript = words[i],
                                startTimeSeconds = start,
                                endTimeSeconds = end
                            )
                        )
                    }
                    DiarizedTranscript(entries = entries)
                } else if (output.transcript.isNotEmpty()) {
                    // Fallback 2: Use plain transcript
                    DiarizedTranscript(
                        entries = listOf(
                            TranscriptEntry(
                                speakerId = "1",
                                transcript = output.transcript,
                                startTimeSeconds = 0.0,
                                endTimeSeconds = 0.0
                            )
                        )
                    )
                } else {
                    DiarizedTranscript(entries = emptyList())
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse diarized transcript: ${e.message}")
            DiarizedTranscript(entries = emptyList())
        }

        // Log the entries for easy inspection
        Log.d(TAG, "Parsed ${diarizedTranscript.entries.size} transcript entries:")
        for ((index, entry) in diarizedTranscript.entries.withIndex()) {
            Log.d(TAG, "  [$index] Speaker ${entry.speakerId} (${entry.startTimeSeconds}s - ${entry.endTimeSeconds}s): ${entry.transcript}")
        }

        return diarizedTranscript
    }

    private fun buildSpeakerLines(entries: List<TranscriptEntry>): List<SerializableSpeakerLine> {
        if (entries.isEmpty()) return emptyList()

        val speakerMap = mutableMapOf<String, Int>()
        var nextSpeakerIndex = 0
        val mergedLines = mutableListOf<SerializableSpeakerLine>()

        for (entry in entries) {
            val speakerIndex = speakerMap.getOrPut(entry.speakerId) { nextSpeakerIndex++ }
            val personNumber = speakerIndex + 1
            val displayName = "Speaker $personNumber"
            val initials = "S$personNumber"
            val avatarColorIndex = speakerIndex % 5

            val lastLine = mergedLines.lastOrNull()
            if (lastLine != null && lastLine.speakerId == entry.speakerId) {
                val updatedLine = lastLine.copy(
                    text = "${lastLine.text} ${entry.transcript}".trim(),
                    endTimeSeconds = entry.endTimeSeconds
                )
                mergedLines[mergedLines.lastIndex] = updatedLine
            } else {
                mergedLines.add(
                    SerializableSpeakerLine(
                        speakerId = entry.speakerId,
                        displayName = displayName,
                        initials = initials,
                        avatarColorIndex = avatarColorIndex,
                        text = entry.transcript,
                        startTimeSeconds = entry.startTimeSeconds,
                        endTimeSeconds = entry.endTimeSeconds
                    )
                )
            }
        }
        return mergedLines
    }
}
