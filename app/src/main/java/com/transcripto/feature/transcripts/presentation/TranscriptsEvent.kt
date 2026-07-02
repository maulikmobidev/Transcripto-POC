package com.transcripto.feature.transcripts.presentation

sealed interface TranscriptsEvent {
    data class NavigateToDetail(val id: String) : TranscriptsEvent
    data object NavigateToHome                  : TranscriptsEvent
    data object NavigateToProfile               : TranscriptsEvent
    data object NavigateToUpload                : TranscriptsEvent
    data class ShowSnackbar(val message: String) : TranscriptsEvent
}
