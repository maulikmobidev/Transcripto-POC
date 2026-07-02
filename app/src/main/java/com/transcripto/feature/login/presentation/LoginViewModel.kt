package com.transcripto.feature.login.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.transcripto.core.auth.AuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authManager: AuthManager
) : ViewModel() {

    private val _state = MutableStateFlow(LoginState())
    val state = _state.asStateFlow()

    private val _events = Channel<LoginEvent>()
    val events = _events.receiveAsFlow()

    init {
        // Auto-skip Login Screen if already authenticated
        if (authManager.currentUser.value != null) {
            viewModelScope.launch {
                _events.send(LoginEvent.NavigateToHome)
            }
        }
    }

    fun onAction(action: LoginAction) {
        when (action) {
            is LoginAction.OnGoogleSignIn -> {
                _state.update { it.copy(isLoading = true, errorMessage = null) }
                viewModelScope.launch {
                    val result = authManager.signInWithGoogle(action.idToken)
                    if (result.isSuccess) {
                        _events.send(LoginEvent.NavigateToHome)
                    } else {
                        val errorMsg = result.exceptionOrNull()?.message ?: "Google Sign-In failed"
                        _state.update { it.copy(isLoading = false, errorMessage = errorMsg) }
                        _events.send(LoginEvent.ShowSnackbar(errorMsg))
                    }
                }
            }
        }
    }
}
