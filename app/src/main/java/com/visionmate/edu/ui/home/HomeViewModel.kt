package com.visionmate.edu.ui.home

import android.app.Application
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.visionmate.edu.R
import com.visionmate.edu.ai.orchestrator.OrchestratorRequest
import com.visionmate.edu.ai.orchestrator.VisionMateEduOrchestrator
import com.visionmate.edu.ai.provider.ChatResult
import com.visionmate.edu.ai.provider.FailureReason
import com.visionmate.edu.ai.provider.OpenAiCompatibleChatProvider
import com.visionmate.edu.data.NetworkStatus
import com.visionmate.edu.education.tutor.EducationTutor
import com.visionmate.edu.speech.language.AppLanguage
import com.visionmate.edu.speech.stt.AndroidSpeechToTextClient
import com.visionmate.edu.speech.stt.SpeechToTextEvent
import com.visionmate.edu.speech.stt.VoiceCommand
import com.visionmate.edu.speech.stt.VoiceCommandParser
import com.visionmate.edu.speech.tts.AndroidTextToSpeechClient
import com.visionmate.edu.speech.tts.SpeakResult
import com.visionmate.edu.speech.tts.SpeechRate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val statusMessage: String,
    val selectedMode: EducationMode? = null,
    val inputLanguage: AppLanguage = AppLanguage.ENGLISH,
    val speechRate: SpeechRate = SpeechRate.NORMAL,
    val isListening: Boolean = false,
    val lastHeard: String? = null,
    val showPrivacy: Boolean = false,
    val isBusy: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val speechClient = AndroidSpeechToTextClient(application) { event ->
        viewModelScope.launch { onSpeechEvent(event) }
    }
    private val ttsClient = AndroidTextToSpeechClient(
        context = application,
        onEngineReady = {
            viewModelScope.launch {
                if (!_uiState.value.isListening) {
                    speakStatus(_uiState.value.statusMessage)
                }
            }
        },
        onEngineError = {
            _uiState.update {
                it.copy(statusMessage = app.getString(R.string.error_tts_unavailable))
            }
        }
    )

    private val chatProvider = OpenAiCompatibleChatProvider.fromBuildConfig()
    private val orchestrator = VisionMateEduOrchestrator(
        tutor = EducationTutor(chatProvider),
        networkStatus = NetworkStatus(application),
        aiConfigured = chatProvider.isConfigured
    )
    private var tutorJob: Job? = null

    private val _uiState = MutableStateFlow(
        HomeUiState(statusMessage = app.getString(R.string.status_ready))
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onMicrophoneToggled() {
        if (_uiState.value.isListening) {
            stopListening(app.getString(R.string.status_listening_stopped), speak = true)
        } else {
            startListening()
        }
    }

    fun startListening() {
        tutorJob?.cancel()
        ttsClient.stop()
        if (!speechClient.isAvailable()) {
            val message = app.getString(R.string.error_speech_unavailable)
            _uiState.update { it.copy(isListening = false, statusMessage = message) }
            speakStatus(message)
            return
        }
        _uiState.update {
            it.copy(
                isListening = true,
                isBusy = false,
                statusMessage = app.getString(R.string.status_listening)
            )
        }
        speechClient.startListening(_uiState.value.inputLanguage.bcp47)
    }

    fun onMicrophonePermissionDenied() {
        val message = app.getString(R.string.error_mic_permission_denied)
        _uiState.update { it.copy(isListening = false, statusMessage = message) }
        speakStatus(message)
    }

    fun onModeSelected(mode: EducationMode) {
        val message = promptForMode(mode)
        _uiState.update { it.copy(selectedMode = mode, statusMessage = message) }
        speakStatus(message)
    }

    fun onRepeatRequested() {
        when (ttsClient.repeatLast(_uiState.value.inputLanguage, forceOverTalkBack = true)) {
            SpeakResult.NothingToRepeat -> {
                val message = app.getString(R.string.status_nothing_to_repeat)
                _uiState.update { it.copy(statusMessage = message) }
                speakStatus(message)
            }
            SpeakResult.Failed -> Unit
            else -> Unit
        }
    }

    fun onSpeakSlowRequested() {
        ttsClient.setRate(SpeechRate.SLOW)
        val message = app.getString(R.string.status_speak_slow)
        _uiState.update { it.copy(speechRate = SpeechRate.SLOW, statusMessage = message) }
        speakStatus(message)
    }

    fun onSpeakNormalRequested() {
        ttsClient.setRate(SpeechRate.NORMAL)
        val message = app.getString(R.string.status_speak_normal)
        _uiState.update { it.copy(speechRate = SpeechRate.NORMAL, statusMessage = message) }
        speakStatus(message)
    }

    fun showPrivacy() {
        if (_uiState.value.isListening) {
            stopListening(null, speak = false)
        }
        val message = app.getString(R.string.status_privacy_opened)
        _uiState.update { it.copy(showPrivacy = true, statusMessage = message) }
        speakStatus(message)
    }

    fun hidePrivacy() {
        _uiState.update { it.copy(showPrivacy = false) }
    }

    override fun onCleared() {
        tutorJob?.cancel()
        speechClient.release()
        ttsClient.shutdown()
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
                val message = messageForSpeechError(event.code)
                _uiState.update { it.copy(isListening = false, statusMessage = message) }
                speakStatus(message)
            }
        }
    }

    private fun handleFinalTranscript(text: String) {
        when (val command = VoiceCommandParser.parse(text)) {
            VoiceCommand.WakeOnly -> {
                val message = app.getString(R.string.status_wake_acknowledged)
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, statusMessage = message)
                }
                speakStatus(message)
            }
            VoiceCommand.StopListening -> {
                stopListening(app.getString(R.string.status_listening_stopped), speak = true)
            }
            VoiceCommand.ShowPrivacy -> {
                val message = app.getString(R.string.status_privacy_opened)
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        showPrivacy = true,
                        statusMessage = message
                    )
                }
                speakStatus(message)
            }
            VoiceCommand.RepeatLast -> {
                _uiState.update { it.copy(isListening = false, lastHeard = text) }
                onRepeatRequested()
            }
            VoiceCommand.SpeakSlow -> {
                _uiState.update { it.copy(isListening = false, lastHeard = text) }
                onSpeakSlowRequested()
            }
            VoiceCommand.SpeakNormal -> {
                _uiState.update { it.copy(isListening = false, lastHeard = text) }
                onSpeakNormalRequested()
            }
            is VoiceCommand.SelectMode -> {
                val message = promptForMode(command.mode)
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        selectedMode = command.mode,
                        statusMessage = message
                    )
                }
                speakStatus(message)
            }
            is VoiceCommand.SetInputLanguage -> {
                val message = app.getString(
                    R.string.status_language_set,
                    languageLabel(command.language)
                )
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        inputLanguage = command.language,
                        statusMessage = message
                    )
                }
                speakStatus(message)
            }
            is VoiceCommand.TutorUtterance -> {
                val nextMode = _uiState.value.selectedMode ?: EducationMode.LEARN
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = command.text,
                        selectedMode = nextMode
                    )
                }
                askTutor(command.text)
            }
            is VoiceCommand.Heard -> {
                val decision = orchestrator.decide(
                    OrchestratorRequest(
                        transcript = command.text,
                        command = command,
                        selectedMode = _uiState.value.selectedMode
                    )
                )
                _uiState.update {
                    it.copy(isListening = false, lastHeard = command.text)
                }
                if (decision.useTutor) {
                    askTutor(command.text)
                } else {
                    val label = _uiState.value.selectedMode?.let { app.getString(it.labelRes) }.orEmpty()
                    val message = app.getString(R.string.status_mode_not_ready, label.ifBlank { command.text })
                    _uiState.update { it.copy(statusMessage = message) }
                    speakStatus(message)
                }
            }
        }
    }

    private fun askTutor(studentUtterance: String) {
        tutorJob?.cancel()
        tutorJob = viewModelScope.launch {
            val thinking = app.getString(R.string.status_thinking)
            _uiState.update { it.copy(isBusy = true, isListening = false, statusMessage = thinking) }
            speakStatus(thinking)
            try {
                val message = when (val result = orchestrator.teach(studentUtterance)) {
                    is ChatResult.Success -> result.text
                    is ChatResult.Failure -> messageForAiFailure(result.reason)
                }
                _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                speakStatus(message)
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw cancelled
            }
        }
    }

    private fun promptForMode(mode: EducationMode): String = when (mode) {
        EducationMode.LEARN -> app.getString(R.string.status_learn_ready)
        EducationMode.ASK -> app.getString(R.string.status_ask_ready)
        else -> app.getString(R.string.status_voice_mode_selected, app.getString(mode.labelRes))
    }

    private fun messageForAiFailure(reason: FailureReason): String = when (reason) {
        FailureReason.NOT_CONFIGURED -> app.getString(R.string.error_ai_not_configured)
        FailureReason.OFFLINE -> app.getString(R.string.error_ai_offline)
        FailureReason.UNAUTHORIZED -> app.getString(R.string.error_ai_unauthorized)
        FailureReason.RATE_LIMITED -> app.getString(R.string.error_ai_rate_limited)
        FailureReason.TIMEOUT -> app.getString(R.string.error_ai_timeout)
        FailureReason.SERVER -> app.getString(R.string.error_ai_server)
        FailureReason.EMPTY -> app.getString(R.string.error_ai_empty)
        FailureReason.UNKNOWN -> app.getString(R.string.error_ai_generic)
    }

    private fun stopListening(statusMessage: String?, speak: Boolean) {
        speechClient.stopListening()
        _uiState.update {
            it.copy(
                isListening = false,
                statusMessage = statusMessage ?: it.statusMessage
            )
        }
        if (speak && statusMessage != null) {
            speakStatus(statusMessage)
        }
    }

    private fun speakStatus(text: String, forceOverTalkBack: Boolean = false) {
        when (ttsClient.speak(text, _uiState.value.inputLanguage, forceOverTalkBack)) {
            SpeakResult.Failed,
            SpeakResult.FallbackToEnglish,
            SpeakResult.Spoken,
            SpeakResult.SkippedBecauseTalkBack,
            SpeakResult.NothingToRepeat -> Unit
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
