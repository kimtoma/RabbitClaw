package com.rabbitclaw.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rabbitclaw.app.audio.AudioPlayer
import com.rabbitclaw.app.audio.AudioRecorder
import com.rabbitclaw.app.network.BridgeClient
import com.rabbitclaw.app.settings.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settings: SettingsManager =
        (application as RabbitClawApp).settingsManager

    private val bridgeClient = BridgeClient(
        baseUrlProvider = { settings.bridgeUrl },
        authTokenProvider = { settings.authToken }
    )

    private val audioRecorder = AudioRecorder()
    private val audioPlayer = AudioPlayer()

    private val _uiState = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _uiState

    private val _conversations = MutableStateFlow<List<ConversationEntry>>(emptyList())
    val conversations: StateFlow<List<ConversationEntry>> = _conversations

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private var healthCheckJob: Job? = null
    private var errorDismissJob: Job? = null

    init {
        startHealthCheck()
    }

    fun startRecording() {
        if (_uiState.value != UiState.Idle) return
        audioRecorder.startRecording()
        _uiState.value = UiState.Recording
    }

    fun stopRecordingAndSend() {
        if (_uiState.value != UiState.Recording) return
        val wavBytes = audioRecorder.stopRecording()
        _uiState.value = UiState.Processing

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val response = bridgeClient.sendVoice(wavBytes)
                val imageUrls = BridgeClient.extractImageUrls(response.assistantReply)

                // Add user message
                if (response.userText.isNotBlank()) {
                    addConversation(ConversationEntry(
                        userText = response.userText,
                        assistantReply = null
                    ))
                }
                // Add assistant response
                addConversation(ConversationEntry(
                    userText = null,
                    assistantReply = response.assistantReply,
                    imageUrls = imageUrls
                ))

                _uiState.value = UiState.Playing
                audioPlayer.play(response.audioBytes) {
                    _uiState.value = UiState.Idle
                }
            } catch (e: Exception) {
                showError(e.message ?: "Voice request failed")
            }
        }
    }

    fun sendVision(jpegBytes: ByteArray) {
        _uiState.value = UiState.VisionProcessing

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val response = bridgeClient.sendVision(jpegBytes)
                val imageUrls = BridgeClient.extractImageUrls(response.assistantReply)

                addConversation(ConversationEntry(
                    userText = "[Camera capture]",
                    assistantReply = null
                ))
                addConversation(ConversationEntry(
                    userText = null,
                    assistantReply = response.assistantReply,
                    imageUrls = imageUrls
                ))

                _uiState.value = UiState.Playing
                audioPlayer.play(response.audioBytes) {
                    _uiState.value = UiState.Idle
                }
            } catch (e: Exception) {
                showError(e.message ?: "Vision request failed")
            }
        }
    }

    fun sendText(message: String) {
        if (message.isBlank()) return
        _uiState.value = UiState.Processing

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val response = bridgeClient.sendText(message)
                val imageUrls = BridgeClient.extractImageUrls(response.assistantReply)

                addConversation(ConversationEntry(
                    userText = response.userText,
                    assistantReply = null
                ))
                addConversation(ConversationEntry(
                    userText = null,
                    assistantReply = response.assistantReply,
                    imageUrls = imageUrls
                ))
                _uiState.value = UiState.Idle
            } catch (e: Exception) {
                showError(e.message ?: "Text request failed")
            }
        }
    }

    fun enterVisionMode() {
        if (_uiState.value != UiState.Idle) return
        _uiState.value = UiState.VisionPreview
    }

    fun exitVisionMode() {
        if (_uiState.value == UiState.VisionPreview) {
            _uiState.value = UiState.Idle
        }
    }

    private fun addConversation(entry: ConversationEntry) {
        _conversations.value = _conversations.value + entry
    }

    private fun showError(message: String) {
        _uiState.value = UiState.Error(message)
        errorDismissJob?.cancel()
        errorDismissJob = viewModelScope.launch {
            delay(3000)
            if (_uiState.value is UiState.Error) {
                _uiState.value = UiState.Idle
            }
        }
    }

    private fun startHealthCheck() {
        healthCheckJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val result = bridgeClient.checkHealth()
                _isConnected.value = result.connected
                delay(10_000)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioRecorder.release()
        audioPlayer.release()
        healthCheckJob?.cancel()
        errorDismissJob?.cancel()
    }
}
