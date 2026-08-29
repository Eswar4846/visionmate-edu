package com.visionmate.edu.speech.stt

interface SpeechToTextClient {
    fun isAvailable(): Boolean
    fun startListening(languageTag: String)
    fun stopListening()
    fun release()
}
