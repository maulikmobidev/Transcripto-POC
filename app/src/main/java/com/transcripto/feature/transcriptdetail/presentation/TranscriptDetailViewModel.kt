package com.transcripto.feature.transcriptdetail.presentation

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.transcripto.core.data.AppJson
import com.transcripto.feature.transcripts.data.SerializableSpeakerLine
import com.transcripto.feature.transcripts.presentation.model.SpeakerLineUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.transcripto.feature.transcripts.domain.TranscriptRepository

@HiltViewModel
class TranscriptDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val transcriptRepository: TranscriptRepository
) : ViewModel() {

    private val transcriptId: String = checkNotNull(savedStateHandle["transcriptId"]) {
        "TranscriptDetailViewModel requires a transcriptId argument"
    }

    private val _state = MutableStateFlow(TranscriptDetailState())
    val state = _state.asStateFlow()

    private val _events = Channel<TranscriptDetailEvent>()
    val events = _events.receiveAsFlow()

    init { loadDetail() }

    fun onAction(action: TranscriptDetailAction) {
        when (action) {
            TranscriptDetailAction.OnBackClick -> viewModelScope.launch {
                _events.send(TranscriptDetailEvent.NavigateBack)
            }
            TranscriptDetailAction.OnDownloadClick -> viewModelScope.launch {
                val currentState = _state.value
                if (currentState.fullText.isNotEmpty()) {
                    val exportText = buildExportText(
                        title = currentState.title,
                        dateTime = currentState.dateTime,
                        speakerLines = currentState.speakerLines,
                        fullText = currentState.fullText
                    )
                    _events.send(
                        TranscriptDetailEvent.DownloadTxt(
                            fileName = "${currentState.title}.txt",
                            content = exportText
                        )
                    )
                } else {
                    _events.send(TranscriptDetailEvent.ShowSnackbar("No transcript content to download"))
                }
            }
            TranscriptDetailAction.OnDeleteClick -> _state.update {
                it.copy(showDeleteDialog = true)
            }
            TranscriptDetailAction.OnConfirmDelete -> viewModelScope.launch {
                _state.update { it.copy(showDeleteDialog = false) }
                _events.send(TranscriptDetailEvent.NavigateBack)
                transcriptRepository.deleteTranscriptById(transcriptId)
            }
            TranscriptDetailAction.OnDismissDeleteDialog -> _state.update {
                it.copy(showDeleteDialog = false)
            }
            TranscriptDetailAction.OnShareClick -> viewModelScope.launch {
                val currentState = _state.value
                if (currentState.fullText.isNotEmpty()) {
                    val exportText = buildExportText(
                        title = currentState.title,
                        dateTime = currentState.dateTime,
                        speakerLines = currentState.speakerLines,
                        fullText = currentState.fullText
                    )
                    _events.send(
                        TranscriptDetailEvent.ShareTxt(
                            fileName = "${currentState.title}.txt",
                            content = exportText
                        )
                    )
                } else {
                    _events.send(TranscriptDetailEvent.ShowSnackbar("No transcript content to share"))
                }
            }
        }
    }

    private fun loadDetail() {
        viewModelScope.launch {
            val transcript = transcriptRepository.getTranscriptById(transcriptId)
            if (transcript != null && transcript.fullText.isNotEmpty()) {
                val speakerLines = parseSpeakerLines(transcript.speakerLinesJson, transcript.fullText)
                val uniqueSpeakers = speakerLines.map { it.speakerId }.distinct().size

                _state.update {
                    it.copy(
                        transcriptId    = transcriptId,
                        title           = transcript.title,
                        statusLabel     = "COMPLETE",
                        dateTime        = transcript.date.uppercase(),
                        meetingDuration = transcript.duration,
                        speakerCount    = uniqueSpeakers.coerceAtLeast(1),
                        fullText        = transcript.fullText,
                        speakerLines    = speakerLines
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        transcriptId    = transcriptId,
                        title           = transcript?.title ?: "",
                        statusLabel     = "COMPLETE",
                        dateTime        = (transcript?.date ?: "").uppercase(),
                        meetingDuration = transcript?.duration ?: "",
                        speakerCount    = transcript?.speakerCount ?: 1,
                        fullText        = transcript?.fullText ?: "",
                        speakerLines    = emptyList()
                    )
                }
            }
        }
    }

    private fun parseSpeakerLines(json: String, fullText: String): List<SpeakerLineUi> {
        if (json.isBlank() || json == "[]") {
            return listOf(
                SpeakerLineUi("TR", "TRANSCRIBED TEXT", "TR", 1, fullText)
            )
        }

        return try {
            val serializer = kotlinx.serialization.builtins.ListSerializer(SerializableSpeakerLine.serializer())
            val decoded = AppJson.decodeFromString(serializer, json)

            decoded.map { line ->
                SpeakerLineUi(
                    speakerId = line.speakerId,
                    displayName = line.displayName,
                    initials = line.initials,
                    avatarColorIndex = line.avatarColorIndex,
                    text = line.text,
                    startTimeSeconds = line.startTimeSeconds,
                    endTimeSeconds = line.endTimeSeconds
                )
            }
        } catch (e: Exception) {
            Log.e("TranscriptDetailVM", "Failed to parse speaker lines JSON: ${e.message}")
            listOf(
                SpeakerLineUi("TR", "TRANSCRIBED TEXT", "TR", 1, fullText)
            )
        }
    }

    private fun buildExportText(
        title: String,
        dateTime: String,
        speakerLines: List<SpeakerLineUi>,
        fullText: String
    ): String {
        val sb = java.lang.StringBuilder()
        sb.append("=========================================\n")
        sb.append("TITLE: $title\n")
        sb.append("DATE: $dateTime\n")
        sb.append("=========================================\n\n")

        if (speakerLines.isEmpty() || (speakerLines.size == 1 && speakerLines[0].speakerId == "TR")) {
            sb.append(fullText)
        } else {
            for (line in speakerLines) {
                val timeRange = if (line.startTimeSeconds != null && line.endTimeSeconds != null) {
                    " (${formatTime(line.startTimeSeconds)} - ${formatTime(line.endTimeSeconds)})"
                } else {
                    ""
                }
                sb.append("**${line.displayName}$timeRange**:\n")
                sb.append("${line.text}\n\n")
            }
        }
        return sb.toString()
    }

    private fun formatTime(seconds: Double): String {
        val totalSecs = seconds.toInt()
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        return String.format(java.util.Locale.getDefault(), "%d:%02d", mins, secs)
    }
}
