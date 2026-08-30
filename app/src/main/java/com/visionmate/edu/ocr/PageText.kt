package com.visionmate.edu.ocr

data class PageText(
    val fullText: String,
    val paragraphs: List<String>
) {
    val isReadable: Boolean
        get() = fullText.replace("\\s".toRegex(), "").length >= 8
}
