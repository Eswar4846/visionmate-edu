package com.visionmate.edu.education.tutor

data class QuizItem(
    val prompt: String,
    val expected: String
)

data class QuizGrade(
    val correct: Boolean,
    val feedback: String
)

object QuizReplyParser {
    fun parseQuestions(raw: String): List<QuizItem> {
        val text = raw.trim()
        val blocks = Regex("(?is)(?:QUESTION\\s*\\d+|Q\\s*\\d+)\\s*[:.\\-]\\s*")
            .split(text)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val items = blocks.mapNotNull { parseBlock(it) }.filter { it.prompt.isNotBlank() }
        if (items.isNotEmpty()) return items.take(8)
        return fallbackPairs(text)
    }

    fun parseGrade(raw: String, fallbackFeedback: String): QuizGrade {
        val verdict = section(raw, "VERDICT").lowercase()
        val feedback = section(raw, "FEEDBACK").ifBlank { raw.forSpokenPlayback() }
        val correct = verdict.contains("correct") && !verdict.contains("incorrect")
        return QuizGrade(correct, feedback.ifBlank { fallbackFeedback })
    }

    private fun parseBlock(block: String): QuizItem? {
        val prompt = section(block, "PROMPT").ifBlank {
            val before = Regex("(?is)EXPECTED\\s*[:\\-]").split(block).firstOrNull().orEmpty()
            before.replace(Regex("(?is)^PROMPT\\s*[:\\-]\\s*"), "").trim()
        }
        val expected = section(block, "EXPECTED").ifBlank { section(block, "ANSWER") }
        if (prompt.isBlank()) return null
        return QuizItem(prompt.forSpokenPlayback(), expected.forSpokenPlayback())
    }

    private fun fallbackPairs(text: String): List<QuizItem> {
        val q = Regex("(?im)^Q\\s*(\\d+)\\s*[:.\\-]\\s*(.+)$")
        val a = Regex("(?im)^A\\s*(\\d+)\\s*[:.\\-]\\s*(.+)$")
        val prompts = q.findAll(text).associate { it.groupValues[1] to it.groupValues[2].trim() }
        val answers = a.findAll(text).associate { it.groupValues[1] to it.groupValues[2].trim() }
        return prompts.keys.sortedBy { it.toIntOrNull() ?: 0 }.mapNotNull { key ->
            val prompt = prompts[key]?.forSpokenPlayback().orEmpty()
            if (prompt.isBlank()) null
            else QuizItem(prompt, answers[key]?.forSpokenPlayback().orEmpty())
        }
    }

    private fun section(text: String, name: String): String {
        val regex = Regex(
            "(?is)\\b$name\\b\\s*[:\\-]\\s*(.+?)(?=\\b(?:PROMPT|EXPECTED|ANSWER|VERDICT|FEEDBACK|QUESTION)\\b\\s*[:\\-]|$)"
        )
        return regex.find(text)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
    }
}
