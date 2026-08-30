package com.visionmate.edu.education.tutor

import com.visionmate.edu.ai.prompts.TutorPrompts
import com.visionmate.edu.ai.provider.ChatCompletionProvider
import com.visionmate.edu.ai.provider.ChatMessage
import com.visionmate.edu.ai.provider.ChatResult
import com.visionmate.edu.ai.provider.ChatRole
import com.visionmate.edu.speech.language.AppLanguage

class EducationTutor(
    private val provider: ChatCompletionProvider
) {
    private val history = ArrayDeque<ChatMessage>()
    private val learner = LearnerProfile()

    fun learnerTopic(): String? = learner.topic

    fun noteTopic(raw: String) {
        learner.noteTopic(raw)
    }

    fun setDifficulty(value: TeachingDifficulty) {
        learner.setDifficulty(value)
    }

    fun noteQuizResult(correct: Boolean) {
        learner.noteQuizResult(correct)
    }

    suspend fun adapt(kind: AdaptKind, outputLanguage: AppLanguage): ChatResult {
        when (kind) {
            AdaptKind.EASIER -> learner.setDifficulty(TeachingDifficulty.EASIER)
            AdaptKind.HARDER -> learner.setDifficulty(TeachingDifficulty.HARDER)
            AdaptKind.EXPLAIN_SIMPLY -> learner.setDifficulty(TeachingDifficulty.EASIER)
            else -> Unit
        }
        return respond(TutorPrompts.adaptUser(kind, learner.topic), outputLanguage)
    }

    suspend fun explainDiagram(
        jpegBase64: String,
        outputLanguage: AppLanguage,
        printedLabels: String = ""
    ): ChatResult {
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.diagramSystem(outputLanguage)),
            ChatMessage(
                role = ChatRole.USER,
                content = TutorPrompts.diagramUser(printedLabels),
                jpegBase64 = jpegBase64
            )
        )
        history.clear()
        learner.noteTopic(printedLabels.ifBlank { "the diagram I just showed" })
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> {
                val spoken = result.text.forSpokenPlayback()
                history.addLast(
                    ChatMessage(
                        ChatRole.USER,
                        "I showed an educational diagram. Please remember this description."
                    )
                )
                history.addLast(ChatMessage(ChatRole.ASSISTANT, spoken))
                trimHistory()
                ChatResult.Success(spoken)
            }
            is ChatResult.Failure -> result
        }
    }

    suspend fun solveMathPhoto(
        jpegBase64: String,
        outputLanguage: AppLanguage,
        printedLabels: String = ""
    ): ChatResult {
        history.clear()
        learner.noteTopic(printedLabels.ifBlank { "the math problem I just showed" })
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.mathPhotoSystem(outputLanguage)),
            ChatMessage(
                role = ChatRole.USER,
                content = TutorPrompts.mathPhotoUser(printedLabels),
                jpegBase64 = jpegBase64
            )
        )
        return rememberSpoken(messages, "I showed a math problem. Please remember this solution.")
    }

    suspend fun solveMathSpeech(problem: String, outputLanguage: AppLanguage): ChatResult {
        history.clear()
        learner.noteTopic(problem)
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.mathSpokenSystem(outputLanguage)),
            ChatMessage(ChatRole.USER, TutorPrompts.mathSpokenUser(problem))
        )
        return rememberSpoken(messages, problem.trim())
    }

    private suspend fun rememberSpoken(
        messages: List<ChatMessage>,
        historyUser: String
    ): ChatResult {
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> {
                val spoken = result.text.forSpokenPlayback()
                history.addLast(ChatMessage(ChatRole.USER, historyUser))
                history.addLast(ChatMessage(ChatRole.ASSISTANT, spoken))
                trimHistory()
                ChatResult.Success(spoken)
            }
            is ChatResult.Failure -> result
        }
    }

    suspend fun translateSpeech(source: String, outputLanguage: AppLanguage): ChatResult {
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.spokenTranslationSystem(outputLanguage)),
            ChatMessage(ChatRole.USER, TutorPrompts.spokenTranslationUser(source, outputLanguage))
        )
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> ChatResult.Success(result.text.forSpokenPlayback())
            is ChatResult.Failure -> result
        }
    }

    suspend fun translate(source: String, outputLanguage: AppLanguage): ChatResult {
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.translationSystem(outputLanguage)),
            ChatMessage(ChatRole.USER, TutorPrompts.translationUser(source, outputLanguage))
        )
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> ChatResult.Success(result.text.forSpokenPlayback())
            is ChatResult.Failure -> result
        }
    }

    suspend fun generateQuiz(
        source: String,
        outputLanguage: AppLanguage,
        questionCount: Int,
        fromPage: Boolean
    ): ChatResult {
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.quizGenerateSystem(outputLanguage)),
            ChatMessage(
                ChatRole.USER,
                TutorPrompts.quizGenerateUser(source, questionCount, fromPage)
            )
        )
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> ChatResult.Success(result.text)
            is ChatResult.Failure -> result
        }
    }

    suspend fun gradeQuizAnswer(
        prompt: String,
        expected: String,
        answer: String,
        outputLanguage: AppLanguage,
        questionNumber: Int,
        total: Int,
        correctSoFar: Int,
        isLast: Boolean
    ): ChatResult {
        val messages = listOf(
            ChatMessage(ChatRole.SYSTEM, TutorPrompts.quizGradeSystem(outputLanguage)),
            ChatMessage(
                ChatRole.USER,
                TutorPrompts.quizGradeUser(
                    prompt,
                    expected,
                    answer,
                    questionNumber,
                    total,
                    correctSoFar,
                    isLast
                )
            )
        )
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> ChatResult.Success(result.text.forSpokenPlayback())
            is ChatResult.Failure -> result
        }
    }

    suspend fun respond(studentUtterance: String, outputLanguage: AppLanguage): ChatResult {
        val userMessage = ChatMessage(ChatRole.USER, studentUtterance.trim())
        val messages = buildList {
            add(ChatMessage(ChatRole.SYSTEM, TutorPrompts.system(outputLanguage, learner.snapshot())))
            addAll(history)
            add(userMessage)
        }
        return when (val result = provider.complete(messages)) {
            is ChatResult.Success -> {
                val spoken = result.text.forSpokenPlayback()
                history.addLast(userMessage)
                history.addLast(ChatMessage(ChatRole.ASSISTANT, spoken))
                trimHistory()
                ChatResult.Success(spoken)
            }
            is ChatResult.Failure -> result
        }
    }

    fun clear() {
        history.clear()
    }

    private fun trimHistory() {
        while (history.size > MAX_TURNS * 2) {
            history.removeFirst()
        }
    }

    companion object {
        private const val MAX_TURNS = 10
    }
}

internal fun String.forSpokenPlayback(): String {
    return replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("`([^`]+)`"), "$1")
        .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
        .replace(Regex("[*_#>]{1,}"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(2500)
}
