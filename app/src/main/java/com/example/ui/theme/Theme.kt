package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SkyLightColorScheme = lightColorScheme(
    primary = SkyPrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = SkyPrimarySoft,
    onPrimaryContainer = Color(0xFF003B73),
    secondary = OrbCoralRing,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6EC),
    onSecondaryContainer = Color(0xFF6B1028),
    tertiary = SkyPrimaryBlueDeep,
    onTertiary = Color.White,
    background = SkyCanvasTop,
    onBackground = SkyInk,
    surface = SkySurfaceWhite,
    onSurface = SkyInk,
    surfaceVariant = SkyInsetTrack,
    onSurfaceVariant = SkyInkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SkyCardWhite,
    surfaceContainer = SkySurfaceWhite,
    surfaceContainerHigh = SkyInsetTrack,
    surfaceContainerHighest = Color(0xFFC9DBF2),
    outline = SkyOutlineSoft,
    outlineVariant = Color(0xFFDCE8F6),
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = Color(0xFF7D1030)
)

private val SkyDarkColorScheme = darkColorScheme(
    primary = SkyPrimaryGlow,
    onPrimary = Color(0xFF032342),
    primaryContainer = Color(0xFF10365F),
    onPrimaryContainer = Color(0xFFCAE6FF),
    secondary = OrbCoralRing,
    onSecondary = Color(0xFF450718),
    secondaryContainer = Color(0xFF4A1828),
    onSecondaryContainer = Color(0xFFFFD8E2),
    tertiary = SkyPrimaryBlue,
    onTertiary = Color.White,
    background = MidnightBg,
    onBackground = DarkInk,
    surface = MidnightSurface,
    onSurface = DarkInk,
    surfaceVariant = MidnightCard,
    onSurfaceVariant = DarkInkMuted,
    surfaceContainerLowest = MidnightBg,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightCard,
    surfaceContainerHigh = MidnightCardHigh,
    surfaceContainerHighest = Color(0xFF28406E),
    outline = MidnightOutline,
    outlineVariant = Color(0xFF1D3054),
    error = ErrorRose,
    onError = Color(0xFF3A0816),
    errorContainer = ErrorRoseContainer,
    onErrorContainer = Color(0xFFFFD8DF)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun VoiceAssistantTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SkyDarkColorScheme else SkyLightColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VoiceAssistantTypography,
        shapes = AppShapes,
        content = content
    )
}
