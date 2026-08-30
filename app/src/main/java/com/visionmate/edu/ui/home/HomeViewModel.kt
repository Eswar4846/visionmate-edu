package com.visionmate.edu.ui.home

import android.app.Application
import android.graphics.Bitmap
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
import com.visionmate.edu.ocr.DeviceImage
import com.visionmate.edu.ocr.MediaStoreImages
import com.visionmate.edu.ocr.MlKitOcrClient
import com.visionmate.edu.ocr.PageImageLoader
import com.visionmate.edu.ocr.PageText
import com.visionmate.edu.speech.language.AppLanguage
import com.visionmate.edu.speech.stt.AndroidSpeechToTextClient
import com.visionmate.edu.speech.stt.SpeechToTextEvent
import com.visionmate.edu.speech.stt.VoiceCommand
import com.visionmate.edu.speech.stt.VoiceCommandParser
import com.visionmate.edu.speech.tts.AndroidTextToSpeechClient
import com.visionmate.edu.speech.tts.SpeakResult
import com.visionmate.edu.speech.tts.SpeechRate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUiState(
    val statusMessage: String,
    val selectedMode: EducationMode? = null,
    val inputLanguage: AppLanguage = AppLanguage.ENGLISH,
    val outputLanguage: AppLanguage = AppLanguage.ENGLISH,
    val speechRate: SpeechRate = SpeechRate.NORMAL,
    val isListening: Boolean = false,
    val lastHeard: String? = null,
    val showPrivacy: Boolean = false,
    val isBusy: Boolean = false,
    val needsPageImage: Boolean = false,
    val needsLiveCamera: Boolean = false,
    val showLiveCamera: Boolean = false,
    val captureLiveFrame: Boolean = false,
    val liveCameraDiagramMode: Boolean = false,
    val showTranslateLanguagePicker: Boolean = false,
    val showDeviceGallery: Boolean = false,
    val galleryLoading: Boolean = false,
    val galleryImages: List<DeviceImage> = emptyList()
)

private enum class PageImagePurpose {
    READ,
    SUMMARIZE,
    EXPLAIN,
    TRANSLATE,
    DIAGRAM
}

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
                    speakSystem(_uiState.value.statusMessage)
                }
            }
        },
        onEngineError = {
            _uiState.update {
                it.copy(statusMessage = app.getString(R.string.error_tts_unavailable))
            }
        },
        onUtteranceFinished = {
            viewModelScope.launch { onTtsFinished() }
        }
    )

    private val chatProvider = OpenAiCompatibleChatProvider.fromBuildConfig()
    private val orchestrator = VisionMateEduOrchestrator(
        tutor = EducationTutor(chatProvider),
        networkStatus = NetworkStatus(application),
        aiConfigured = chatProvider.isConfigured
    )
    private var tutorJob: Job? = null
    private val ocrClient = MlKitOcrClient()
    private var ocrJob: Job? = null
    private var pageText: PageText? = null
    private var paragraphIndex = 0
    private var pendingPagePurpose = PageImagePurpose.READ
    private var capturePurpose = PageImagePurpose.READ
    private var afterTts: (() -> Unit)? = null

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
        afterTts = null
        tutorJob?.cancel()
        ocrJob?.cancel()
        ttsClient.stop()
        if (!speechClient.isAvailable()) {
            val message = app.getString(R.string.error_speech_unavailable)
            _uiState.update { it.copy(isListening = false, statusMessage = message) }
            speakSystem(message)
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
        speakSystem(message)
    }

    fun onCameraPermissionDenied() {
        closeLiveCamera()
        val message = app.getString(R.string.error_camera_permission_denied)
        _uiState.update { it.copy(statusMessage = message, isBusy = false) }
        speakSystem(message)
    }

    fun onModeSelected(mode: EducationMode) {
        if (mode == EducationMode.CAMERA) {
            requestLiveCamera()
            return
        }
        if (mode == EducationMode.TRANSLATE) {
            requestTranslate(askLanguage = true)
            return
        }
        if (mode == EducationMode.LIVE_TRANSLATE) {
            closeLiveCamera()
            val message = promptForMode(mode)
            _uiState.update { it.copy(selectedMode = mode, statusMessage = message) }
            speakSystem(message)
            return
        }
        closeLiveCamera()
        val message = promptForMode(mode)
        _uiState.update { it.copy(selectedMode = mode, statusMessage = message) }
        speakSystem(message)
    }

    fun onRepeatRequested() {
        when (ttsClient.repeatLast(_uiState.value.outputLanguage, forceOverTalkBack = true)) {
            SpeakResult.NothingToRepeat -> {
                val message = app.getString(R.string.status_nothing_to_repeat)
                _uiState.update { it.copy(statusMessage = message) }
                speakSystem(message)
            }
            SpeakResult.Failed -> Unit
            else -> Unit
        }
    }

    fun onSpeakSlowRequested() {
        ttsClient.setRate(SpeechRate.SLOW)
        val message = app.getString(R.string.status_speak_slow)
        _uiState.update { it.copy(speechRate = SpeechRate.SLOW, statusMessage = message) }
        speakSystem(message)
    }

    fun onSpeakNormalRequested() {
        ttsClient.setRate(SpeechRate.NORMAL)
        val message = app.getString(R.string.status_speak_normal)
        _uiState.update { it.copy(speechRate = SpeechRate.NORMAL, statusMessage = message) }
        speakSystem(message)
    }

    fun showPrivacy() {
        if (_uiState.value.isListening) {
            stopListening(null, speak = false)
        }
        val message = app.getString(R.string.status_privacy_opened)
        _uiState.update { it.copy(showPrivacy = true, statusMessage = message) }
        speakSystem(message)
    }

    fun hidePrivacy() {
        _uiState.update { it.copy(showPrivacy = false) }
    }

    fun onPageImageRequestConsumed() {
        _uiState.update { it.copy(needsPageImage = false) }
    }

    fun onLiveCameraRequestConsumed() {
        _uiState.update { it.copy(needsLiveCamera = false) }
    }

    private fun requestLiveCameraFor(purpose: PageImagePurpose) {
        pendingPagePurpose = purpose
        closeDeviceGallery()
        val message = when (purpose) {
            PageImagePurpose.TRANSLATE -> app.getString(
                R.string.status_translate_capture,
                languageLabel(_uiState.value.outputLanguage)
            )
            PageImagePurpose.DIAGRAM -> app.getString(R.string.status_diagram_camera)
            else -> app.getString(R.string.status_live_camera)
        }
        val mode = when (purpose) {
            PageImagePurpose.TRANSLATE -> EducationMode.TRANSLATE
            PageImagePurpose.DIAGRAM -> EducationMode.CAMERA
            else -> EducationMode.CAMERA
        }
        _uiState.update {
            it.copy(
                selectedMode = mode,
                needsLiveCamera = true,
                statusMessage = message,
                captureLiveFrame = false,
                liveCameraDiagramMode = purpose == PageImagePurpose.DIAGRAM
            )
        }
        speakSystem(message)
    }

    fun openLiveCamera() {
        val translating = pendingPagePurpose == PageImagePurpose.TRANSLATE
        _uiState.update {
            it.copy(
                showLiveCamera = true,
                needsLiveCamera = false,
                selectedMode = if (translating) EducationMode.TRANSLATE else EducationMode.CAMERA
            )
        }
    }

    fun closeLiveCamera() {
        _uiState.update {
            it.copy(
                showLiveCamera = false,
                needsLiveCamera = false,
                captureLiveFrame = false
            )
        }
    }

    fun requestReadCapture() {
        requestLiveCapture(PageImagePurpose.READ)
    }

    private fun requestLiveCapture(purpose: PageImagePurpose? = null) {
        if (purpose != null) {
            pendingPagePurpose = purpose
        }
        capturePurpose = pendingPagePurpose
        tutorJob?.cancel()
        ocrJob?.cancel()
        if (_uiState.value.isListening) {
            stopListening(null, speak = false)
        }
        val mode = when (capturePurpose) {
            PageImagePurpose.TRANSLATE -> EducationMode.TRANSLATE
            PageImagePurpose.DIAGRAM -> EducationMode.CAMERA
            else -> EducationMode.READ
        }
        _uiState.update {
            it.copy(
                captureLiveFrame = true,
                selectedMode = mode,
                isBusy = false,
                liveCameraDiagramMode = capturePurpose == PageImagePurpose.DIAGRAM
            )
        }
    }

    fun requestDiagram() {
        _uiState.update { it.copy(selectedMode = EducationMode.CAMERA) }
        if (_uiState.value.showLiveCamera) {
            requestLiveCapture(PageImagePurpose.DIAGRAM)
            return
        }
        requestLiveCameraFor(PageImagePurpose.DIAGRAM)
    }

    fun swapLanguages(resumeListening: Boolean? = null) {
        val live = _uiState.value.selectedMode == EducationMode.LIVE_TRANSLATE
        val restartListen = resumeListening ?: (
            live && (_uiState.value.isListening || _uiState.value.isBusy)
        )
        tutorJob?.cancel()
        haltSpeechForLanguageChange()
        val previousInput = _uiState.value.inputLanguage
        val previousOutput = _uiState.value.outputLanguage
        val message = app.getString(
            R.string.status_languages_swapped,
            languageLabel(previousOutput),
            languageLabel(previousInput)
        )
        _uiState.update {
            it.copy(
                inputLanguage = previousOutput,
                outputLanguage = previousInput,
                statusMessage = message
            )
        }
        speakSystem(message, then = if (restartListen) ({ startListening() }) else null)
    }

    fun onInputLanguageSelected(language: AppLanguage) {
        val restartListen = _uiState.value.isListening
        if (restartListen) {
            haltSpeechForLanguageChange()
        }
        val message = app.getString(R.string.status_input_language_set, languageLabel(language))
        _uiState.update {
            it.copy(inputLanguage = language, statusMessage = message)
        }
        speakSystem(message, then = if (restartListen) ({ startListening() }) else null)
    }

    fun onOutputLanguageSelected(language: AppLanguage) {
        val message = app.getString(R.string.status_output_language_set, languageLabel(language))
        _uiState.update {
            it.copy(outputLanguage = language, statusMessage = message)
        }
        speakSystem(message)
    }

    fun hideTranslateLanguagePicker() {
        _uiState.update { it.copy(showTranslateLanguagePicker = false) }
    }

    fun onTranslateLanguagePicked(language: AppLanguage) {
        _uiState.update {
            it.copy(
                showTranslateLanguagePicker = false,
                outputLanguage = language,
                selectedMode = EducationMode.TRANSLATE
            )
        }
        startTranslate()
    }

    fun requestTranslate(askLanguage: Boolean = true) {
        _uiState.update { it.copy(selectedMode = EducationMode.TRANSLATE) }
        if (askLanguage) {
            val message = app.getString(R.string.status_choose_translate_language)
            _uiState.update {
                it.copy(showTranslateLanguagePicker = true, statusMessage = message)
            }
            speakSystem(message)
            return
        }
        startTranslate()
    }

    private fun startTranslate() {
        if (_uiState.value.showLiveCamera) {
            pendingPagePurpose = PageImagePurpose.TRANSLATE
            requestLiveCapture()
            return
        }
        val page = pageText
        if (page != null && page.isReadable) {
            speakOrTranslatePage(page)
            return
        }
        requestLiveCameraFor(PageImagePurpose.TRANSLATE)
    }

    fun requestLiveCamera() {
        requestLiveCameraFor(PageImagePurpose.READ)
    }

    fun onLiveCaptureConsumed() {
        _uiState.update { it.copy(captureLiveFrame = false) }
    }

    fun onLiveFrameCaptured(bitmap: android.graphics.Bitmap) {
        closeLiveCamera()
        onPageBitmapReady(bitmap)
    }

    fun onLiveCaptureFailed() {
        val message = app.getString(R.string.error_live_camera_capture)
        _uiState.update { it.copy(statusMessage = message, captureLiveFrame = false) }
        speakSystem(message)
    }

    fun openDeviceGallery() {
        _uiState.update {
            it.copy(
                showDeviceGallery = true,
                galleryLoading = true,
                galleryImages = emptyList()
            )
        }
        viewModelScope.launch {
            val images = withContext(Dispatchers.IO) { MediaStoreImages.load(app) }
            _uiState.update {
                it.copy(galleryLoading = false, galleryImages = images)
            }
        }
    }

    fun closeDeviceGallery() {
        _uiState.update {
            it.copy(
                showDeviceGallery = false,
                galleryLoading = false,
                galleryImages = emptyList()
            )
        }
    }

    fun onGalleryImageSelected(image: DeviceImage) {
        closeDeviceGallery()
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                PageImageLoader.readAllBytes(app, image.uri)
            }
            onPageBytesReady(bytes)
        }
    }

    fun onChoosePagePhoto() {
        requestPageImage(PageImagePurpose.READ)
    }

    fun onPagePickCancelled() {
        val message = app.getString(R.string.status_page_image_cancelled)
        _uiState.update { it.copy(statusMessage = message, isBusy = false) }
        speakSystem(message)
    }

    fun onPageBitmapReady(bitmap: Bitmap?) {
        if (bitmap == null) {
            val message = app.getString(R.string.error_ocr_load)
            _uiState.update { it.copy(statusMessage = message, isBusy = false) }
            speakSystem(message)
            return
        }
        if (capturePurpose == PageImagePurpose.DIAGRAM) {
            explainDiagramFromBitmap(bitmap)
            return
        }
        ocrJob?.cancel()
        ocrJob = viewModelScope.launch {
            val scanning = app.getString(R.string.status_ocr_scanning)
            _uiState.update { it.copy(isBusy = true, statusMessage = scanning) }
            speakSystem(scanning)
            val language = _uiState.value.inputLanguage
            val result = withContext(Dispatchers.IO) {
                ocrClient.recognize(bitmap, language)
            }
            bitmap.recycle()
            result.fold(
                onSuccess = { page -> handleOcrSuccess(page) },
                onFailure = {
                    val message = app.getString(R.string.error_ocr_failed)
                    _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                    speakSystem(message)
                }
            )
        }
    }

    fun onPageBytesReady(bytes: ByteArray?) {
        if (bytes == null || bytes.isEmpty()) {
            val message = app.getString(R.string.error_ocr_load)
            _uiState.update { it.copy(statusMessage = message, isBusy = false) }
            speakSystem(message)
            return
        }
        ocrJob?.cancel()
        ocrJob = viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                PageImageLoader.decodeBytes(bytes)
            }
            if (bitmap == null) {
                val message = app.getString(R.string.error_ocr_decode)
                _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                speakSystem(message)
                return@launch
            }
            if (pendingPagePurpose == PageImagePurpose.DIAGRAM) {
                capturePurpose = PageImagePurpose.DIAGRAM
                explainDiagramFromBitmap(bitmap)
                return@launch
            }
            val scanning = app.getString(R.string.status_ocr_scanning)
            _uiState.update { it.copy(isBusy = true, statusMessage = scanning) }
            speakSystem(scanning)
            val language = _uiState.value.inputLanguage
            val result = withContext(Dispatchers.IO) {
                ocrClient.recognize(bitmap, language)
            }
            bitmap.recycle()
            result.fold(
                onSuccess = { page -> handleOcrSuccess(page) },
                onFailure = {
                    val message = app.getString(R.string.error_ocr_failed)
                    _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                    speakSystem(message)
                }
            )
        }
    }

    override fun onCleared() {
        tutorJob?.cancel()
        ocrJob?.cancel()
        ocrClient.close()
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
                speakSystem(message)
            }
        }
    }

    private fun handleFinalTranscript(text: String) {
        val command = VoiceCommandParser.parse(text)
        if (
            _uiState.value.selectedMode == EducationMode.LIVE_TRANSLATE &&
            isLiveTranslateSpeech(command)
        ) {
            _uiState.update { it.copy(isListening = false, lastHeard = text) }
            translateLiveSpeech(text)
            return
        }
        when (command) {
            VoiceCommand.WakeOnly -> {
                val message = app.getString(R.string.status_wake_acknowledged)
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, statusMessage = message)
                }
                speakSystem(message)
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
                speakSystem(message)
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
            VoiceCommand.SwapLanguages -> {
                _uiState.update { it.copy(isListening = false, lastHeard = text) }
                swapLanguages(
                    resumeListening = _uiState.value.selectedMode == EducationMode.LIVE_TRANSLATE
                )
            }
            is VoiceCommand.SelectMode -> {
                _uiState.update { it.copy(isListening = false, lastHeard = text) }
                onModeSelected(command.mode)
            }
            is VoiceCommand.SetInputLanguage -> {
                val message = app.getString(
                    R.string.status_input_language_set,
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
                speakSystem(message)
            }
            is VoiceCommand.SetOutputLanguage -> {
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        outputLanguage = command.language
                    )
                }
                if (command.reexplain) {
                    if (_uiState.value.selectedMode == EducationMode.TRANSLATE) {
                        requestTranslate(askLanguage = false)
                    } else {
                        askTutor(
                            app.getString(
                                R.string.tutor_reexplain_in_language,
                                command.language.englishName
                            )
                        )
                    }
                } else {
                    val message = app.getString(
                        R.string.status_output_language_set,
                        languageLabel(command.language)
                    )
                    _uiState.update { it.copy(statusMessage = message) }
                    speakSystem(message)
                }
            }
            is VoiceCommand.SetBothLanguages -> {
                val message = app.getString(
                    R.string.status_both_languages_set,
                    languageLabel(command.language)
                )
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = text,
                        inputLanguage = command.language,
                        outputLanguage = command.language,
                        statusMessage = message
                    )
                }
                speakSystem(message)
            }
            is VoiceCommand.TutorUtterance -> {
                val nextMode = _uiState.value.selectedMode ?: EducationMode.LEARN
                _uiState.update {
                    it.copy(
                        isListening = false,
                        lastHeard = command.text,
                        selectedMode = nextMode,
                        outputLanguage = command.preferredOutput ?: it.outputLanguage
                    )
                }
                askTutor(command.text)
            }
            VoiceCommand.ReadPage -> {
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, selectedMode = EducationMode.READ)
                }
                if (_uiState.value.showLiveCamera) {
                    requestReadCapture()
                } else {
                    requestPageImage(PageImagePurpose.READ)
                }
            }
            VoiceCommand.ReadNextParagraph -> {
                _uiState.update { it.copy(isListening = false, lastHeard = text) }
                readNextParagraph()
            }
            VoiceCommand.SummarizePage -> {
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, selectedMode = EducationMode.READ)
                }
                summarizeOrCapture(PageImagePurpose.SUMMARIZE)
            }
            VoiceCommand.ExplainPage -> {
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, selectedMode = EducationMode.READ)
                }
                summarizeOrCapture(PageImagePurpose.EXPLAIN)
            }
            VoiceCommand.ExplainDiagram -> {
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, selectedMode = EducationMode.CAMERA)
                }
                requestDiagram()
            }
            is VoiceCommand.TranslatePage -> {
                _uiState.update {
                    it.copy(isListening = false, lastHeard = text, selectedMode = EducationMode.TRANSLATE)
                }
                if (command.output != null) {
                    _uiState.update { it.copy(outputLanguage = command.output) }
                    requestTranslate(askLanguage = false)
                } else {
                    requestTranslate(askLanguage = true)
                }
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
                if (_uiState.value.showLiveCamera) {
                    if (_uiState.value.selectedMode == EducationMode.TRANSLATE ||
                        pendingPagePurpose == PageImagePurpose.TRANSLATE
                    ) {
                        requestLiveCapture()
                    } else {
                        requestDiagram()
                    }
                } else if (_uiState.value.selectedMode == EducationMode.READ) {
                    requestPageImage(PageImagePurpose.READ)
                } else if (_uiState.value.selectedMode == EducationMode.TRANSLATE) {
                    requestTranslate(askLanguage = false)
                } else if (decision.useTutor) {
                    askTutor(command.text)
                } else {
                    val label = _uiState.value.selectedMode?.let { app.getString(it.labelRes) }.orEmpty()
                    val message = app.getString(R.string.status_mode_not_ready, label.ifBlank { command.text })
                    _uiState.update { it.copy(statusMessage = message) }
                    speakSystem(message)
                }
            }
        }
    }

    private fun isLiveTranslateSpeech(command: VoiceCommand): Boolean = when (command) {
        VoiceCommand.StopListening,
        VoiceCommand.ShowPrivacy,
        VoiceCommand.RepeatLast,
        VoiceCommand.SpeakSlow,
        VoiceCommand.SpeakNormal,
        VoiceCommand.SwapLanguages,
        VoiceCommand.WakeOnly,
        VoiceCommand.ExplainDiagram,
        VoiceCommand.ReadPage,
        VoiceCommand.ExplainPage,
        VoiceCommand.SummarizePage,
        VoiceCommand.ReadNextParagraph,
        is VoiceCommand.SelectMode,
        is VoiceCommand.SetInputLanguage,
        is VoiceCommand.SetOutputLanguage,
        is VoiceCommand.SetBothLanguages -> false
        else -> true
    }

    private fun translateLiveSpeech(source: String) {
        val output = _uiState.value.outputLanguage
        val input = _uiState.value.inputLanguage
        if (input == output) {
            _uiState.update { it.copy(statusMessage = source, isBusy = false) }
            speakTranslation(source, output)
            return
        }
        tutorJob?.cancel()
        tutorJob = viewModelScope.launch {
            val thinking = app.getString(
                R.string.status_live_translating,
                languageLabel(output)
            )
            _uiState.update { it.copy(isBusy = true, isListening = false, statusMessage = thinking) }
            try {
                when (val result = orchestrator.translateSpeech(source, output)) {
                    is ChatResult.Success -> {
                        _uiState.update { it.copy(isBusy = false, statusMessage = result.text) }
                        speakTranslation(result.text, output)
                    }
                    is ChatResult.Failure -> {
                        val message = messageForAiFailure(result.reason)
                        _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                        speakSystem(message)
                    }
                }
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw cancelled
            }
        }
    }

    private fun speakTranslation(text: String, language: AppLanguage) {
        speakThen(text, language, forceOverTalkBack = false) {
            onSpokenTranslationFinished()
        }
    }

    private fun onTtsFinished() {
        val action = afterTts
        afterTts = null
        action?.invoke()
    }

    private fun onSpokenTranslationFinished() {
        if (
            _uiState.value.selectedMode == EducationMode.LIVE_TRANSLATE &&
            !_uiState.value.isListening &&
            !_uiState.value.isBusy
        ) {
            startListening()
        }
    }

    private fun askTutor(studentUtterance: String) {
        tutorJob?.cancel()
        tutorJob = viewModelScope.launch {
            val thinking = app.getString(R.string.status_thinking)
            _uiState.update { it.copy(isBusy = true, isListening = false, statusMessage = thinking) }
            speakSystem(thinking)
            try {
                when (val result = orchestrator.teach(
                    studentUtterance,
                    _uiState.value.outputLanguage
                )) {
                    is ChatResult.Success -> {
                        _uiState.update { it.copy(isBusy = false, statusMessage = result.text) }
                        speakTutor(result.text)
                    }
                    is ChatResult.Failure -> {
                        val message = messageForAiFailure(result.reason)
                        _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                        speakSystem(message)
                    }
                }
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw cancelled
            }
        }
    }

    private fun promptForMode(mode: EducationMode): String = when (mode) {
        EducationMode.LEARN -> app.getString(R.string.status_learn_ready)
        EducationMode.ASK -> app.getString(R.string.status_ask_ready)
        EducationMode.READ -> app.getString(R.string.status_read_ready)
        EducationMode.CAMERA -> app.getString(R.string.status_live_camera)
        EducationMode.TRANSLATE -> app.getString(
            R.string.status_translate_ready,
            languageLabel(_uiState.value.outputLanguage)
        )
        EducationMode.LIVE_TRANSLATE -> app.getString(
            R.string.status_live_translate_ready,
            languageLabel(_uiState.value.inputLanguage),
            languageLabel(_uiState.value.outputLanguage)
        )
        else -> app.getString(R.string.status_voice_mode_selected, app.getString(mode.labelRes))
    }

    private fun requestPageImage(purpose: PageImagePurpose) {
        pendingPagePurpose = purpose
        val message = app.getString(R.string.status_choose_page_photo)
        _uiState.update {
            it.copy(
                selectedMode = EducationMode.READ,
                needsPageImage = true,
                statusMessage = message
            )
        }
        speakSystem(message)
    }

    private fun summarizeOrCapture(purpose: PageImagePurpose) {
        val page = pageText
        if (page == null || !page.isReadable) {
            requestPageImage(purpose)
            return
        }
        when (purpose) {
            PageImagePurpose.SUMMARIZE -> askTutor(app.getString(R.string.tutor_summarize_page, page.fullText.take(3500)))
            PageImagePurpose.EXPLAIN -> askTutor(app.getString(R.string.tutor_explain_page, page.fullText.take(3500)))
            PageImagePurpose.READ -> speakPage(page)
            PageImagePurpose.TRANSLATE -> speakOrTranslatePage(page)
            PageImagePurpose.DIAGRAM -> requestDiagram()
        }
    }

    private fun handleOcrSuccess(page: PageText) {
        if (!page.isReadable) {
            val message = app.getString(R.string.error_ocr_unclear)
            _uiState.update { it.copy(isBusy = false, statusMessage = message) }
            speakSystem(message)
            return
        }
        pageText = page
        paragraphIndex = 0
        val mode = if (pendingPagePurpose == PageImagePurpose.TRANSLATE) {
            EducationMode.TRANSLATE
        } else {
            EducationMode.READ
        }
        _uiState.update { it.copy(isBusy = false, selectedMode = mode) }
        when (pendingPagePurpose) {
            PageImagePurpose.READ -> speakPage(page)
            PageImagePurpose.SUMMARIZE -> askTutor(app.getString(R.string.tutor_summarize_page, page.fullText.take(3500)))
            PageImagePurpose.EXPLAIN -> askTutor(app.getString(R.string.tutor_explain_page, page.fullText.take(3500)))
            PageImagePurpose.TRANSLATE -> speakOrTranslatePage(page)
            PageImagePurpose.DIAGRAM -> requestDiagram()
        }
    }

    private fun explainDiagramFromBitmap(bitmap: Bitmap) {
        tutorJob?.cancel()
        ocrJob?.cancel()
        tutorJob = viewModelScope.launch {
            val looking = app.getString(R.string.status_diagram_looking)
            _uiState.update { it.copy(isBusy = true, isListening = false, statusMessage = looking) }
            speakSystem(looking)
            val working = withContext(Dispatchers.IO) {
                PageImageLoader.softwareArgbCopy(bitmap)
            }
            if (working !== bitmap) {
                bitmap.recycle()
            }
            val jpeg = withContext(Dispatchers.IO) {
                PageImageLoader.toVisionJpegBase64(working)
            }
            val printedLabels = withContext(Dispatchers.IO) {
                ocrClient.recognize(working, _uiState.value.inputLanguage)
                    .getOrNull()
                    ?.fullText
                    .orEmpty()
            }
            working.recycle()
            if (jpeg.isNullOrBlank()) {
                val message = app.getString(R.string.error_diagram_prepare)
                _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                speakSystem(message)
                return@launch
            }
            try {
                when (val result = orchestrator.explainDiagram(
                    jpeg,
                    _uiState.value.outputLanguage,
                    printedLabels
                )) {
                    is ChatResult.Success -> {
                        _uiState.update { it.copy(isBusy = false, statusMessage = result.text) }
                        speakTutor(result.text)
                    }
                    is ChatResult.Failure -> {
                        val message = messageForAiFailure(result.reason)
                        _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                        speakSystem(message)
                    }
                }
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw cancelled
            }
        }
    }

    private fun speakOrTranslatePage(page: PageText) {
        val output = _uiState.value.outputLanguage
        val sourceLanguage = scriptLanguage(page.fullText)
        if (sourceLanguage == output) {
            val message = app.getString(
                R.string.status_translate_same_language,
                languageLabel(output)
            )
            _uiState.update { it.copy(statusMessage = message) }
            speakPage(page)
            return
        }
        translatePageWithAi(page, output)
    }

    private fun translatePageWithAi(page: PageText, output: AppLanguage) {
        tutorJob?.cancel()
        tutorJob = viewModelScope.launch {
            val thinking = app.getString(
                R.string.status_translating,
                languageLabel(output)
            )
            _uiState.update { it.copy(isBusy = true, isListening = false, statusMessage = thinking) }
            speakSystem(thinking)
            try {
                when (val result = orchestrator.translatePage(page.fullText, output)) {
                    is ChatResult.Success -> {
                        _uiState.update { it.copy(isBusy = false, statusMessage = result.text) }
                        speakTutor(result.text)
                    }
                    is ChatResult.Failure -> {
                        val message = messageForAiFailure(result.reason)
                        _uiState.update { it.copy(isBusy = false, statusMessage = message) }
                        speakSystem(message)
                    }
                }
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw cancelled
            }
        }
    }

    private fun speakPage(page: PageText) {
        val spoken = if (page.fullText.length <= 1800) {
            page.fullText
        } else {
            val first = page.paragraphs.firstOrNull().orEmpty()
            paragraphIndex = 1
            app.getString(R.string.status_ocr_first_paragraph, first)
        }
        _uiState.update { it.copy(statusMessage = spoken) }
        speakSource(spoken)
    }

    private fun readNextParagraph() {
        val page = pageText
        if (page == null || page.paragraphs.isEmpty()) {
            val message = app.getString(R.string.error_ocr_no_page)
            _uiState.update { it.copy(statusMessage = message) }
            speakSystem(message)
            return
        }
        if (paragraphIndex >= page.paragraphs.size) {
            val message = app.getString(R.string.status_ocr_end)
            _uiState.update { it.copy(statusMessage = message) }
            speakSystem(message)
            return
        }
        val paragraph = page.paragraphs[paragraphIndex]
        paragraphIndex += 1
        _uiState.update { it.copy(statusMessage = paragraph) }
        speakSource(paragraph)
    }

    private fun speakSource(text: String) {
        ttsClient.speak(text, scriptLanguage(text), forceOverTalkBack = false)
    }

    private fun scriptLanguage(text: String): AppLanguage {
        var telugu = 0
        var tamil = 0
        var hindi = 0
        for (char in text) {
            when (char.code) {
                in 0x0C00..0x0C7F -> telugu++
                in 0x0B80..0x0BFF -> tamil++
                in 0x0900..0x097F -> hindi++
            }
        }
        val best = maxOf(telugu, tamil, hindi)
        return when {
            best == 0 -> AppLanguage.ENGLISH
            telugu == best -> AppLanguage.TELUGU
            tamil == best -> AppLanguage.TAMIL
            else -> AppLanguage.HINDI
        }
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
            speakSystem(statusMessage)
        }
    }

    private fun haltSpeechForLanguageChange() {
        afterTts = null
        speechClient.stopListening()
        ttsClient.stop()
        _uiState.update { it.copy(isListening = false, isBusy = false) }
    }

    private fun speakSystem(
        text: String,
        forceOverTalkBack: Boolean = false,
        then: (() -> Unit)? = null
    ) {
        speakThen(text, AppLanguage.ENGLISH, forceOverTalkBack, then)
    }

    private fun speakThen(
        text: String,
        language: AppLanguage,
        forceOverTalkBack: Boolean,
        then: (() -> Unit)?
    ) {
        afterTts = then
        val spoken = ttsClient.speak(
            text,
            language,
            forceOverTalkBack,
            notifyWhenFinished = then != null
        )
        if (
            then != null &&
            (spoken == SpeakResult.SkippedBecauseTalkBack || spoken == SpeakResult.Failed)
        ) {
            afterTts = null
            then()
        }
    }

    private fun speakTutor(text: String) {
        afterTts = null
        ttsClient.speak(text, _uiState.value.outputLanguage, forceOverTalkBack = false)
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
