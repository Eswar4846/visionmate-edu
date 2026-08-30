package com.visionmate.edu.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.visionmate.edu.speech.language.AppLanguage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class MlKitOcrClient(
    private val latinRecognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
    private val devanagariRecognizer: TextRecognizer = TextRecognition.getClient(
        DevanagariTextRecognizerOptions.Builder().build()
    )
) : OcrClient {

    override suspend fun recognize(bitmap: Bitmap, language: AppLanguage): Result<PageText> = runCatching {
        val prepared = PageImageEnhancer.prepare(bitmap)
        try {
            val image = InputImage.fromBitmap(prepared, 0)
            coroutineScope {
                val latin = async { process(latinRecognizer, image) }
                val devanagari = async { process(devanagariRecognizer, image) }
                chooseBetter(latin.await(), devanagari.await(), language)
            }
        } finally {
            if (prepared !== bitmap) {
                prepared.recycle()
            }
        }
    }

    override fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
    }

    private fun chooseBetter(
        latin: PageText,
        devanagari: PageText,
        language: AppLanguage
    ): PageText {
        val latinScore = scriptScore(latin.fullText, language)
        val devanagariScore = scriptScore(devanagari.fullText, language)
        return if (devanagariScore > latinScore) devanagari else latin
    }

    private fun scriptScore(text: String, language: AppLanguage): Double {
        val compact = text.replace("\\s".toRegex(), "")
        if (compact.length < 3) return 0.0
        val latin = compact.count { it.isLatinLetter() }
        val devanagari = compact.count { it in '\u0900'..'\u097F' }
        val telugu = compact.count { it in '\u0C00'..'\u0C7F' }
        val tamil = compact.count { it in '\u0B80'..'\u0BFF' }
        val dominant = maxOf(latin, devanagari, telugu, tamil)
        val coherence = dominant.toDouble() / compact.length.toDouble()
        val languageBoost = when (language) {
            AppLanguage.HINDI -> if (devanagari >= latin) 1.25 else 1.0
            AppLanguage.TELUGU -> if (telugu >= latin) 1.15 else 1.0
            AppLanguage.TAMIL -> if (tamil >= latin) 1.15 else 1.0
            AppLanguage.ENGLISH -> if (latin >= devanagari) 1.2 else 1.0
        }
        return dominant * coherence * languageBoost
    }

    private fun Char.isLatinLetter(): Boolean =
        this in 'A'..'Z' || this in 'a'..'z' || this in '\u00C0'..'\u024F'

    private suspend fun process(recognizer: TextRecognizer, image: InputImage): PageText {
        val text = recognizer.awaitText(image)
        val lines = text.textBlocks
            .flatMap { it.lines }
            .sortedWith(
                compareBy(
                    { it.boundingBox?.top ?: 0 },
                    { it.boundingBox?.left ?: 0 }
                )
            )
        val paragraphs = groupParagraphs(lines)
        val full = if (paragraphs.isNotEmpty()) {
            paragraphs.joinToString("\n\n")
        } else {
            text.text.trim()
        }
        return PageText(
            fullText = full,
            paragraphs = paragraphs.ifEmpty { listOfNotNull(full.takeIf { it.isNotEmpty() }) }
        )
    }

    private fun groupParagraphs(lines: List<Text.Line>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var lastBottom = lines.first().boundingBox?.bottom ?: 0
        var lastHeight = (lines.first().boundingBox?.height() ?: 24).coerceAtLeast(12)
        for (line in lines) {
            val box = line.boundingBox
            val top = box?.top ?: lastBottom
            val gap = top - lastBottom
            val piece = line.text.trim()
            if (piece.isEmpty()) continue
            if (current.isNotEmpty() && gap > lastHeight * 0.85) {
                paragraphs += current.toString().trim()
                current.clear()
            } else if (current.isNotEmpty()) {
                current.append(' ')
            }
            current.append(piece)
            lastBottom = box?.bottom ?: (top + lastHeight)
            lastHeight = (box?.height() ?: lastHeight).coerceAtLeast(12)
        }
        if (current.isNotBlank()) {
            paragraphs += current.toString().trim()
        }
        return paragraphs.filter { it.isNotEmpty() }
    }

    private suspend fun TextRecognizer.awaitText(image: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
            process(image)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result)
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                }
        }
}
