package com.ben.kolcalendar.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Every Material role maps to black / yellow / white, so no stray gray can appear. */
private val KolColorScheme = darkColorScheme(
    primary = KolColors.Yellow,
    onPrimary = KolColors.Black,
    primaryContainer = KolColors.Yellow,
    onPrimaryContainer = KolColors.Black,
    secondary = KolColors.White,
    onSecondary = KolColors.Black,
    secondaryContainer = KolColors.White,
    onSecondaryContainer = KolColors.Black,
    tertiary = KolColors.Yellow,
    onTertiary = KolColors.Black,
    background = KolColors.Black,
    onBackground = KolColors.White,
    surface = KolColors.Black,
    onSurface = KolColors.White,
    surfaceVariant = KolColors.Black,
    onSurfaceVariant = KolColors.White,
    surfaceContainer = KolColors.Black,
    surfaceContainerHigh = KolColors.Black,
    surfaceContainerHighest = KolColors.Black,
    surfaceContainerLow = KolColors.Black,
    surfaceContainerLowest = KolColors.Black,
    inverseSurface = KolColors.White,
    inverseOnSurface = KolColors.Black,
    outline = KolColors.Yellow,
    outlineVariant = KolColors.Yellow,
    error = KolColors.Yellow,
    onError = KolColors.Black,
    errorContainer = KolColors.Yellow,
    onErrorContainer = KolColors.Black,
)

private val Bold = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold)

/**
 * Grandfather-facing screens use display/headline styles (>= 32sp; main buttons 40sp+ via
 * BigButton). The smaller styles exist only for the family settings screens.
 */
private val KolTypography = Typography(
    displayLarge = Bold.copy(fontSize = 56.sp, lineHeight = 64.sp),
    displayMedium = Bold.copy(fontSize = 48.sp, lineHeight = 56.sp),
    displaySmall = Bold.copy(fontSize = 40.sp, lineHeight = 48.sp),
    headlineLarge = Bold.copy(fontSize = 36.sp, lineHeight = 44.sp),
    headlineMedium = Bold.copy(fontSize = 32.sp, lineHeight = 40.sp),
    headlineSmall = Bold.copy(fontSize = 28.sp, lineHeight = 36.sp),
    titleLarge = Bold.copy(fontSize = 26.sp, lineHeight = 32.sp),
    titleMedium = Bold.copy(fontSize = 22.sp, lineHeight = 28.sp),
    titleSmall = Bold.copy(fontSize = 20.sp, lineHeight = 26.sp),
    bodyLarge = Bold.copy(fontSize = 22.sp, lineHeight = 30.sp),
    bodyMedium = Bold.copy(fontSize = 20.sp, lineHeight = 28.sp),
    bodySmall = Bold.copy(fontSize = 18.sp, lineHeight = 24.sp),
    labelLarge = Bold.copy(fontSize = 22.sp, lineHeight = 28.sp),
    labelMedium = Bold.copy(fontSize = 20.sp, lineHeight = 26.sp),
    labelSmall = Bold.copy(fontSize = 18.sp, lineHeight = 24.sp),
)

@Composable
fun KolTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KolColorScheme,
        typography = KolTypography,
    ) {
        // Without a Surface, Material's default content color is black: text would vanish
        // on our black background. Make white the default for every Text/Icon.
        CompositionLocalProvider(LocalContentColor provides KolColors.White, content = content)
    }
}
