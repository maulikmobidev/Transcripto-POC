package com.transcripto.feature.profile.presentation

sealed interface ProfileAction {
    data object OnToggleAccuracy : ProfileAction
    data object OnToggleAutoLanguage : ProfileAction
    data class OnLanguageChange(val language: String) : ProfileAction
    data object OnHomeTabClick : ProfileAction
    data object OnTranscriptsTabClick : ProfileAction
    data object OnLogoutClick : ProfileAction
    data class OnSaveDeveloperKey(val key: String) : ProfileAction
    data class OnGoogleSignIn(val idToken: String) : ProfileAction
    data object OnVersionTap : ProfileAction
}
