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
    private val onEngineError: () -> Unit,
    private val onUtteranceFinished: () -> Unit = {}
) : TextToSpeechClient {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var engineReady = false
    private var speechRate = 1.0f
    private var lastSpoken: String? = null
    private var notifyWhenDoneId: String? = null

    init {
        tts = TextToSpeech(context) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    engineReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            mainHandler.post { finishIfTracked(utteranceId, invoke = true) }
                        }
                        override fun onError(utteranceId: String?) {
                            mainHandler.post { finishIfTracked(utteranceId, invoke = true) }
                        }
                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            mainHandler.post { finishIfTracked(utteranceId, invoke = false) }
                        }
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
        forceOverTalkBack: Boolean,
        notifyWhenFinished: Boolean
    ): SpeakResult {
        if (!engineReady || tts == null) return SpeakResult.Failed
        if (!forceOverTalkBack && TalkBackState.isExploreByTouchEnabled(context)) {
            notifyWhenDoneId = null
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
        notifyWhenDoneId = if (notifyWhenFinished) utteranceId else null
        val params = Bundle()
        val queued = tts?.speak(trimmed, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (queued != TextToSpeech.SUCCESS) {
            notifyWhenDoneId = null
            return SpeakResult.Failed
        }
        return if (fallback) SpeakResult.FallbackToEnglish else SpeakResult.Spoken
    }

    override fun repeatLast(language: AppLanguage, forceOverTalkBack: Boolean): SpeakResult {
        val previous = lastSpoken ?: return SpeakResult.NothingToRepeat
        return speak(previous, language, forceOverTalkBack, notifyWhenFinished = false)
    }

    override fun setRate(rate: SpeechRate) {
        speechRate = when (rate) {
            SpeechRate.NORMAL -> 1.0f
            SpeechRate.SLOW -> 0.65f
        }
        tts?.setSpeechRate(speechRate)
    }

    override fun stop() {
        notifyWhenDoneId = null
        runCatching { tts?.stop() }
    }

    override fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        engineReady = false
    }

    private fun localeFor(language: AppLanguage): Locale = Locale.forLanguageTag(language.bcp47)

    private fun finishIfTracked(utteranceId: String?, invoke: Boolean) {
        if (utteranceId == null || utteranceId != notifyWhenDoneId) return
        notifyWhenDoneId = null
        if (invoke) onUtteranceFinished()
    }
}
