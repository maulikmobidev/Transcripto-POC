package com.transcripto.feature.home.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.transcripto.feature.home.presentation.model.TranscriptStatus
import com.transcripto.feature.home.presentation.model.TranscriptUi
import com.transcripto.feature.transcripts.domain.TranscriptRepository
import com.transcripto.feature.transcripts.presentation.model.TranscriptCardUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.content.Context
import com.transcripto.core.auth.AuthManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transcriptRepository: TranscriptRepository,
    private val authManager: AuthManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    private val _events = Channel<HomeEvent>()
    val events = _events.receiveAsFlow()

    init {
        loadDashboard()
        observeCurrentUser()
    }

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.OnUploadClick -> viewModelScope.launch {
                _events.send(HomeEvent.NavigateToUpload)
            }
            HomeAction.OnRecordClick -> viewModelScope.launch {
                _events.send(HomeEvent.NavigateToRecord)
            }
            HomeAction.OnPasteLinkClick -> viewModelScope.launch {
                _events.send(HomeEvent.NavigateToImportUrl)
            }
            HomeAction.OnViewAllTranscriptsClick -> viewModelScope.launch {
                _events.send(HomeEvent.NavigateToTranscripts)
            }
            HomeAction.OnProfileClick -> viewModelScope.launch {
                _events.send(HomeEvent.NavigateToProfile)
            }
            HomeAction.OnNotificationsClick -> viewModelScope.launch {
                _events.send(HomeEvent.ShowSnackbar("Notifications are not implemented in this version"))
            }
            is HomeAction.OnTranscriptClick -> viewModelScope.launch {
                _events.send(HomeEvent.NavigateToTranscriptDetail(action.id))
            }
            is HomeAction.OnDeleteClick -> _state.update {
                it.copy(showDeleteDialog = true, transcriptToDeleteId = action.id)
            }
            is HomeAction.OnConfirmDelete -> viewModelScope.launch {
                _state.update { it.copy(showDeleteDialog = false, transcriptToDeleteId = null) }
                transcriptRepository.deleteTranscriptById(action.id)
                _events.send(HomeEvent.ShowSnackbar("Transcript deleted"))
            }
            HomeAction.OnDismissDeleteDialog -> _state.update {
                it.copy(showDeleteDialog = false, transcriptToDeleteId = null)
            }
        }
    }

    /**
     * Loads the dashboard data reactively from the repository.
     */
    private fun loadDashboard() {
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            transcriptRepository.getTranscriptsFlow().collect { list ->
                _state.update { current ->
                    val recent = list.take(3).map { card ->
                        TranscriptUi(
                            id = card.id,
                            title = card.title,
                            formattedDate = card.date,
                            duration = card.duration,
                            status = if (card.isCompleted) TranscriptStatus.COMPLETE else TranscriptStatus.PROCESSING
                        )
                    }
                    val totalHours = calculateTotalHours(list)
                    val accuracy = if (list.isEmpty()) "—" else "99.2%"
                    val name = authManager.currentUser.value?.displayName ?: "User"
                    current.copy(
                        userName = name,
                        recentTranscripts = recent,
                        totalHoursLabel = totalHours,
                        accuracyLabel = accuracy,
                        isLoading = false
                    )
                }
            }
        }
    }

    private fun observeCurrentUser() {
        viewModelScope.launch {
            authManager.currentUser.collect { user ->
                _state.update { current ->
                    current.copy(
                        userName = user?.displayName ?: "User"
                    )
                }
            }
        }
    }

    private fun calculateTotalHours(transcripts: List<TranscriptCardUi>): String {
        if (transcripts.isEmpty()) return "0h"
        var totalSeconds = 0
        for (t in transcripts) {
            val durationStr = t.duration
            if (durationStr.contains("h") || durationStr.contains("m")) {
                val hoursMatch = Regex("(\\d+)\\s*h").find(durationStr)
                val minsMatch = Regex("(\\d+)\\s*m").find(durationStr) ?: Regex("(\\d+)\\s*min").find(durationStr)
                val hours = hoursMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val mins = minsMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
                totalSeconds += hours * 3600 + mins * 60
            } else {
                val parts = durationStr.split(":")
                if (parts.size == 2) {
                    val minutes = parts[0].trim().toIntOrNull() ?: 0
                    val seconds = parts[1].trim().toIntOrNull() ?: 0
                    totalSeconds += minutes * 60 + seconds
                } else if (parts.size == 3) {
                    val hours = parts[0].trim().toIntOrNull() ?: 0
                    val minutes = parts[1].trim().toIntOrNull() ?: 0
                    val seconds = parts[2].trim().toIntOrNull() ?: 0
                    totalSeconds += hours * 3600 + minutes * 60 + seconds
                }
            }
        }
        val hours = totalSeconds / 3600f
        return if (hours == 0f) "0h" else String.format(Locale.getDefault(), "%.1fh", hours)
    }
}
