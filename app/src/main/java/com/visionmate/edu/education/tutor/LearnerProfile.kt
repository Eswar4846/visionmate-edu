package com.visionmate.edu.education.tutor

enum class TeachingDifficulty {
    EASIER,
    NORMAL,
    HARDER
}

enum class AdaptKind {
    EASIER,
    HARDER,
    ANOTHER_EXAMPLE,
    EXPLAIN_SIMPLY,
    EXPLAIN_AGAIN,
    EXPLAIN_STEP_BY_STEP,
    CONFUSED
}

data class LearnerSnapshot(
    val topic: String?,
    val difficulty: TeachingDifficulty,
    val consecutiveMisses: Int
)

class LearnerProfile {
    var topic: String? = null
        private set
    var difficulty: TeachingDifficulty = TeachingDifficulty.NORMAL
        private set
    var consecutiveMisses: Int = 0
        private set

    fun snapshot(): LearnerSnapshot = LearnerSnapshot(topic, difficulty, consecutiveMisses)

    fun noteTopic(raw: String) {
        val cleaned = topicFromUtterance(raw)
        if (cleaned.isNotBlank() && !isAdaptPhrase(cleaned)) {
            topic = cleaned.take(120)
        }
    }

    fun setDifficulty(value: TeachingDifficulty) {
        difficulty = value
    }

    fun noteQuizResult(correct: Boolean) {
        if (correct) {
            consecutiveMisses = 0
        } else {
            consecutiveMisses += 1
        }
    }

    companion object {
        fun topicFromUtterance(raw: String): String {
            var text = raw.trim()
            val prefixes = listOf(
                "please teach me ",
                "teach me ",
                "teach ",
                "please explain ",
                "explain ",
                "tell me about ",
                "what is ",
                "what are ",
                "what's ",
                "whats ",
                "define ",
                "learn ",
                "quiz me on ",
                "quiz me about ",
                "test me on ",
                "test me about "
            )
            val lower = text.lowercase()
            for (prefix in prefixes) {
                if (lower.startsWith(prefix)) {
                    text = text.substring(prefix.length).trim()
                    break
                }
            }
            return text.trim(' ', '.', '?', '!')
        }

        fun isAdaptPhrase(text: String): Boolean {
            val t = text.trim().lowercase()
            return t.matches(
                Regex(
                    "make it (easier|harder)|easier|harder|" +
                        "give me (another |a )?(example|real-world example)|" +
                        "explain (simply|again|step by step|with an example)|" +
                        "test me again|quiz me again|" +
                        "i don'?t understand|i am confused|that was confusing"
                )
            )
        }
    }
}
