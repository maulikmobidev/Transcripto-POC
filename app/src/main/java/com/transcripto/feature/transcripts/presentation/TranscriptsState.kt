package com.transcripto.feature.transcripts.presentation

import androidx.compose.runtime.Stable
import com.transcripto.feature.transcripts.presentation.model.TranscriptCardUi

enum class SpeakerFilter { ALL, SINGLE, MULTIPLE }
enum class DurationFilter { ALL, SHORT, MEDIUM, LONG }
enum class AccuracyFilter { ALL, HIGH, STANDARD }
enum class DateFilter { ALL, TODAY, THIS_WEEK, THIS_MONTH, OLDER }

@Stable
data class TranscriptsState(
    val searchQuery: String = "",
    val allTranscripts: List<TranscriptCardUi> = emptyList(),
    val filteredTranscripts: List<TranscriptCardUi> = emptyList(),
    val isLoading: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val transcriptToDeleteId: String? = null,
    val showFilterBottomSheet: Boolean = false,
    val selectedSpeakerFilter: SpeakerFilter = SpeakerFilter.ALL,
    val selectedDurationFilter: DurationFilter = DurationFilter.ALL,
    val selectedAccuracyFilter: AccuracyFilter = AccuracyFilter.ALL,
    val selectedDateFilter: DateFilter = DateFilter.ALL,
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null
)
