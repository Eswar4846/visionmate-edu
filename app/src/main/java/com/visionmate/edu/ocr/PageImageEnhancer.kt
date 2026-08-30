package com.visionmate.edu.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.max

object PageImageEnhancer {
    private const val MAX_EDGE = 3200

    fun prepare(source: Bitmap): Bitmap {
        val scaled = scaleToMaxEdge(source, MAX_EDGE)
        val enhanced = increaseContrast(scaled)
        if (scaled !== source && scaled !== enhanced) {
            scaled.recycle()
        }
        return enhanced
    }

    private fun scaleToMaxEdge(source: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxEdge) return source
        val scale = maxEdge.toFloat() / longest.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun increaseContrast(source: Bitmap): Bitmap {
        val contrast = 1.35f
        val translate = (1f - contrast) * 128f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val grayscale = ColorMatrix().apply { setSaturation(0f) }
        grayscale.postConcat(matrix)
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(grayscale)
        }
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }
}
