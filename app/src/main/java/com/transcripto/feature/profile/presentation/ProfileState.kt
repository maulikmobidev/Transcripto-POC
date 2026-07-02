package com.transcripto.feature.profile.presentation

import androidx.compose.runtime.Stable

@Stable
data class ProfileState(
    val userName: String = "User",
    val userEmail: String = "user@transcripto.ai",
    val userRole: String = "Premium Member",
    val totalTranscripts: Int = 15,
    val totalHours: String = "12.4h",
    val storageUsedLabel: String = "1.2 GB / 10 GB (12%)",
    val storageProgress: Float = 0.12f,
    val isHighAccuracyDefault: Boolean = true,
    val isAutoLanguageDetection: Boolean = true,
    val selectedLanguage: String = "English (US)",
    val developerKey: String = "",
    val activeKeyId: String? = null,
    val isDeveloperMode: Boolean = false,
    val isLoggedIn: Boolean = false,
    val googleAvatarUrl: String? = null
)
