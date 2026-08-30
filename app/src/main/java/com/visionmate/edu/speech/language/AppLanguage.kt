package com.visionmate.edu.speech.language

enum class AppLanguage(
    val bcp47: String,
    val englishName: String,
    val promptName: String
) {
    ENGLISH("en-IN", "English", "English"),
    TELUGU("te-IN", "Telugu", "Telugu using Telugu script (తెలుగు)"),
    TAMIL("ta-IN", "Tamil", "Tamil using Tamil script (தமிழ்)"),
    HINDI("hi-IN", "Hindi", "Hindi using Devanagari script (हिन्दी)")
}
