package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// =====================================================================
// PREMIUM INSTITUTIONAL BANKING — DARK ARCHITECTURAL FINANCIAL DESIGN
// =====================================================================

// Primary Backgrounds
val InstitutionalBgMain = Color(0xFF05080D)
val InstitutionalBgSecondary = Color(0xFF080D15)
val InstitutionalBgElevated = Color(0xFF0C1420)

// Card Surfaces
val InstitutionalCardPrimary = Color(0xFF0D1725)
val InstitutionalCardSecondary = Color(0xFF111A27)
val InstitutionalCardAlt = Color(0xFF151C28)

// Primary Blue Identity
val InstitutionalBlue = Color(0xFF269EFF)
val InstitutionalBlueSecondary = Color(0xFF1687E8)
val InstitutionalBlueDeep = Color(0xFF10365B)
val InstitutionalBlueTintBg = Color(0xFF0E233A)

// Gold Financial Highlights
val InstitutionalGold = Color(0xFFF4B343)
val InstitutionalGoldSecondary = Color(0xFFE9A53A)
val InstitutionalGoldMuted = Color(0xFF9D7133)
val InstitutionalGoldContainer = Color(0xFF2A200E)

// Supporting Semantic Colours
val InstitutionalTeal = Color(0xFF16C79A)
val InstitutionalTealContainer = Color(0xFF0B2B24)
val InstitutionalPurple = Color(0xFF9670E8)
val InstitutionalPurpleContainer = Color(0xFF1F1836)
val InstitutionalNeutralGrey = Color(0xFF8C99AA)
val InstitutionalCoral = Color(0xFFEF6C75)
val InstitutionalCoralContainer = Color(0xFF3A151A)

// Text Hierarchy
val InstitutionalTextPrimary = Color(0xFFF3F5F9)
val InstitutionalTextSecondary = Color(0xFFA8B3C2)
val InstitutionalTextMuted = Color(0xFF778395)

// Borders & Dividers
val InstitutionalBorderSubtle = Color(0xFF1C2A3B)
val InstitutionalBorderStrong = Color(0xFF283A50)
val InstitutionalChevronBg = Color(0xFF1A2535)

// =====================================================================
// CENTRALIZED DESIGN SYSTEM TOKENS (MAPPED TO INSTITUTIONAL PALETTE)
// =====================================================================
val MidnightBackground = InstitutionalBgMain
val SurfaceContainerLowest = InstitutionalBgMain
val SurfaceContainerLow = InstitutionalBgSecondary
val SurfaceContainer = InstitutionalCardPrimary
val SurfaceContainerHigh = InstitutionalCardSecondary
val SurfaceContainerHighest = InstitutionalCardAlt

val FintechBlue = InstitutionalBlue
val OnFintechBlue = Color(0xFFFFFFFF)
val FintechBlueContainer = InstitutionalBlueDeep
val OnFintechBlueContainer = Color(0xFFDCEEFF)

val WarmAmber = InstitutionalGold
val OnWarmAmber = Color(0xFF1F1400)
val WarmAmberContainer = InstitutionalGoldContainer
val OnWarmAmberContainer = Color(0xFFFFE4B5)

val SoftCoral = InstitutionalCoral
val OnSoftCoral = Color(0xFFFFFFFF)
val SoftCoralContainer = InstitutionalCoralContainer
val OnSoftCoralContainer = Color(0xFFFFDADF)

val PrimaryText = InstitutionalTextPrimary
val SecondaryText = InstitutionalTextSecondary
val MutedText = InstitutionalTextMuted
val GlassBorder = InstitutionalBorderSubtle
val GlassTopHighlight = Color.Transparent
val GlassBottomShadow = Color.Transparent
val HeroBlueBorder = InstitutionalBlue.copy(alpha = 0.55f)
val AccentBlueBorder = InstitutionalBlue.copy(alpha = 0.32f)

object InstitutionalSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

object InstitutionalRadius {
    val chip = 8.dp
    val button = 11.dp
    val input = 12.dp
    val card = 14.dp
    val heroCard = 16.dp
    val modal = 18.dp
    val navTop = 22.dp
}

object InstitutionalIconSize {
    val nav = 22.dp
    val chevronBadge = 22.dp
    val action = 24.dp
    val metric = 28.dp
    val badge = 40.dp
    val avatar = 48.dp
}
