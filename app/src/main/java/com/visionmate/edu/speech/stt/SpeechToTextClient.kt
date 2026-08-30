package com.visionmate.edu.speech.stt

interface SpeechToTextClient {
    fun isAvailable(): Boolean
    fun startListening(languageTag: String, preferOffline: Boolean = false)
    fun stopListening()
    fun release()
}
