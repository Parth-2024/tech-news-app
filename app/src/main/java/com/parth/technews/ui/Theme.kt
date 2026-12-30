package com.parth.technews.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val Light = lightColorScheme(
    inverseSurface = Color(0xFF2B313B), inverseOnSurface = Color(0xFFF0F4FC), inversePrimary = Color(0xFFABC7FF),
    primary = Color(0xFF1A5FD0), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E5FF), onPrimaryContainer = Color(0xFF00296B),
    secondary = Color(0xFF0C2A5C), onSecondary = Color.White,
    tertiary = Color(0xFF1A5FD0), tertiaryContainer = Color(0xFFD9E5FF), onTertiaryContainer = Color(0xFF00296B),
    secondaryContainer = Color(0xFFC5D8FB), onSecondaryContainer = Color(0xFF0C2A5C),
    background = Color(0xFFF6F8FC), onBackground = Color(0xFF1B1C1F),
    surface = Color(0xFFF6F8FC), onSurface = Color(0xFF1B1C1F),
    onSurfaceVariant = Color(0xFF4A4E57), outline = Color(0xFF747880), outlineVariant = Color(0xFFDDE1E9),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFCFF),
    surfaceContainer = Color(0xFFE9EEF8), surfaceContainerHigh = Color(0xFFF0F4FC), surfaceContainerHighest = Color(0xFFE3E9F5),
)

internal val Dark = darkColorScheme(
    inverseSurface = Color(0xFFE3E9F5), inverseOnSurface = Color(0xFF1B2028), inversePrimary = Color(0xFF1A5FD0),
    primary = Color(0xFFABC7FF), onPrimary = Color(0xFF002E6E),
    primaryContainer = Color(0xFF1F3F75), onPrimaryContainer = Color(0xFFD9E5FF),
    secondary = Color(0xFFD9E5FF), onSecondary = Color(0xFF0C2A5C),
    tertiary = Color(0xFFABC7FF), tertiaryContainer = Color(0xFF1F3F75), onTertiaryContainer = Color(0xFFD9E5FF),
    secondaryContainer = Color(0xFF2F4672), onSecondaryContainer = Color(0xFFD9E5FF),
    background = Color(0xFF101318), onBackground = Color(0xFFE3E5EA),
    surface = Color(0xFF101318), onSurface = Color(0xFFE3E5EA),
    onSurfaceVariant = Color(0xFFBFC4CE), outline = Color(0xFF8A8F99), outlineVariant = Color(0xFF353A44),
    // Cards use the lowest level in light. In dark they must be lighter than the ground instead.
    surfaceContainerLowest = Color(0xFF1B2028), surfaceContainerLow = Color(0xFF1B2028),
    surfaceContainer = Color(0xFF1A1F28), surfaceContainerHigh = Color(0xFF242A34), surfaceContainerHighest = Color(0xFF2E3540),
)

// Material's scale, with firmer headlines and tighter reading text.
private val Type = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Medium),
        titleLarge = titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
        bodyLarge = bodyLarge.copy(lineHeight = 23.sp, letterSpacing = 0.1.sp),
    )
}

@Composable
fun NewsTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(if (dark) Dark else Light, typography = Type, content = content)
