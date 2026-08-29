package com.visionmate.edu.speech.stt

sealed interface SpeechToTextEvent {
    data object ReadyForSpeech : SpeechToTextEvent
    data class PartialResult(val text: String) : SpeechToTextEvent
    data class FinalResult(val text: String) : SpeechToTextEvent
    data class Error(val code: Int) : SpeechToTextEvent
}
