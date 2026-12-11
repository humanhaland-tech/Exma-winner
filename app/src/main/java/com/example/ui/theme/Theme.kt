package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ExamZeroDarkColorScheme = darkColorScheme(
    primary = ExaminerGold,
    onPrimary = StudioObsidian,
    primaryContainer = ExaminerGoldMuted,
    onPrimaryContainer = ExaminerGoldLight,
    secondary = VivaCyan,
    onSecondary = StudioObsidian,
    secondaryContainer = VivaCyanSurface,
    onSecondaryContainer = VivaCyan,
    tertiary = SurvivalEmerald,
    onTertiary = StudioObsidian,
    tertiaryContainer = SurvivalEmeraldSurface,
    onTertiaryContainer = SurvivalEmerald,
    error = RedPenCrimson,
    onError = TextPrimary,
    errorContainer = RedPenCrimsonSurface,
    onErrorContainer = RedPenCrimson,
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioCard,
    onSurface = TextPrimary,
    surfaceVariant = StudioCardElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    outlineVariant = StudioBorderBright
)

val ExamZeroShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ExamZeroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ExamZeroDarkColorScheme,
        typography = ExamZeroTypography,
        shapes = ExamZeroShapes,
        content = content
    )
}
