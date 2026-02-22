package com.rabbitclaw.app

sealed interface UiState {
    data object Idle : UiState
    data object Recording : UiState
    data object Processing : UiState
    data object Playing : UiState
    data object VisionPreview : UiState
    data object VisionProcessing : UiState
    data class Error(val message: String) : UiState
}
