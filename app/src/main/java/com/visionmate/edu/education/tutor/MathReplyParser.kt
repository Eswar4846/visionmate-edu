package com.visionmate.edu.education.tutor

data class MathReply(
    val problem: String,
    val answer: String,
    val steps: String
) {
    fun spokenAnswer(fallback: String): String {
        val cleanAnswer = answer.ifBlank { fallback }
        val cleanProblem = problem
        return if (cleanProblem.isBlank()) {
            cleanAnswer
        } else {
            "$cleanProblem The answer is $cleanAnswer"
        }
    }
}

object MathReplyParser {
    fun parse(raw: String): MathReply {
        val text = raw.trim()
        val problem = section(text, "PROBLEM")
        val answer = section(text, "ANSWER")
        val steps = section(text, "STEPS")
        if (answer.isNotBlank()) {
            return MathReply(problem, answer, steps.ifBlank { text })
        }
        val sentences = text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val last = sentences.lastOrNull().orEmpty()
        return MathReply(problem = "", answer = last.ifBlank { text }, steps = text)
    }

    private fun section(text: String, name: String): String {
        val regex = Regex(
            "(?is)\\b$name\\b\\s*[:\\-]\\s*(.+?)(?=\\b(?:PROBLEM|ANSWER|STEPS)\\b\\s*[:\\-]|$)"
        )
        return regex.find(text)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
    }
}
