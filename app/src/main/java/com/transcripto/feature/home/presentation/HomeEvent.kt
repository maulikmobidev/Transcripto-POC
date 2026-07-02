package com.transcripto.feature.home.presentation

/** One-time side effects emitted by [HomeViewModel] to the Root composable. */
sealed interface HomeEvent {
    data object NavigateToUpload      : HomeEvent
    data object NavigateToRecord      : HomeEvent
    data object NavigateToImportUrl   : HomeEvent
    data object NavigateToTranscripts : HomeEvent
    data object NavigateToProfile     : HomeEvent
    data class NavigateToTranscriptDetail(val id: String) : HomeEvent
    data class ShowSnackbar(val message: String) : HomeEvent
}
