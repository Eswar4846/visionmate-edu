package com.visionmate.edu.speech.tts

import com.visionmate.edu.speech.language.AppLanguage

enum class SpeechRate {
    NORMAL,
    SLOW
}

sealed interface SpeakResult {
    data object Spoken : SpeakResult
    data object FallbackToEnglish : SpeakResult
    data object SkippedBecauseTalkBack : SpeakResult
    data object Failed : SpeakResult
    data object NothingToRepeat : SpeakResult
}

interface TextToSpeechClient {
    fun speak(
        text: String,
        language: AppLanguage,
        forceOverTalkBack: Boolean = false,
        notifyWhenFinished: Boolean = false
    ): SpeakResult
    fun repeatLast(language: AppLanguage, forceOverTalkBack: Boolean = true): SpeakResult
    fun setRate(rate: SpeechRate)
    fun stop()
    fun shutdown()
}
