package com.transcripto.feature.processing.presentation

import androidx.compose.runtime.Stable
import com.transcripto.feature.transcripts.presentation.model.SpeakerLineUi

enum class ProcessingStep(val label: String) {
    UPLOADING("Uploading"),
    ANALYZING("Analyzing"),
    FINALIZING("Finalizing")
}

@Stable
data class ProcessingState(
    val fileName: String = "",
    val duration: String = "",
    val progressPercent: Int = 0,
    val currentStep: ProcessingStep = ProcessingStep.UPLOADING,
    val snippetLines: List<SpeakerLineUi> = emptyList(),
    val showCreditExhaustedDialog: Boolean = false,
    val creditExhaustedMessage: String? = null,
    val isLastKey: Boolean = false,
    val isDeveloperMode: Boolean = false,
    val showCancelConfirmationDialog: Boolean = false
)
