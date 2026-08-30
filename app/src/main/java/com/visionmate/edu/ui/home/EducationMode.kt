package com.visionmate.edu.ui.home

import androidx.annotation.StringRes
import com.visionmate.edu.R

enum class EducationMode(
    @StringRes val labelRes: Int,
    @StringRes val contentDescriptionRes: Int
) {
    ASK(R.string.mode_ask, R.string.mode_ask_desc),
    READ(R.string.mode_read, R.string.mode_read_desc),
    LEARN(R.string.mode_learn, R.string.mode_learn_desc),
    MATH(R.string.mode_math, R.string.mode_math_desc),
    TRANSLATE(R.string.mode_translate, R.string.mode_translate_desc),
    QUIZ(R.string.mode_quiz, R.string.mode_quiz_desc),
    LIVE_TRANSLATE(R.string.mode_live_translate, R.string.mode_live_translate_desc),
    CAMERA(R.string.mode_camera, R.string.mode_camera_desc)
}

enum class ClassroomRole {
    TEACHER,
    STUDENT
}
