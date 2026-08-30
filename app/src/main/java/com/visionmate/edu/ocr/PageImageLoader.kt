package com.visionmate.edu.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.math.max

object PageImageLoader {
    private const val MAX_EDGE = 4096

    fun loadFromFile(file: java.io.File): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        val bytes = file.readBytes()
        decodeWithFactory(bytes)?.let { return applyExif(toSoftware(it), orientationFromBytes(bytes)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return try {
                toSoftware(decodeSource(ImageDecoder.createSource(file)))
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    fun loadFromUri(context: Context, uri: Uri): Bitmap? {
        if (uri.scheme == "file") {
            uri.path?.let { path -> loadFromFile(File(path)) }?.let { return it }
        }
        decodeWithResolver(context, uri)?.let { return toSoftware(it) }
        copyToCache(context, uri)?.let { cached ->
            try {
                loadFromFile(cached)?.let { return it }
            } finally {
                cached.delete()
            }
        }
        val bytes = readAllBytes(context, uri) ?: return null
        return decodeBytes(bytes)
    }

    private fun copyToCache(context: Context, uri: Uri): File? {
        val dest = File(context.cacheDir, "visionmate_picked.bin")
        return try {
            dest.delete()
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
                dest
            }
            copied?.takeIf { it.length() > 0L }
        } catch (_: Exception) {
            dest.delete()
            null
        }
    }

    fun readAllBytes(context: Context, uri: Uri): ByteArray? {
        readTypedAsset(context, uri)?.let { if (it.isNotEmpty()) return it }
        readAssetFile(context, uri)?.let { if (it.isNotEmpty()) return it }
        readStream(context, uri)?.let { if (it.isNotEmpty()) return it }
        readParcelFile(context, uri)?.let { if (it.isNotEmpty()) return it }
        return null
    }

    private fun readTypedAsset(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openTypedAssetFileDescriptor(uri, "*/*", null)?.use { afd ->
            afd.createInputStream().use { it.readBytes() }
        }
    } catch (_: Exception) {
        null
    }

    fun decodeBytes(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        val orientation = orientationFromBytes(bytes)
        decodeWithFactory(bytes)?.let { return applyExif(toSoftware(it), orientation) }
        decodeWithImageDecoderBytes(bytes)?.let { return toSoftware(it) }
        return null
    }

    private fun decodeWithResolver(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            decodeSource(ImageDecoder.createSource(context.contentResolver, uri))
        } catch (_: Exception) {
            null
        }
    }

    private fun readAssetFile(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
            afd.createInputStream().use { it.readBytes() }
        }
    } catch (_: Exception) {
        null
    }

    private fun readStream(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            input.copyTo(buffer)
            buffer.toByteArray()
        }
    } catch (_: Exception) {
        null
    }

    private fun readParcelFile(context: Context, uri: Uri): ByteArray? = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        }
    } catch (_: Exception) {
        null
    }

    private fun decodeWithFactory(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val decode = BitmapFactory.Options().apply {
            inSampleSize = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                sampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE)
            } else {
                1
            }
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decode)
    }

    private fun decodeWithImageDecoderBytes(bytes: ByteArray): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                decodeSource(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
            } else {
                val temp = File.createTempFile("visionmate_ocr", ".img")
                try {
                    temp.writeBytes(bytes)
                    decodeSource(ImageDecoder.createSource(temp))
                } finally {
                    temp.delete()
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeSource(source: ImageDecoder.Source): Bitmap {
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_EDGE) {
                val scale = MAX_EDGE.toFloat() / longest.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1)
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    private fun toSoftware(bitmap: Bitmap): Bitmap {
        if (bitmap.config != Bitmap.Config.HARDWARE) return bitmap
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        bitmap.recycle()
        return copy ?: bitmap
    }

    private fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        val longest = max(width, height).coerceAtLeast(1)
        var sample = 1
        while (longest / sample > maxEdge) {
            sample *= 2
        }
        return sample
    }

    private fun orientationFromBytes(bytes: ByteArray): Int = try {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun applyExif(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    fun toVisionJpegBase64(bitmap: Bitmap, maxEdge: Int = 1920, quality: Int = 90): String? {
        val software = softwareArgbCopy(bitmap)
        val longest = max(software.width, software.height).coerceAtLeast(1)
        val scaled = if (longest <= maxEdge) {
            software
        } else {
            val ratio = maxEdge.toFloat() / longest
            val width = (software.width * ratio).toInt().coerceAtLeast(1)
            val height = (software.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(software, width, height, true)
        }
        return try {
            val bytes = ByteArrayOutputStream()
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, quality, bytes)) {
                null
            } else {
                android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
            }
        } finally {
            if (scaled !== software && scaled !== bitmap) {
                scaled.recycle()
            }
            if (software !== bitmap && software !== scaled) {
                software.recycle()
            }
        }
    }

    fun softwareArgbCopy(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888 && !bitmap.isRecycled) {
            return bitmap
        }
        return bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
    }
}
