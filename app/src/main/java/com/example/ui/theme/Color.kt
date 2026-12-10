package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Unified Obsidian Near-Black & Blue Color System ("Sculpted Glass-Slab")
val MidnightBackground = Color(0xFF060708)
val SurfaceContainerLowest = Color(0xFF030405)
val SurfaceContainerLow = Color(0xFF0D1015)
val SurfaceContainer = Color(0xFF12161D)
val SurfaceContainerHigh = Color(0xFF161B24)
val SurfaceContainerHighest = Color(0xFF1E2430)

// Primary Accent (Crisp Fintech Blue)
val FintechBlue = Color(0xFF4DA3FF)
val OnFintechBlue = Color(0xFF002247)
val FintechBlueContainer = Color(0xFF0E2036)
val OnFintechBlueContainer = Color(0xFFD6E8FF)

// Secondary Accent (Warm Amber — active loans, pending status badges)
val WarmAmber = Color(0xFFFFB77D)
val OnWarmAmber = Color(0xFF4D2600)
val WarmAmberContainer = Color(0xFF2D1D0E)
val OnWarmAmberContainer = Color(0xFFFFDCC2)

// Error Accent (Soft Coral — denied/failed states)
val SoftCoral = Color(0xFFFFB4AB)
val OnSoftCoral = Color(0xFF690005)
val SoftCoralContainer = Color(0xFF93000A)
val OnSoftCoralContainer = Color(0xFFFFDAD6)

// Text & Borders
val PrimaryText = Color(0xFFE2ECFF)
val SecondaryText = Color(0xFFBCC9C6)
val MutedText = Color(0xFF879391)
val GlassBorder = Color(0xFF222832)
val GlassTopHighlight = Color(0x3DD8E3FB) // #D8E3FB at 24% alpha
val GlassBottomShadow = Color(0x99000000) // #000000 at 60% alpha
val HeroBlueBorder = Color(0xB34DA3FF) // #4DA3FF at 70% alpha
val AccentBlueBorder = Color(0x6B4DA3FF) // #4DA3FF at 42% alpha

// Institutional Gold & Financial Icon Accents (restrained trim/strips only)
val InstitutionalGold = Color(0xFFF4B343)
val InstitutionalGoldRim = Color(0xFFE9A53A)
val InstitutionalGoldBorder = Color(0x73F4B343) // #F4B343 at ~45% alpha
val SubtleGoldBorder = Color(0x47F4B343) // #F4B343 at ~28% alpha
val InstitutionalTeal = Color(0xFF16C79A)
val InstitutionalPurple = Color(0xFF9670E8)

// Executive Startup Symbolic Animation Palette
val SplashNavyBackground = Color(0xFF05080D)
val SplashNavyGlow = Color(0xFF0D1725)
val SplashLuminousBlue = Color(0xFF269EFF)
val SplashOffWhite = Color(0xFFF3F5F9)
val SplashMutedSlate = Color(0xFFA8B3C2)

// Institutional Token Aliases (shared across Theme.kt & common/components)
val InstitutionalBgMain = MidnightBackground
val InstitutionalBgSecondary = SurfaceContainerLow
val InstitutionalBgElevated = SurfaceContainerHighest
val InstitutionalCardPrimary = SurfaceContainer
val InstitutionalCardSecondary = SurfaceContainerHigh
val InstitutionalCardAlt = SurfaceContainerHighest
val InstitutionalChevronBg = SurfaceContainerHighest
val InstitutionalBlue = FintechBlue
val InstitutionalBlueDeep = Color(0xFF1A3A63)
val InstitutionalBlueTintBg = FintechBlueContainer
val InstitutionalBorderStrong = HeroBlueBorder
val InstitutionalBorderSubtle = GlassBorder
val InstitutionalCoral = SoftCoral
val InstitutionalCoralContainer = SoftCoralContainer
val InstitutionalGoldContainer = WarmAmberContainer
val InstitutionalGoldSecondary = WarmAmber
val InstitutionalTealContainer = Color(0xFF0B2A23)
val InstitutionalPurpleContainer = Color(0xFF221A38)
val InstitutionalNeutralGrey = MutedText
val InstitutionalTextPrimary = PrimaryText
val InstitutionalTextSecondary = SecondaryText
val InstitutionalTextMuted = MutedText

object InstitutionalRadius {
    val chip = androidx.compose.ui.unit.Dp(8f)
    val button = androidx.compose.ui.unit.Dp(12f)
    val input = androidx.compose.ui.unit.Dp(12f)
    val card = androidx.compose.ui.unit.Dp(16f)
    val heroCard = androidx.compose.ui.unit.Dp(24f)
    val modal = androidx.compose.ui.unit.Dp(24f)
    val navTop = androidx.compose.ui.unit.Dp(20f)
}

