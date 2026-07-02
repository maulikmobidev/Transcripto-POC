package com.transcripto.feature.profile.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import android.util.Log
import com.transcripto.core.apikey.ApiKeyManager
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
class ProfileViewModel @Inject constructor(
    private val apiKeyManager: ApiKeyManager,
    private val authManager: AuthManager,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileState())
    val state = _state.asStateFlow()

    private val _events = Channel<ProfileEvent>()
    val events = _events.receiveAsFlow()

    private var versionTapCount = 0
    private var lastTapTime = 0L

    init {
        viewModelScope.launch {
            apiKeyManager.activeKey.collect { key ->
                _state.update {
                    it.copy(
                        activeKeyId = key
                    )
                }
            }
        }
        viewModelScope.launch {
            apiKeyManager.isDeveloperMode.collect { devMode ->
                _state.update {
                    it.copy(
                        isDeveloperMode = devMode
                    )
                }
            }
        }
        viewModelScope.launch {
            apiKeyManager.developerKey.collect { devKey ->
                _state.update {
                    it.copy(
                        developerKey = devKey
                    )
                }
            }
        }
        viewModelScope.launch {
            authManager.currentUser.collect { user ->
                _state.update {
                    it.copy(
                        isLoggedIn = user != null,
                        userName = user?.displayName ?: "User",
                        userEmail = user?.email ?: "user@transcripto.ai",
                        googleAvatarUrl = user?.photoUrl?.toString()
                    )
                }
            }
        }
        val fromExhaustion = savedStateHandle.get<Boolean>("fromExhaustion") ?: false
        if (fromExhaustion) {
            fetchReplacementKeyFromFirestore()
        }
    }

    fun onAction(action: ProfileAction) {
        when (action) {
            ProfileAction.OnToggleAccuracy -> {
                _state.update { it.copy(isHighAccuracyDefault = !it.isHighAccuracyDefault) }
            }
            ProfileAction.OnToggleAutoLanguage -> {
                _state.update { it.copy(isAutoLanguageDetection = !it.isAutoLanguageDetection) }
            }
            is ProfileAction.OnLanguageChange -> {
                _state.update { it.copy(selectedLanguage = action.language) }
            }
            ProfileAction.OnHomeTabClick -> viewModelScope.launch {
                _events.send(ProfileEvent.NavigateToHome)
            }
            ProfileAction.OnTranscriptsTabClick -> viewModelScope.launch {
                _events.send(ProfileEvent.NavigateToTranscripts)
            }
            is ProfileAction.OnGoogleSignIn -> viewModelScope.launch {
                val result = authManager.signInWithGoogle(action.idToken)
                if (result.isSuccess) {
                    _events.send(ProfileEvent.ShowSnackbar("Signed in successfully"))
                } else {
                    val errorMsg = result.exceptionOrNull()?.message ?: "Unknown error"
                    _events.send(ProfileEvent.ShowSnackbar("Sign in failed: $errorMsg"))
                }
            }
            ProfileAction.OnLogoutClick -> {
                authManager.signOut()
                viewModelScope.launch {
                    apiKeyManager.clearActiveKey()
                    apiKeyManager.setDeveloperKey("")
                    apiKeyManager.setDeveloperMode(false)
                    _events.send(ProfileEvent.NavigateToLogin)
                }
            }
            is ProfileAction.OnSaveDeveloperKey -> viewModelScope.launch {
                val result = apiKeyManager.addKeyToGlobalPool(action.key)
                if (result.isSuccess) {
                    _events.send(ProfileEvent.KeyAddedSuccessfully)
                } else {
                    val msg = result.exceptionOrNull()?.message ?: "Failed to add key"
                    _events.send(ProfileEvent.ShowSnackbar("Error: $msg"))
                }
            }
            ProfileAction.OnVersionTap -> {
                val now = System.currentTimeMillis()
                if (now - lastTapTime > 2000) {
                    versionTapCount = 0
                }
                lastTapTime = now
                versionTapCount++
                if (versionTapCount >= 5) {
                    versionTapCount = 0
                    viewModelScope.launch {
                        apiKeyManager.toggleDeveloperMode()
                        val msg = if (apiKeyManager.isDeveloperMode.value) "Developer mode ON" else "Developer mode OFF"
                        _events.send(ProfileEvent.ShowSnackbar(msg))
                    }
                }
            }
        }
    }

    private fun fetchReplacementKeyFromFirestore() {
        viewModelScope.launch {
            try {
                val db = FirebaseFirestore.getInstance()
                // Get the first key from global Pool 'sarvam_api_keys'
                val snapshot = db.collection("sarvam_api_keys").limit(1).get().await()
                val doc = snapshot.documents.firstOrNull()
                if (doc != null) {
                    val key = doc.getString("key") ?: return@launch
                    // Activate it in the manager
                    apiKeyManager.setActiveKey(key)
                    _events.send(ProfileEvent.ShowSnackbar("Exhausted key replaced with new key from cloud!"))
                } else {
                    _events.send(ProfileEvent.ShowSnackbar("No replacement keys available in the cloud pool"))
                }
            } catch (e: Exception) {
                _events.send(ProfileEvent.ShowSnackbar("Failed to get replacement key: ${e.message}"))
            }
        }
    }
}
