package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val InstitutionalDarkColorScheme = darkColorScheme(
    primary = InstitutionalBlue,
    onPrimary = OnFintechBlue,
    primaryContainer = InstitutionalBlueDeep,
    onPrimaryContainer = OnFintechBlueContainer,
    secondary = InstitutionalGold,
    onSecondary = OnWarmAmber,
    secondaryContainer = InstitutionalGoldContainer,
    onSecondaryContainer = OnWarmAmberContainer,
    tertiary = InstitutionalTeal,
    onTertiary = InstitutionalBgMain,
    background = InstitutionalBgMain,
    onBackground = InstitutionalTextPrimary,
    surface = InstitutionalBgMain,
    onSurface = InstitutionalTextPrimary,
    surfaceVariant = InstitutionalCardPrimary,
    onSurfaceVariant = InstitutionalTextSecondary,
    surfaceContainerLowest = InstitutionalBgMain,
    surfaceContainerLow = InstitutionalBgSecondary,
    surfaceContainer = InstitutionalCardPrimary,
    surfaceContainerHigh = InstitutionalCardSecondary,
    surfaceContainerHighest = InstitutionalCardAlt,
    outline = InstitutionalTextMuted,
    outlineVariant = InstitutionalBorderSubtle,
    error = InstitutionalCoral,
    onError = OnSoftCoral,
    errorContainer = InstitutionalCoralContainer,
    onErrorContainer = OnSoftCoralContainer
)

private val InstitutionalShapes = Shapes(
    extraSmall = RoundedCornerShape(InstitutionalRadius.chip),
    small = RoundedCornerShape(InstitutionalRadius.button),
    medium = RoundedCornerShape(InstitutionalRadius.card),
    large = RoundedCornerShape(InstitutionalRadius.heroCard),
    extraLarge = RoundedCornerShape(InstitutionalRadius.modal)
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
        colorScheme = InstitutionalDarkColorScheme,
        typography = Typography,
        shapes = InstitutionalShapes,
        content = content
    )
}
