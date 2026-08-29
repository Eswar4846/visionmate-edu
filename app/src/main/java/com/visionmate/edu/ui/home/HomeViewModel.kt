package com.visionmate.edu.ui.home

import android.app.Application
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.visionmate.edu.R
import com.visionmate.edu.speech.language.AppLanguage
import com.visionmate.edu.speech.stt.AndroidSpeechToTextClient
import com.visionmate.edu.speech.stt.SpeechToTextEvent
import com.visionmate.edu.speech.stt.VoiceCommand
import com.visionmate.edu.speech.stt.VoiceCommandParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val statusMessage: String,
    val selectedMode: EducationMode? = null,
    val inputLanguage: AppLanguage = AppLanguage.ENGLISH,
    val isListening: Boolean = false,
    val lastHeard: String? = null,
    val showPrivacy: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val speechClient = AndroidSpeechToTextClient(application) { event ->
        viewModelScope.launch { onSpeechEvent(event) }
    }

    private val _uiState = MutableStateFlow(
        HomeUiState(statusMessage = app.getString(R.string.status_ready))
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onMicrophoneToggled() {
        if (_uiState.value.isListening) {
            stopListening(app.getString(R.string.status_listening_stopped))
        } else {
            startListening()
        }
    }

    fun startListening() {
        if (!speechClient.isAvailable()) {
            _uiState.update {
                it.copy(
                    isListening = false,
                    statusMessage = app.getString(R.string.error_speech_unavailable)
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isListening = true,
                statusMessage = app.getString(R.string.status_listening)
            )
        }
        speechClient.startListening(_uiState.value.inputLanguage.bcp47)
    }

    fun onMicrophonePermissionDenied() {
        _uiState.update {
            it.copy(
                isListening = false,
                statusMessage = app.getString(R.string.error_mic_permission_denied)
            )
        }
    }

    fun onModeSelected(mode: EducationMode) {
        val label = app.getString(mode.labelRes)
        _uiState.update {
            it.copy(
                selectedMode = mode,
                statusMessage = app.getString(R.string.mode_selected, label)
            )
        }
    }

    fun showPrivacy() {
        if (_uiState.value.isListening) {
            stopListening(null)
        }
        _uiState.update { it.copy(showPrivacy = true) }
    }

    fun hidePrivacy() {
        _uiState.update { it.copy(showPrivacy = false) }
    }

    override fun onCleared() {
        speechClient.release()
        super.onCleared()
    }

    private fun onSpeechEvent(event: SpeechToTextEvent) {
        when (event) {
            SpeechToTextEvent.ReadyForSpeech -> {
                _uiState.update {
                    it.copy(
                        isListening = true,
                        statusMessage = app.getString(R.string.status_listening)
                    )
                }
            }
            is SpeechToTextEvent.PartialResult -> {
                _uiState.update {
                    it.copy(
                        isListening = true,
                        statusMessage = app.getString(R.string.status_heard_partial, event.text)
                    )
                }
            }
            is SpeechToTextEvent.FinalResult -> handleFinalTranscript(event.text)
            is SpeechToTextEvent.Error -> {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        statusMessage = messageForSpeechError(event.code)
                    )
                }
            }
        }
    }

    private fun handleFinalTranscript(text: String) {
        when (val command = VoiceCommandParser.parse(text)) {
            VoiceCommand.WakeOnly -> {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        statusMessage = app.getString(R.string.status_wake_acknowledged)
                    )
                }
            }
            VoiceCommand.StopListening -> {
                stopListening(app.getString(R.string.status_listening_stopped))
            }
            VoiceCommand.ShowPrivacy -> {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        showPrivacy = true,
                        statusMessage = app.getString(R.string.status_privacy_opened)
                    )
                }
            }
            is VoiceCommand.SelectMode -> {
                val label = app.getString(command.mode.labelRes)
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        selectedMode = command.mode,
                        statusMessage = app.getString(R.string.status_voice_mode_selected, label)
                    )
                }
            }
            is VoiceCommand.SetInputLanguage -> {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        inputLanguage = command.language,
                        statusMessage = app.getString(
                            R.string.status_language_set,
                            languageLabel(command.language)
                        )
                    )
                }
            }
            is VoiceCommand.Heard -> {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = command.text,
                        statusMessage = app.getString(R.string.status_heard, command.text)
                    )
                }
            }
        }
    }

    private fun stopListening(statusMessage: String?) {
        speechClient.stopListening()
        _uiState.update {
            it.copy(
                isListening = false,
                statusMessage = statusMessage ?: it.statusMessage
            )
        }
    }

    private fun languageLabel(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> app.getString(R.string.language_english)
        AppLanguage.TELUGU -> app.getString(R.string.language_telugu)
        AppLanguage.TAMIL -> app.getString(R.string.language_tamil)
        AppLanguage.HINDI -> app.getString(R.string.language_hindi)
    }

    private fun messageForSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> app.getString(R.string.error_speech_audio)
        SpeechRecognizer.ERROR_CLIENT -> app.getString(R.string.error_speech_unavailable)
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            app.getString(R.string.error_mic_permission_denied)
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            app.getString(R.string.error_speech_network)
        SpeechRecognizer.ERROR_NO_MATCH -> app.getString(R.string.error_speech_no_match)
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> app.getString(R.string.error_speech_busy)
        SpeechRecognizer.ERROR_SERVER -> app.getString(R.string.error_speech_server)
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> app.getString(R.string.error_speech_timeout)
        else -> app.getString(R.string.error_speech_generic)
    }
}
