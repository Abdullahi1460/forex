package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.ThemeMode

private val LightColors = lightColorScheme(
    primary = Navy800,
    onPrimary = Color.White,
    primaryContainer = BrandCyan50,
    onPrimaryContainer = Navy800,
    secondary = BrandCyan700,
    onSecondary = Color.White,
    secondaryContainer = BrandCyan100,
    onSecondaryContainer = Navy800,
    tertiary = Green600,
    onTertiary = Color.White,
    background = Slate50,
    onBackground = Navy800,
    surface = Color.White,
    onSurface = Navy800,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate200,
    outlineVariant = Slate300,
    error = Red600,
    onError = Color.White,
    errorContainer = Red100,
    onErrorContainer = Red600
)

private val DarkColors = darkColorScheme(
    primary = BrandCyan,
    onPrimary = Navy950,
    primaryContainer = Color(0xFF003266),
    onPrimaryContainer = BrandCyan100,
    secondary = Color(0xFF7BE3FF),
    onSecondary = Navy950,
    secondaryContainer = Navy800,
    onSecondaryContainer = BrandCyan100,
    tertiary = Green400,
    onTertiary = Navy950,
    background = Navy950,
    onBackground = Color(0xFFF1F6FB),
    surface = Navy900,
    onSurface = Color(0xFFF1F6FB),
    surfaceVariant = Navy850,
    onSurfaceVariant = Slate400,
    outline = Navy700,
    outlineVariant = Navy600,
    error = Red400,
    onError = Navy950,
    errorContainer = Color(0xFF3E161A),
    onErrorContainer = Red400
)

@Immutable
data class StatusColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val info: Color,
    val infoContainer: Color
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        success = Green600,
        successContainer = Green100,
        warning = Orange600,
        warningContainer = Orange100,
        danger = Red600,
        dangerContainer = Red100,
        info = BrandCyan700,
        infoContainer = BrandCyan50
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun AbrobForexTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val statusColors = if (darkTheme) {
        StatusColors(
            success = Green400,
            successContainer = Color(0xFF0E2E24),
            warning = Orange400,
            warningContainer = Color(0xFF36270D),
            danger = Red400,
            dangerContainer = Color(0xFF3B151A),
            info = BrandCyan,
            infoContainer = Color(0xFF052B4D)
        )
    } else {
        StatusColors(
            success = Green600,
            successContainer = Green100,
            warning = Orange600,
            warningContainer = Orange100,
            danger = Red600,
            dangerContainer = Red100,
            info = BrandCyan700,
            infoContainer = BrandCyan50
        )
    }
    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
