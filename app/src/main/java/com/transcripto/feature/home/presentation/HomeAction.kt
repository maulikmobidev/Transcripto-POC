package com.transcripto.feature.home.presentation

/** All user-triggered intents on the Home screen. */
sealed interface HomeAction {
    data object OnUploadClick           : HomeAction
    data object OnRecordClick           : HomeAction
    data object OnPasteLinkClick        : HomeAction
    data object OnViewAllTranscriptsClick : HomeAction
    data object OnNotificationsClick    : HomeAction
    data object OnProfileClick          : HomeAction
    data class OnTranscriptClick(val id: String)     : HomeAction
    data class OnDeleteClick(val id: String)         : HomeAction
    data class OnConfirmDelete(val id: String)       : HomeAction
    data object OnDismissDeleteDialog                : HomeAction
}
