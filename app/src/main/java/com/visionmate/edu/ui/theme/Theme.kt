package com.visionmate.edu.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val VisionMateBlack = Color(0xFF0A0A0A)
val VisionMateSurface = Color(0xFF161616)
val VisionMateGold = Color(0xFFFFD60A)
val VisionMateOnGold = Color(0xFF1A1400)
val VisionMateCyan = Color(0xFF00E5FF)
val VisionMateWhite = Color(0xFFFFFFFF)
val VisionMateMuted = Color(0xFFF2F2F2)

private val HighContrastDarkColors: ColorScheme = darkColorScheme(
    primary = VisionMateGold,
    onPrimary = VisionMateOnGold,
    secondary = VisionMateCyan,
    onSecondary = VisionMateBlack,
    background = VisionMateBlack,
    onBackground = VisionMateWhite,
    surface = VisionMateSurface,
    onSurface = VisionMateWhite,
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = VisionMateMuted,
    outline = VisionMateGold,
    error = Color(0xFFFF8A80),
    onError = VisionMateBlack
)

private val VisionMateTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 26.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    )
)

@Composable
fun VisionMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HighContrastDarkColors,
        typography = VisionMateTypography,
        content = content
    )
}
