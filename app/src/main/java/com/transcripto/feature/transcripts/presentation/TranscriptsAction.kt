package com.transcripto.feature.transcripts.presentation

sealed interface TranscriptsAction {
    data class OnSearchQueryChange(val query: String) : TranscriptsAction
    data object OnFiltersClick                        : TranscriptsAction
    data object OnAddClick                            : TranscriptsAction
    data class OnTranscriptClick(val id: String)      : TranscriptsAction
    data class OnDeleteClick(val id: String)          : TranscriptsAction
    data class OnConfirmDelete(val id: String)        : TranscriptsAction
    data object OnDismissDeleteDialog                 : TranscriptsAction
    data object OnHomeTabClick                        : TranscriptsAction
    data object OnProfileTabClick                     : TranscriptsAction
    data object OnSearchIconClick                     : TranscriptsAction
    data object OnNotificationsIconClick              : TranscriptsAction
    data object OnDismissFilters                      : TranscriptsAction
    data class OnApplyFilters(
        val speaker: SpeakerFilter,
        val duration: DurationFilter,
        val accuracy: AccuracyFilter,
        val date: DateFilter,
        val startDateMillis: Long?,
        val endDateMillis: Long?
    ) : TranscriptsAction
    data object OnResetFilters                        : TranscriptsAction
}
