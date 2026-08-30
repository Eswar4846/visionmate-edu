package com.visionmate.edu.speech.tts

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.visionmate.edu.accessibility.TalkBackState
import com.visionmate.edu.speech.language.AppLanguage
import java.util.Locale
import java.util.UUID

class AndroidTextToSpeechClient(
    private val context: Context,
    private val onEngineReady: () -> Unit,
    private val onEngineError: () -> Unit
) : TextToSpeechClient {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var engineReady = false
    private var speechRate = 1.0f
    private var lastSpoken: String? = null

    init {
        tts = TextToSpeech(context) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    engineReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = Unit
                        override fun onError(utteranceId: String?) = Unit
                    })
                    onEngineReady()
                } else {
                    engineReady = false
                    onEngineError()
                }
            }
        }
    }

    override fun speak(
        text: String,
        language: AppLanguage,
        forceOverTalkBack: Boolean
    ): SpeakResult {
        if (!engineReady || tts == null) return SpeakResult.Failed
        if (!forceOverTalkBack && TalkBackState.isExploreByTouchEnabled(context)) {
            return SpeakResult.SkippedBecauseTalkBack
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return SpeakResult.Failed

        val requested = localeFor(language)
        val langResult = tts?.setLanguage(requested)
        val fallback = langResult == TextToSpeech.LANG_MISSING_DATA ||
            langResult == TextToSpeech.LANG_NOT_SUPPORTED
        if (fallback) {
            val english = tts?.setLanguage(localeFor(AppLanguage.ENGLISH))
            if (english == TextToSpeech.LANG_MISSING_DATA ||
                english == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                tts?.language = Locale.US
            }
        }

        tts?.setSpeechRate(speechRate)
        lastSpoken = trimmed
        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle()
        val queued = tts?.speak(trimmed, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        return when {
            queued != TextToSpeech.SUCCESS -> SpeakResult.Failed
            fallback -> SpeakResult.FallbackToEnglish
            else -> SpeakResult.Spoken
        }
    }

    override fun repeatLast(language: AppLanguage, forceOverTalkBack: Boolean): SpeakResult {
        val previous = lastSpoken ?: return SpeakResult.NothingToRepeat
        return speak(previous, language, forceOverTalkBack)
    }

    override fun setRate(rate: SpeechRate) {
        speechRate = when (rate) {
            SpeechRate.NORMAL -> 1.0f
            SpeechRate.SLOW -> 0.65f
        }
        tts?.setSpeechRate(speechRate)
    }

    override fun stop() {
        runCatching { tts?.stop() }
    }

    override fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        engineReady = false
    }

    private fun localeFor(language: AppLanguage): Locale = Locale.forLanguageTag(language.bcp47)
}
