package com.transcripto.feature.transcripts.data.batch

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ─── Request models ──────────────────────────────────────────────────────────

@Serializable
data class JobInitRequest(
    @SerialName("job_parameters")
    val jobParameters: JobParameters
)

@Serializable
data class JobParameters(
    val model: String = "saaras:v3",
    val mode: String = "transcribe",
    @SerialName("language_code")
    val languageCode: String = "unknown",
    @SerialName("with_diarization")
    val withDiarization: Boolean = true,
    @SerialName("num_speakers")
    val numSpeakers: Int? = null,
    @SerialName("output_codepoints_format")
    val outputFormat: String = "verbatim"
)

@Serializable
data class FilesRequest(
    @SerialName("job_id")
    val jobId: String,
    val files: List<String>
)

@Serializable
data class StartJobRequest(
    @SerialName("job_id")
    val jobId: String
)

// ─── Response models ─────────────────────────────────────────────────────────

@Serializable
data class JobInitResponse(
    @SerialName("job_id")
    val jobId: String
)

@Serializable
data class UploadFilesResponse(
    @SerialName("job_id")
    val jobId: String = "",
    @SerialName("job_state")
    val jobState: String = "",
    @SerialName("upload_urls")
    val uploadUrls: Map<String, FileSignedUrl> = emptyMap(),
    @SerialName("storage_container_type")
    val storageContainerType: String = ""
)

@Serializable
data class FileSignedUrl(
    @SerialName("file_url")
    val fileUrl: String,
    @SerialName("file_metadata")
    val fileMetadata: kotlinx.serialization.json.JsonElement? = null
)

@Serializable
data class JobStatusResponse(
    @SerialName("job_state")
    val jobState: String,
    @SerialName("job_id")
    val jobId: String,
    @SerialName("total_files")
    val totalFiles: Int = 0,
    @SerialName("successful_files_count")
    val successfulFilesCount: Int = 0,
    @SerialName("failed_files_count")
    val failedFilesCount: Int = 0,
    @SerialName("job_details")
    val jobDetails: List<TaskDetail> = emptyList(),
    @SerialName("error_message")
    val errorMessage: String = ""
)

@Serializable
data class TaskDetail(
    val inputs: List<FileDetails> = emptyList(),
    val outputs: List<FileDetails> = emptyList(),
    val state: String = "",
    @SerialName("error_message")
    val errorMessage: String? = null
)

@Serializable
data class FileDetails(
    @SerialName("file_name")
    val fileName: String,
    @SerialName("file_id")
    val fileId: String
)

@Serializable
data class DownloadFilesResponse(
    @SerialName("job_id")
    val jobId: String = "",
    @SerialName("job_state")
    val jobState: String = "",
    @SerialName("download_urls")
    val downloadUrls: Map<String, FileSignedUrl> = emptyMap(),
    @SerialName("storage_container_type")
    val storageContainerType: String = ""
)

// ─── Diarized transcript output models ──────────────────────────────────────

@Serializable
data class BatchOutputFile(
    @SerialName("request_id")
    val requestId: String = "",
    val transcript: String = "",
    val timestamps: Timestamps? = null,
    @SerialName("diarized_transcript")
    val diarizedTranscript: DiarizedTranscript? = null,
    @SerialName("language_code")
    val languageCode: String = ""
)

@Serializable
data class Timestamps(
    val words: List<String> = emptyList(),
    @SerialName("start_time_seconds")
    val startTimeSeconds: List<Double> = emptyList(),
    @SerialName("end_time_seconds")
    val endTimeSeconds: List<Double> = emptyList()
)

@Serializable
data class DiarizedTranscript(
    val entries: List<TranscriptEntry> = emptyList()
)

@Serializable
data class TranscriptEntry(
    @SerialName("speaker_id")
    val speakerId: String,
    val transcript: String,
    @SerialName("start_time_seconds")
    val startTimeSeconds: Double = 0.0,
    @SerialName("end_time_seconds")
    val endTimeSeconds: Double = 0.0
)
