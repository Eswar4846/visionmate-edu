package com.visionmate.edu.ai.orchestrator

import com.visionmate.edu.ai.provider.ChatResult
import com.visionmate.edu.ai.provider.FailureReason
import com.visionmate.edu.data.NetworkStatus
import com.visionmate.edu.education.tutor.AdaptKind
import com.visionmate.edu.education.tutor.EducationTutor
import com.visionmate.edu.speech.language.AppLanguage
import com.visionmate.edu.speech.stt.VoiceCommand
import com.visionmate.edu.ui.home.EducationMode

data class OrchestratorRequest(
    val transcript: String,
    val command: VoiceCommand,
    val selectedMode: EducationMode?
)

data class OrchestratorDecision(
    val useTutor: Boolean,
    val deferredFeature: Boolean = false
)

class VisionMateEduOrchestrator(
    private val tutor: EducationTutor,
    private val networkStatus: NetworkStatus,
    private val aiConfigured: Boolean
) {
    fun decide(request: OrchestratorRequest): OrchestratorDecision {
        val mode = request.selectedMode
        if (request.command is VoiceCommand.TutorUtterance) {
            return OrchestratorDecision(useTutor = true)
        }
        if (request.command is VoiceCommand.Heard) {
            if (mode == EducationMode.ASK || mode == EducationMode.LEARN ||
                mode == EducationMode.MATH || mode == EducationMode.QUIZ
            ) {
                return OrchestratorDecision(useTutor = true)
            }
            if (mode == EducationMode.READ || mode == EducationMode.TRANSLATE ||
                mode == EducationMode.LIVE_TRANSLATE
            ) {
                return OrchestratorDecision(useTutor = false, deferredFeature = false)
            }
            if (mode == null) {
                return OrchestratorDecision(useTutor = true)
            }
            return OrchestratorDecision(useTutor = false, deferredFeature = true)
        }
        return OrchestratorDecision(useTutor = false)
    }

    suspend fun explainDiagram(
        jpegBase64: String,
        outputLanguage: AppLanguage,
        printedLabels: String = ""
    ): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.explainDiagram(jpegBase64, outputLanguage, printedLabels)
    }

    suspend fun solveMathPhoto(
        jpegBase64: String,
        outputLanguage: AppLanguage,
        printedLabels: String = ""
    ): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.solveMathPhoto(jpegBase64, outputLanguage, printedLabels)
    }

    suspend fun solveMathSpeech(problem: String, outputLanguage: AppLanguage): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.solveMathSpeech(problem, outputLanguage)
    }

    suspend fun translatePage(source: String, outputLanguage: AppLanguage): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.translate(source, outputLanguage)
    }

    suspend fun translateSpeech(source: String, outputLanguage: AppLanguage): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.translateSpeech(source, outputLanguage)
    }

    suspend fun generateQuiz(
        source: String,
        outputLanguage: AppLanguage,
        questionCount: Int,
        fromPage: Boolean
    ): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.generateQuiz(source, outputLanguage, questionCount, fromPage)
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
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.gradeQuizAnswer(
            prompt,
            expected,
            answer,
            outputLanguage,
            questionNumber,
            total,
            correctSoFar,
            isLast
        )
    }

    fun noteTopic(raw: String) {
        tutor.noteTopic(raw)
    }

    fun learnerTopic(): String? = tutor.learnerTopic()

    fun noteQuizResult(correct: Boolean) {
        tutor.noteQuizResult(correct)
    }

    suspend fun adapt(kind: AdaptKind, outputLanguage: AppLanguage): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.adapt(kind, outputLanguage)
    }

    suspend fun teach(studentUtterance: String, outputLanguage: AppLanguage): ChatResult {
        if (!aiConfigured) {
            return ChatResult.Failure(FailureReason.NOT_CONFIGURED)
        }
        if (!networkStatus.isOnline()) {
            return ChatResult.Failure(FailureReason.OFFLINE)
        }
        return tutor.respond(studentUtterance, outputLanguage)
    }
}
