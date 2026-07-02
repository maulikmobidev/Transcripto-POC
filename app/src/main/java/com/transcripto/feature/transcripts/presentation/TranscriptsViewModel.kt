package com.transcripto.feature.transcripts.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.transcripto.feature.transcripts.presentation.model.TranscriptAccuracy
import com.transcripto.feature.transcripts.presentation.model.TranscriptCardUi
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
class TranscriptsViewModel @Inject constructor(
    private val transcriptRepository: TranscriptRepository
) : ViewModel() {

    private val _state = MutableStateFlow(TranscriptsState())
    val state = _state.asStateFlow()

    private val _events = Channel<TranscriptsEvent>()
    val events = _events.receiveAsFlow()

    init {
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            transcriptRepository.getTranscriptsFlow().collect { list ->
                _state.update { current ->
                    val filtered = filterTranscripts(
                        list = list,
                        query = current.searchQuery,
                        speaker = current.selectedSpeakerFilter,
                        duration = current.selectedDurationFilter,
                        accuracy = current.selectedAccuracyFilter,
                        dateFilter = current.selectedDateFilter,
                        startDateMillis = current.startDateMillis,
                        endDateMillis = current.endDateMillis
                    )
                    current.copy(
                        allTranscripts = list,
                        filteredTranscripts = filtered,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun onAction(action: TranscriptsAction) {
        when (action) {
            is TranscriptsAction.OnSearchQueryChange -> onSearch(action.query)
            TranscriptsAction.OnFiltersClick   -> _state.update {
                it.copy(showFilterBottomSheet = true)
            }
            TranscriptsAction.OnDismissFilters -> _state.update {
                it.copy(showFilterBottomSheet = false)
            }
            is TranscriptsAction.OnApplyFilters -> _state.update { current ->
                val filtered = filterTranscripts(
                    list = current.allTranscripts,
                    query = current.searchQuery,
                    speaker = action.speaker,
                    duration = action.duration,
                    accuracy = action.accuracy,
                    dateFilter = action.date,
                    startDateMillis = action.startDateMillis,
                    endDateMillis = action.endDateMillis
                )
                current.copy(
                    showFilterBottomSheet = false,
                    selectedSpeakerFilter = action.speaker,
                    selectedDurationFilter = action.duration,
                    selectedAccuracyFilter = action.accuracy,
                    selectedDateFilter = action.date,
                    startDateMillis = action.startDateMillis,
                    endDateMillis = action.endDateMillis,
                    filteredTranscripts = filtered
                )
            }
            TranscriptsAction.OnResetFilters -> _state.update { current ->
                val filtered = filterTranscripts(
                    list = current.allTranscripts,
                    query = current.searchQuery,
                    speaker = SpeakerFilter.ALL,
                    duration = DurationFilter.ALL,
                    accuracy = AccuracyFilter.ALL,
                    dateFilter = DateFilter.ALL,
                    startDateMillis = null,
                    endDateMillis = null
                )
                current.copy(
                    showFilterBottomSheet = false,
                    selectedSpeakerFilter = SpeakerFilter.ALL,
                    selectedDurationFilter = DurationFilter.ALL,
                    selectedAccuracyFilter = AccuracyFilter.ALL,
                    selectedDateFilter = DateFilter.ALL,
                    startDateMillis = null,
                    endDateMillis = null,
                    filteredTranscripts = filtered
                )
            }
            TranscriptsAction.OnAddClick       -> viewModelScope.launch {
                _events.send(TranscriptsEvent.NavigateToUpload)
            }
            is TranscriptsAction.OnTranscriptClick -> viewModelScope.launch {
                _events.send(TranscriptsEvent.NavigateToDetail(action.id))
            }
            is TranscriptsAction.OnDeleteClick -> _state.update {
                it.copy(showDeleteDialog = true, transcriptToDeleteId = action.id)
            }
            is TranscriptsAction.OnConfirmDelete -> viewModelScope.launch {
                _state.update { it.copy(showDeleteDialog = false, transcriptToDeleteId = null) }
                transcriptRepository.deleteTranscriptById(action.id)
                _events.send(TranscriptsEvent.ShowSnackbar("Transcript deleted"))
            }
            TranscriptsAction.OnDismissDeleteDialog -> _state.update {
                it.copy(showDeleteDialog = false, transcriptToDeleteId = null)
            }
            TranscriptsAction.OnHomeTabClick    -> viewModelScope.launch {
                _events.send(TranscriptsEvent.NavigateToHome)
            }
            TranscriptsAction.OnProfileTabClick -> viewModelScope.launch {
                _events.send(TranscriptsEvent.NavigateToProfile)
            }
            TranscriptsAction.OnSearchIconClick -> viewModelScope.launch {
                _events.send(TranscriptsEvent.ShowSnackbar("Search is available in the search bar below"))
            }
            TranscriptsAction.OnNotificationsIconClick -> viewModelScope.launch {
                _events.send(TranscriptsEvent.ShowSnackbar("Notifications are not implemented in this version"))
            }
        }
    }

    private fun onSearch(query: String) {
        _state.update { current ->
            val filtered = filterTranscripts(
                list = current.allTranscripts,
                query = query,
                speaker = current.selectedSpeakerFilter,
                duration = current.selectedDurationFilter,
                accuracy = current.selectedAccuracyFilter,
                dateFilter = current.selectedDateFilter,
                startDateMillis = current.startDateMillis,
                endDateMillis = current.endDateMillis
            )
            current.copy(searchQuery = query, filteredTranscripts = filtered)
        }
    }

    private fun filterTranscripts(
        list: List<TranscriptCardUi>,
        query: String,
        speaker: SpeakerFilter,
        duration: DurationFilter,
        accuracy: AccuracyFilter,
        dateFilter: DateFilter,
        startDateMillis: Long?,
        endDateMillis: Long?
    ): List<TranscriptCardUi> {
        return list.filter { item ->
            val matchesQuery = if (query.isBlank()) {
                true
            } else {
                item.title.contains(query, ignoreCase = true) ||
                item.date.contains(query, ignoreCase = true)
            }

            val matchesSpeaker = when (speaker) {
                SpeakerFilter.ALL -> true
                SpeakerFilter.SINGLE -> item.speakerCount == 1
                SpeakerFilter.MULTIPLE -> item.speakerCount >= 2
            }

            val matchesDuration = when (duration) {
                DurationFilter.ALL -> true
                DurationFilter.SHORT -> {
                    val mins = parseMins(item.duration)
                    mins < 5
                }
                DurationFilter.MEDIUM -> {
                    val mins = parseMins(item.duration)
                    mins in 5..15
                }
                DurationFilter.LONG -> {
                    val mins = parseMins(item.duration)
                    mins > 15
                }
            }

            val matchesAccuracy = when (accuracy) {
                AccuracyFilter.ALL -> true
                AccuracyFilter.HIGH -> item.accuracy == TranscriptAccuracy.HIGH
                AccuracyFilter.STANDARD -> item.accuracy == TranscriptAccuracy.STANDARD
            }

            val matchesDate = isDateInRange(item.date, startDateMillis, endDateMillis)

            matchesQuery && matchesSpeaker && matchesDuration && matchesAccuracy && matchesDate
        }
    }

    private fun parseMins(durationStr: String): Int {
        return try {
            val cleanStr = durationStr.replace(" mins", "").replace(" min", "")
            val parts = cleanStr.split(":")
            if (parts.isNotEmpty()) parts[0].toIntOrNull() ?: 0 else 0
        } catch (e: Exception) {
            0
        }
    }

    private fun isDateInRange(
        dateStr: String,
        startDateMillis: Long?,
        endDateMillis: Long?
    ): Boolean {
        if (startDateMillis == null && endDateMillis == null) return true
        val date = try {
            java.text.SimpleDateFormat("MMMM dd, yyyy", java.util.Locale.getDefault()).parse(dateStr)
        } catch (e: Exception) {
            try {
                java.text.SimpleDateFormat("MMMM d, yyyy", java.util.Locale.getDefault()).parse(dateStr)
            } catch (e2: Exception) {
                null
            }
        } ?: return false

        val time = date.time

        // Normalize start date to start of day (00:00:00)
        val startLimit = startDateMillis?.let {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = it
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }

        // Normalize end date to end of day (23:59:59)
        val endLimit = endDateMillis?.let {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = it
            cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
            cal.set(java.util.Calendar.MINUTE, 59)
            cal.set(java.util.Calendar.SECOND, 59)
            cal.set(java.util.Calendar.MILLISECOND, 999)
            cal.timeInMillis
        }

        if (startLimit != null && time < startLimit) return false
        if (endLimit != null && time > endLimit) return false

        return true
    }
}
