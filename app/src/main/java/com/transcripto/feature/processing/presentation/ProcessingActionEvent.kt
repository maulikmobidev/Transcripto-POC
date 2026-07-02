package com.transcripto.feature.processing.presentation

sealed interface ProcessingAction {
    data object OnGoHomeClick    : ProcessingAction
    data object OnCancelClick    : ProcessingAction
    data object OnDismissCreditExhausted : ProcessingAction
    data object OnGoToProfile : ProcessingAction
    data object OnRetryWithNextKey : ProcessingAction
    data object OnDismissCancelConfirmation : ProcessingAction
    data object OnConfirmCancel : ProcessingAction
}

sealed interface ProcessingEvent {
    data object NavigateToHome                          : ProcessingEvent
    data class  NavigateToDetail(val id: String)        : ProcessingEvent
    data object Cancelled                               : ProcessingEvent
    data object NavigateToProfile                       : ProcessingEvent
}
