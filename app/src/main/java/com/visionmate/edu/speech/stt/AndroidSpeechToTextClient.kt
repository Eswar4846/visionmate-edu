package com.visionmate.edu.speech.stt

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class AndroidSpeechToTextClient(
    private val context: Context,
    private val onEvent: (SpeechToTextEvent) -> Unit
) : SpeechToTextClient {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var session = 0

    override fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    override fun startListening(languageTag: String, preferOffline: Boolean) {
        mainHandler.post {
            stopInternal()
            if (!isAvailable()) {
                onEvent(SpeechToTextEvent.Error(SpeechRecognizer.ERROR_CLIENT))
                return@post
            }
            val created = SpeechRecognizer.createSpeechRecognizer(context)
            created.setRecognitionListener(Listener(session))
            recognizer = created
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                if (preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            created.startListening(intent)
        }
    }

    override fun stopListening() {
        mainHandler.post { stopInternal() }
    }

    override fun release() {
        mainHandler.post { stopInternal() }
    }

    private fun stopInternal() {
        session += 1
        recognizer?.setRecognitionListener(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private inner class Listener(private val sessionId: Int) : RecognitionListener {
        private fun isCurrent(): Boolean = sessionId == session

        override fun onReadyForSpeech(params: Bundle?) {
            if (!isCurrent()) return
            onEvent(SpeechToTextEvent.ReadyForSpeech)
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (!isCurrent()) return
            stopInternal()
            onEvent(SpeechToTextEvent.Error(error))
        }

        override fun onResults(results: Bundle?) {
            if (!isCurrent()) return
            val text = firstResult(results)
            stopInternal()
            if (text.isNullOrBlank()) {
                onEvent(SpeechToTextEvent.Error(SpeechRecognizer.ERROR_NO_MATCH))
            } else {
                onEvent(SpeechToTextEvent.FinalResult(text))
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isCurrent()) return
            val text = firstResult(partialResults)
            if (!text.isNullOrBlank()) {
                onEvent(SpeechToTextEvent.PartialResult(text))
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun firstResult(bundle: Bundle?): String? {
        val values = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        return values?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }
}
