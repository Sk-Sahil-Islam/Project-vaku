package com.example.vaku.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vaku.ui.theme.Typography


val NavyGradient = Brush.verticalGradient(listOf(Navy700, Navy900, Navy950))
val AccentGradient = Brush.linearGradient(listOf(Navy600, Sky))
/** Behind the initial-letter avatar: the same sky-to-mint as the Welcome screen's button, in both themes. */
val LetterAvatarGradient = Brush.horizontalGradient(listOf(Sky, Mint))

// Theme colors Material has no slot for
/**
 * Whether the app is showing its dark look. Decided by the colours actually on screen, so it follows the in-app theme
 * switch (not the system theme). Read this instead of passing a `dark` flag down or re-checking the luminance.
 */
val ColorScheme.isDark: Boolean get() = background.luminance() < 0.5f

/** Blue to mint, for progress bars: the primary colour of the theme into its mint. */
fun progressColors(dark: Boolean): List<Color> = if (dark) listOf(Sky, Mint) else listOf(Navy800, MintOnLight)

val ColorScheme.progressGradient: List<Color> get() = progressColors(isDark)

/** "Ready to search" mint. Deeper in light mode, where bright mint is too faint. */
val ColorScheme.success: Color get() = if (isDark) Mint else SuccessLight
val ColorScheme.onSuccess: Color get() = if (isDark) OnNavy else Color.White

/** Spinners and icons on top of a dimmed photo. */
val ColorScheme.onScrim: Color get() = Color.White

private val DarkColorScheme = darkColorScheme(
    primary = Sky,
    onPrimary = Navy950,
    primaryContainer = Navy700,
    onPrimaryContainer = Ice,
    secondary = DarkSecondary,
    onSecondary = Navy950,
    tertiary = Mint,
    background = Navy950,
    onBackground = Color.White,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color.White,
    outline = DarkOutline,
    error = Rose,

    // Dialogs, menus and sheets read these. Left unset, Material falls back to a grey-purple.
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,   // dialogs
    surfaceContainerHighest = DarkSurfaceContainerHighest,
)

private val LightColorScheme = lightColorScheme(
    primary = Navy800,
    onPrimary = Color.White,
    primaryContainer = Ice,
    onPrimaryContainer = Navy900,
    secondary = Navy600,
    onSecondary = Color.White,
    tertiary = Mint,
    background = LightBackground,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Navy900,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color.Black,
    outline = LightOutline,
    error = ErrorColor,

    // Dialogs, menus and sheets read these. Left unset, Material falls back to a grey-purple.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = Color.White,         // dialogs
    surfaceContainerHighest = LightSurfaceContainerHighest,
)

private val VakuTypography = androidx.compose.material3.Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
)

@Composable
fun VakuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VakuTypography,
        shapes = Shapes(
            small = VakuShape.Small,
            medium = VakuShape.Medium,
            large = VakuShape.Dialog,
        ),
        content = content,
    )
}