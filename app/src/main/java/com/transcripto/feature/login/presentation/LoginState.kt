package com.transcripto.feature.login.presentation

import androidx.compose.runtime.Stable

@Stable
data class LoginState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)
