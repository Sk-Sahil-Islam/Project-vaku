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


// ---- Vaku palette: navy first, one cool accent ----
val Navy950 = Color(0xFF121212)
val Navy900 = Color(0xFF071336)
val Navy800 = Color(0xFF216EBE)
val Navy700 = Color(0xFF102A7A)
val Navy600 = Color(0xFF1C3FA0)
val Sky = Color(0xFF6BB3FF)
val Ice = Color(0xFFE9F0FF)
val Mint = Color(0xFF3DDBB0)
val Rose = Color(0xFFFF6B81)

/** Dark navy for text and icons on white or mint buttons that sit on the navy gradient. */
val OnNavy = Color(0xFF0A1F5C)
val ErrorColor = Color(0xFFFF3333)

val NavyGradient = Brush.verticalGradient(listOf(Navy700, Navy900, Navy950))
val AccentGradient = Brush.linearGradient(listOf(Navy600, Sky))

// Theme colors Material has no slot for
private val ColorScheme.isDarkScheme: Boolean get() = background.luminance() < 0.5f

/** "Ready to search" mint. Deeper in light mode, where bright mint is too faint. */
val ColorScheme.success: Color get() = if (isDarkScheme) Mint else Color(0xFF0F8F6F)
val ColorScheme.onSuccess: Color get() = if (isDarkScheme) OnNavy else Color.White

/** Spinners and icons on top of a dimmed photo. */
val ColorScheme.onScrim: Color get() = Color.White

private val DarkColorScheme = darkColorScheme(
    primary = Sky,
    onPrimary = Navy950,
    primaryContainer = Navy700,
    onPrimaryContainer = Ice,
    secondary = Color(0xFF8FB8FF),
    onSecondary = Navy950,
    tertiary = Mint,
    background = Navy950,
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0A111C),
    onSurface = Color(0xFFE8EEFF),
    surfaceVariant = Color(0xFF0B131C),
    onSurfaceVariant = Color(0xFFFFFFFF),
    outline = Color(0xFF2A3C75),
    error = Rose,

    // Dialogs, menus and sheets read these. Left unset, Material falls back to a grey-purple.
    surfaceContainerLowest = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF141414),
    surfaceContainer = Color(0xFF181818),
    surfaceContainerHigh = Color(0xFF1C1C1C),   // dialogs
    surfaceContainerHighest = Color(0xFF242424),
)

private val LightColorScheme = lightColorScheme(
    primary = Navy800,
    onPrimary = Color.White,
    primaryContainer = Ice,
    onPrimaryContainer = Navy900,
    secondary = Navy600,
    onSecondary = Color.White,
    tertiary = Mint,
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF000000),
    surface = Color.White,
    onSurface = Navy900,
    surfaceVariant = Color(0xFFE6ECFA),
    onSurfaceVariant = Color(0xFF000000),
    outline = Color(0xFFC3CDE6),
    error = ErrorColor,

    // Dialogs, menus and sheets read these. Left unset, Material falls back to a grey-purple.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFCFCFD),
    surfaceContainer = Color(0xFFF8F9FC),
    surfaceContainerHigh = Color.White,         // dialogs
    surfaceContainerHighest = Color(0xFFF2F4F9),

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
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
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}