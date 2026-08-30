package com.visionmate.edu.speech.stt

import com.visionmate.edu.education.tutor.AdaptKind
import com.visionmate.edu.speech.language.AppLanguage
import com.visionmate.edu.ui.home.ClassroomRole
import com.visionmate.edu.ui.home.EducationMode

sealed interface VoiceCommand {
    data object WakeOnly : VoiceCommand
    data object StopListening : VoiceCommand
    data object ShowPrivacy : VoiceCommand
    data object RepeatLast : VoiceCommand
    data object ReadStatus : VoiceCommand
    data object AskLatestAnswer : VoiceCommand
    data object ExplainMathSteps : VoiceCommand
    data object SpeakSlow : VoiceCommand
    data object SpeakNormal : VoiceCommand
    data object SwapLanguages : VoiceCommand
    data class SetClassroomRole(val role: ClassroomRole) : VoiceCommand
    data object ToggleClassroomTurns : VoiceCommand
    data class SelectMode(val mode: EducationMode) : VoiceCommand
    data class SetInputLanguage(val language: AppLanguage) : VoiceCommand
    data class SetOutputLanguage(val language: AppLanguage, val reexplain: Boolean) : VoiceCommand
    data class SetBothLanguages(val language: AppLanguage) : VoiceCommand
    data class TutorUtterance(val text: String, val preferredOutput: AppLanguage? = null) : VoiceCommand
    data object ReadPage : VoiceCommand
    data object ReadNextParagraph : VoiceCommand
    data object SummarizePage : VoiceCommand
    data object ExplainPage : VoiceCommand
    data class TranslatePage(val output: AppLanguage? = null) : VoiceCommand
    data object ExplainDiagram : VoiceCommand
    data object SolveMath : VoiceCommand
    data class SolveSpoken(val problem: String) : VoiceCommand
    data class StartQuiz(val topic: String?, val questionCount: Int, val fromPage: Boolean) : VoiceCommand
    data object NextQuizQuestion : VoiceCommand
    data object StopQuiz : VoiceCommand
    data class AdaptTeaching(val kind: AdaptKind) : VoiceCommand
    data object TestMeAgain : VoiceCommand
    data class Heard(val text: String) : VoiceCommand
}

object VoiceCommandParser {

    fun parse(raw: String): VoiceCommand {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return VoiceCommand.Heard(raw)

        var remainder = stripWakePhrase(trimmed.lowercase())
        remainder = remainder.trim(' ', ',', '.', '!', '?', ':')

        if (remainder.isEmpty()) return VoiceCommand.WakeOnly

        Regex("^translate (this |the )?(page )?(to|into|in) (.+)$").find(remainder)?.let { match ->
            languageFromName(match.groupValues.last())?.let {
                return VoiceCommand.TranslatePage(it)
            }
        }

        when {
            remainder.matches(
                Regex(
                    "what('?s| is) this( diagram| chart| figure| map| graph| picture| image)?|" +
                        "what does this (diagram |chart |figure |picture |image )?show|" +
                        "explain (this |the |that )?(diagram|chart|figure|map|graph)|" +
                        "describe (this |the |that )?(diagram|chart|figure|map|graph)|" +
                        "explain this$|explain that$|" +
                        "tell me( about)? this (diagram|chart|figure|picture|image)|" +
                        "diagram"
                )
            ) -> return VoiceCommand.ExplainDiagram
            remainder.matches(
                Regex(
                    "(read and )?solve( this| that| it)?( problem| question| equation)?|" +
                        "help me solve this|math(s)?( problem| mode)?"
                )
            ) -> return VoiceCommand.SolveMath
            remainder.matches(Regex("stop( listening)?|cancel|never mind")) ->
                return VoiceCommand.StopListening
            remainder.contains("privacy") ->
                return VoiceCommand.ShowPrivacy
            remainder.matches(
                Regex(
                    "what('?s| is) the answer|tell me the answer|give me the answer|" +
                        "say the answer|the answer please"
                )
            ) -> return VoiceCommand.AskLatestAnswer
            remainder.matches(
                Regex(
                    "process|the process|explain( the)? process|show( the)? process|" +
                        "working|the working|explain the working|" +
                        "explain the steps|show the steps|how did you (solve|get) (that|it)|" +
                        "the solution|explain the solution|why is that the answer|" +
                        "explain( it| this| that)?"
                )
            ) -> return VoiceCommand.ExplainMathSteps
            remainder.matches(Regex("repeat( that| it)?|say that again|say it again")) ->
                return VoiceCommand.RepeatLast
            remainder.matches(
                Regex(
                    "where am i|what('?s| is) on (the )?screen|read (the )?status|" +
                        "what can i do|read (the )?screen"
                )
            ) -> return VoiceCommand.ReadStatus
            remainder.matches(Regex("speak (slowly|slow)|slower|slow down")) ->
                return VoiceCommand.SpeakSlow
            remainder.matches(Regex("speak (normally|normal)|normal speed|speak faster")) ->
                return VoiceCommand.SpeakNormal
            remainder.matches(Regex("swap( the)? languages|switch( the)? languages|switch direction")) ->
                return VoiceCommand.SwapLanguages
            remainder.matches(
                Regex(
                    "teacher( speaking|('?s)? turn)?|i am the teacher|" +
                        "translate( what)? (the |my )?teacher"
                )
            ) -> return VoiceCommand.SetClassroomRole(ClassroomRole.TEACHER)
            remainder.matches(
                Regex("student( speaking|('?s)? turn)?|i am the student")
            ) -> return VoiceCommand.SetClassroomRole(ClassroomRole.STUDENT)
            remainder.matches(
                Regex(
                    "turn taking|pass the phone|same speaker|" +
                        "don'?t swap|keep (the )?same (person|speaker)"
                )
            ) -> return VoiceCommand.ToggleClassroomTurns
            remainder.matches(
                Regex(
                    "translate what (my |the )?teacher said|live translat(e|or)|" +
                        "classroom( translator)?"
                )
            ) -> return VoiceCommand.SelectMode(EducationMode.LIVE_TRANSLATE)
            remainder.matches(Regex("read the next paragraph|next paragraph|read next")) ->
                return VoiceCommand.ReadNextParagraph
            remainder.matches(Regex("summarize (this |the )?(page|chapter)")) ->
                return VoiceCommand.SummarizePage
            remainder.matches(Regex("explain (this |the )?(page|chapter)")) ->
                return VoiceCommand.ExplainPage
            remainder.matches(
                Regex("translate this( page)?|translate the page|translate it")
            ) -> return VoiceCommand.TranslatePage()
            remainder.matches(
                Regex("read this( page)?|what('?s| is) written( on the board)?|what is on the board")
            ) -> return VoiceCommand.ReadPage
            remainder.matches(
                Regex(
                    "(create |give me |start |make )?(a )?quiz from (this |the )?(chapter|page|lesson|book)|" +
                        "ask me (.+ )?questions from (this |the )?(chapter|page|lesson|book)|" +
                        "quiz (this |the )?(chapter|page|lesson)"
                )
            ) -> return VoiceCommand.StartQuiz(null, countFrom(remainder), fromPage = true)
            remainder.matches(Regex("next question|skip( this| it)?( question)?")) ->
                return VoiceCommand.NextQuizQuestion
            remainder.matches(Regex("stop( the)? quiz|end( the)? quiz|finish( the)? quiz")) ->
                return VoiceCommand.StopQuiz
            remainder.matches(
                Regex(
                    "make it easier|too hard|too difficult|explain simply|" +
                        "explain like i('?m| am) a beginner"
                )
            ) -> return VoiceCommand.AdaptTeaching(AdaptKind.EASIER)
            remainder.matches(
                Regex("make it harder|too easy|more challenging|go deeper|make it more advanced")
            ) -> return VoiceCommand.AdaptTeaching(AdaptKind.HARDER)
            remainder.matches(
                Regex("give me (another |a )?(real-world )?example|another example")
            ) -> return VoiceCommand.AdaptTeaching(AdaptKind.ANOTHER_EXAMPLE)
            remainder.matches(Regex("explain again")) ->
                return VoiceCommand.AdaptTeaching(AdaptKind.EXPLAIN_AGAIN)
            remainder.matches(Regex("explain step by step|explain it step by step")) ->
                return VoiceCommand.AdaptTeaching(AdaptKind.EXPLAIN_STEP_BY_STEP)
            remainder.matches(
                Regex("i don'?t understand|i am confused|i'm confused|that was confusing|help me understand")
            ) -> return VoiceCommand.AdaptTeaching(AdaptKind.CONFUSED)
            remainder.matches(Regex("test me again|quiz me again")) ->
                return VoiceCommand.TestMeAgain
            remainder.matches(
                Regex(
                    "(now )?(please )?(ask me( \\w+)? questions|quiz me|test me)( about (it|this|that))?|" +
                        "now (ask|quiz|test) me"
                )
            ) -> return VoiceCommand.StartQuiz(null, countFrom(remainder), fromPage = false)
        }

        Regex("^(please )?solve (.+)$").find(remainder)?.let { match ->
            val problem = match.groupValues[2].trim()
            if (problem.isNotEmpty() && problem !in setOf("this", "that", "it")) {
                return VoiceCommand.SolveSpoken(trimmed)
            }
        }

        Regex(
            "^(quiz me|test me|give me a quiz|create a quiz|make a quiz|ask me questions) (on|about) (.+)$"
        ).find(remainder)?.let { match ->
            val topic = match.groupValues[3].trim()
            if (topic.isNotEmpty()) {
                return VoiceCommand.StartQuiz(topic, countFrom(remainder), fromPage = false)
            }
        }
        Regex("^ask me (.+) questions( on| about) (.+)$").find(remainder)?.let { match ->
            val topic = match.groupValues[3].trim()
            if (topic.isNotEmpty()) {
                return VoiceCommand.StartQuiz(topic, countFrom(remainder), fromPage = false)
            }
        }
        Regex("^(now )?(please )?ask me (.+) questions$").find(remainder)?.let {
            return VoiceCommand.StartQuiz(null, countFrom(remainder), fromPage = false)
        }

        modeFrom(remainder)?.let { return VoiceCommand.SelectMode(it) }
        languageCommand(remainder)?.let { return it }
        if (isTutorUtterance(remainder)) {
            return VoiceCommand.TutorUtterance(trimmed)
        }

        return VoiceCommand.Heard(trimmed)
    }

    private fun stripWakePhrase(text: String): String {
        val prefixes = listOf(
            "hey vision mate",
            "hey visionmate",
            "hi vision mate",
            "hi visionmate",
            "okay visionmate",
            "ok visionmate",
            "vision mate",
            "visionmate"
        )
        var result = text
        for (prefix in prefixes) {
            if (result.startsWith(prefix)) {
                result = result.removePrefix(prefix)
                break
            }
        }
        return result
    }

    private fun languageCommand(text: String): VoiceCommand? {
        val topicInLanguage = Regex("^explain (.+) in (.+)$").find(text)
        if (topicInLanguage != null) {
            val topic = topicInLanguage.groupValues[1].trim()
            val language = languageFromName(topicInLanguage.groupValues[2])
            if (language != null && topic.isNotEmpty() && topic !in setOf("it", "this", "that")) {
                return VoiceCommand.TutorUtterance("Explain $topic", language)
            }
        }
        val explainMatch = Regex(
            "^(please )?(explain( it| this| that)?|say (it|that)|repeat (it|that)) in (.+)$"
        ).find(text)
        if (explainMatch != null) {
            languageFromName(explainMatch.groupValues.last())?.let {
                return VoiceCommand.SetOutputLanguage(it, reexplain = true)
            }
        }
        val outputMatch = Regex(
            "^(please )?(reply in|answer in|speak in|talk in) (.+)$"
        ).find(text)
        if (outputMatch != null) {
            languageFromName(outputMatch.groupValues.last())?.let {
                return VoiceCommand.SetOutputLanguage(it, reexplain = false)
            }
        }
        val inputMatch = Regex(
            "^(please )?(listen in|switch to|use|set language to|language) (.+)$"
        ).find(text)
        if (inputMatch != null) {
            languageFromName(inputMatch.groupValues.last())?.let {
                return VoiceCommand.SetInputLanguage(it)
            }
        }
        languageFromName(text)?.let { return VoiceCommand.SetInputLanguage(it) }
        Regex("^in (.+)$").find(text)?.let { match ->
            languageFromName(match.groupValues[1])?.let {
                return VoiceCommand.SetOutputLanguage(it, reexplain = true)
            }
        }
        return null
    }

    private fun countFrom(text: String): Int {
        val digit = Regex("\\b([1-9]|10)\\b").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (digit != null) return digit.coerceIn(1, 8)
        val words = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 8
        )
        for ((word, n) in words) {
            if (Regex("\\b$word\\b").containsMatchIn(text)) return n.coerceIn(1, 8)
        }
        return 5
    }

    private fun languageFromName(raw: String): AppLanguage? {
        val name = raw.trim().trim('.', '!', '?')
        return when (name) {
            "telugu", "తెలుగు" -> AppLanguage.TELUGU
            "tamil", "தமிழ்" -> AppLanguage.TAMIL
            "hindi", "हिंदी", "हिन्दी" -> AppLanguage.HINDI
            "english" -> AppLanguage.ENGLISH
            else -> null
        }
    }

    private fun isTutorUtterance(text: String): Boolean {
        val starters = listOf(
            "teach me",
            "teach ",
            "explain",
            "what is",
            "what are",
            "what's",
            "whats",
            "tell me about",
            "define ",
            "help me understand",
            "i don't understand",
            "i dont understand",
            "make it easier",
            "give me an example",
            "give me another example",
            "tell me more",
            "continue",
            "go on",
            "what about it",
            "what about that",
            "what else"
        )
        return starters.any { text.startsWith(it) } ||
            text.startsWith("learn ") ||
            text == "why" ||
            text == "more"
    }

    private fun modeFrom(text: String): EducationMode? {
        val t = text.trim()
        return when {
            t.matches(Regex("live translate|classroom( translator)?")) ->
                EducationMode.LIVE_TRANSLATE
            t.matches(Regex("translate")) -> EducationMode.TRANSLATE
            t.matches(Regex("math|maths|mathematics")) -> EducationMode.MATH
            t.matches(Regex("quiz|give me a quiz|start quiz")) ->
                EducationMode.QUIZ
            t.matches(Regex("camera|board")) -> EducationMode.CAMERA
            t.matches(Regex("read")) -> EducationMode.READ
            t.matches(Regex("learn|teach")) -> EducationMode.LEARN
            t.matches(Regex("ask")) -> EducationMode.ASK
            else -> null
        }
    }
}
