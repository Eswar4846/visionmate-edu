package com.visionmate.edu.ocr

import android.graphics.Bitmap
import com.visionmate.edu.speech.language.AppLanguage

interface OcrClient {
    suspend fun recognize(
        bitmap: Bitmap,
        language: AppLanguage = AppLanguage.ENGLISH
    ): Result<PageText>

    fun close()
}
