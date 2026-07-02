package com.transcripto.feature.processing.presentation

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.transcripto.core.apikey.ApiKeyManager
import com.transcripto.core.data.AudioDurationHelper
import com.transcripto.core.domain.DataError
import com.transcripto.core.domain.Result
import com.transcripto.feature.transcripts.domain.TranscriptRepository
import com.transcripto.feature.transcripts.domain.TranscriptionState
import com.transcripto.feature.transcripts.presentation.model.SpeakerLineUi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ProcessingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val transcriptRepository: TranscriptRepository,
    private val apiKeyManager: ApiKeyManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val filePath: String? = savedStateHandle["filePath"]

    private val _state = MutableStateFlow(ProcessingState())
    val state = _state.asStateFlow()

    private val _events = Channel<ProcessingEvent>()
    val events = _events.receiveAsFlow()

    init {
        // Observe developer mode changes
        viewModelScope.launch {
            apiKeyManager.isDeveloperMode.collect { devMode ->
                _state.update { it.copy(isDeveloperMode = devMode) }
            }
        }

        if (filePath != null) {
            val file = File(filePath)
            val name = file.name
            val duration = AudioDurationHelper.getDurationFormatted(filePath)
            _state.update {
                it.copy(
                    fileName = name,
                    duration = duration,
                    progressPercent = 0,
                    currentStep = ProcessingStep.UPLOADING,
                    snippetLines = listOf(
                        SpeakerLineUi("AI", "AI TRANSCRIBER", "AI", 4, "Reading audio file...", isLoading = true)
                    )
                )
            }

            // Observe transcription progress from the Repository (which is updated by the Foreground Service)
            viewModelScope.launch {
                transcriptRepository.transcriptionState.collect { transState ->
                    if (transState == null || transState.filePath != filePath) return@collect

                    when (transState) {
                        is TranscriptionState.Progress -> {
                            _state.update {
                                it.copy(
                                    progressPercent = transState.percent,
                                    currentStep = if (transState.percent < 5) ProcessingStep.UPLOADING else ProcessingStep.ANALYZING,
                                    snippetLines = listOf(
                                        SpeakerLineUi("AI", "AI TRANSCRIBER", "AI", 4,
                                            "Transcribing chunk ${transState.completed} of ${transState.total}...",
                                            isLoading = true)
                                    )
                                )
                            }
                        }
                        is TranscriptionState.Success -> {
                            _state.update {
                                it.copy(
                                    currentStep = ProcessingStep.FINALIZING,
                                    progressPercent = 100
                                )
                            }
                            _events.send(ProcessingEvent.NavigateToDetail(transState.transcriptId))
                        }
                        is TranscriptionState.Error -> {
                            val errorMessage = when (val error = transState.error) {
                                is DataError.Network -> when (error) {
                                    DataError.Network.NO_INTERNET -> "No internet connection. Please check your network settings and try again."
                                    DataError.Network.REQUEST_TIMEOUT -> "Network request timed out. Please check your connection and try again."
                                    DataError.Network.TOO_MANY_REQUESTS -> "Too many requests. Please try again later."
                                    DataError.Network.UNAUTHORIZED, DataError.Network.FORBIDDEN -> "API Key exhausted or invalid."
                                    DataError.Network.SERVER_ERROR -> "Server error. Please try again later."
                                    else -> error.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
                                }
                                is DataError.Local -> error.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
                            }
                            // UNAUTHORIZED = no key available at all (blank key)
                            // TOO_MANY_REQUESTS / FORBIDDEN = key is exhausted
                            // Both cases need the exhaustion dialog
                            val isNoKey = transState.error == DataError.Network.UNAUTHORIZED
                            val isCreditExhausted = isNoKey ||
                                    transState.error == DataError.Network.TOO_MANY_REQUESTS ||
                                    transState.error == DataError.Network.FORBIDDEN

                            if (isCreditExhausted) {
                                // If UNAUTHORIZED (no key), it's always the "last key" case → go to Profile
                                // If exhausted (402/403), check if other keys exist via handleExhaustedKey
                                val treatAsLastKey = isNoKey
                                val message = if (isNoKey) {
                                    "No API key is available. Please add a new key in your Profile to continue."
                                } else if (apiKeyManager.isDeveloperMode.value) {
                                    "Your API key has run out of credits. Add a new key in your Profile to continue."
                                } else {
                                    "Your API key has run out of credits. Tap 'Retry with Next Key' to switch and restart."
                                }
                                _state.update {
                                    it.copy(
                                        progressPercent = 0,
                                        showCreditExhaustedDialog = true,
                                        isLastKey = treatAsLastKey,
                                        creditExhaustedMessage = message,
                                        snippetLines = listOf(
                                            SpeakerLineUi("ERR", "ERROR", "ERR", 3, "Transcription failed: $errorMessage")
                                        )
                                    )
                                }
                            } else {
                                _state.update {
                                    it.copy(
                                        progressPercent = 0,
                                        snippetLines = listOf(
                                            SpeakerLineUi("ERR", "ERROR", "ERR", 3, "Transcription failed: $errorMessage")
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun onAction(action: ProcessingAction) {
        when (action) {
            ProcessingAction.OnGoHomeClick -> viewModelScope.launch {
                _events.send(ProcessingEvent.NavigateToHome)
            }
            ProcessingAction.OnCancelClick -> {
                _state.update { it.copy(showCancelConfirmationDialog = true) }
            }
            ProcessingAction.OnDismissCancelConfirmation -> {
                _state.update { it.copy(showCancelConfirmationDialog = false) }
            }
            ProcessingAction.OnConfirmCancel -> viewModelScope.launch {
                _state.update { it.copy(showCancelConfirmationDialog = false) }
                // Stop service & remove notification
                val serviceIntent = Intent(context, TranscriptionService::class.java)
                context.stopService(serviceIntent)
                // Reset repository state
                transcriptRepository.cancelTranscription()
                // Navigate to home
                _events.send(ProcessingEvent.NavigateToHome)
            }
            ProcessingAction.OnDismissCreditExhausted -> {
                _state.update { it.copy(showCreditExhaustedDialog = false, creditExhaustedMessage = null) }
            }
            ProcessingAction.OnRetryWithNextKey -> viewModelScope.launch {
                val currentKey = apiKeyManager.getCurrentKey()
                val switched = apiKeyManager.handleExhaustedKey(currentKey)
                if (switched) {
                    _state.update { it.copy(showCreditExhaustedDialog = false, creditExhaustedMessage = null) }
                    if (filePath != null) {
                        val serviceIntent = Intent(context, TranscriptionService::class.java).apply {
                            putExtra("filePath", filePath)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.startForegroundService(serviceIntent)
                        } else {
                            context.startService(serviceIntent)
                        }
                    }
                } else {
                    val isDevMode = apiKeyManager.isDeveloperMode.value
                    _state.update {
                        it.copy(
                            isLastKey = true,
                            creditExhaustedMessage = if (isDevMode) {
                                "All API keys are exhausted. Add a new key in your Profile to continue."
                            } else {
                                "All API keys are exhausted. Please contact the development team to get new API keys. Please try again later after some time."
                            }
                        )
                    }
                }
            }
            ProcessingAction.OnGoToProfile -> viewModelScope.launch {
                _state.update { it.copy(showCreditExhaustedDialog = false, creditExhaustedMessage = null) }
                _events.send(ProcessingEvent.NavigateToProfile)
            }
        }
    }
}
