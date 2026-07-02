package com.transcripto.feature.login.presentation

sealed interface LoginAction {
    data class OnGoogleSignIn(val idToken: String) : LoginAction
}
