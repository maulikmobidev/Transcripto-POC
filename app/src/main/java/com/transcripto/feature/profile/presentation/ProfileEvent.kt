package com.transcripto.feature.profile.presentation

sealed interface ProfileEvent {
    data object NavigateToHome : ProfileEvent
    data object NavigateToTranscripts : ProfileEvent
    data object NavigateBack : ProfileEvent
    data object NavigateToLogin : ProfileEvent
    data class ShowSnackbar(val message: String) : ProfileEvent
    data object KeyAddedSuccessfully : ProfileEvent
}
