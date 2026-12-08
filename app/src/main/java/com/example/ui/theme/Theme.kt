package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val MidnightGlassColorScheme = darkColorScheme(
    primary = FintechBlue,
    onPrimary = OnFintechBlue,
    primaryContainer = FintechBlueContainer,
    onPrimaryContainer = OnFintechBlueContainer,
    secondary = WarmAmber,
    onSecondary = OnWarmAmber,
    secondaryContainer = WarmAmberContainer,
    onSecondaryContainer = OnWarmAmberContainer,
    tertiary = SecondaryText,
    onTertiary = MidnightBackground,
    background = MidnightBackground,
    onBackground = PrimaryText,
    surface = MidnightBackground,
    onSurface = PrimaryText,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = SecondaryText,
    surfaceContainerLowest = SurfaceContainerLowest,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = SurfaceContainerHighest,
    outline = MutedText,
    outlineVariant = GlassBorder,
    error = SoftCoral,
    onError = OnSoftCoral,
    errorContainer = SoftCoralContainer,
    onErrorContainer = OnSoftCoralContainer
)

@Composable
fun SinzoreInvestmentTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = MidnightGlassColorScheme,
        typography = Typography,
        content = content
    )
}
