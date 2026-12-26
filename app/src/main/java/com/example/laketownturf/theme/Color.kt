package com.example.laketownturf.theme

import androidx.compose.ui.graphics.Color

// ══════════════════════════════════════════════════════════
// DARK PALETTE
// ══════════════════════════════════════════════════════════
val DarkNavy = Color(0xFF101113)
val DarkNavySurface = Color(0xFF191A1E)
val DarkNavyVariant = Color(0xFF0B0C0E)
val CardBackgroundDark = Color(0xFF24252A)
val CardBorderDark = Color(0xFF383A41)

// ══════════════════════════════════════════════════════════
// LIGHT PALETTE
// ══════════════════════════════════════════════════════════
val LightBackground = Color(0xFFF2F7F4)
val LightSurface = Color(0xFFFFFFFF)
val LightVariant = Color(0xFFE6F0EA)
val CardBackgroundLight = Color(0xFFFFFFFF)
val CardBorderLight = Color(0xFFD3E2D9)

// ══════════════════════════════════════════════════════════
// SHARED ACCENT COLORS (same in both themes)
// ══════════════════════════════════════════════════════════

// Greens
val PrimaryGreen = Color(0xFF75E9A4)
val DarkGreen = Color(0xFF006747)
val GreenTint = Color(0xFFD9F9E6)
val GreenSurface = Color(0xFF303238)

// Amber CTA
val AmberCTA = Color(0xFFFFCA72)
val AmberDark = Color(0xFF814600)
val AmberLight = Color(0xFFFFF0D5)

// Danger
val DangerRed = Color(0xFFFF9292)
val DangerRedDark = Color(0xFFB42D3A)
val DangerSurface = Color(0xFF481E29)

// ══════════════════════════════════════════════════════════
// TEXT (kept for backward-compat, screens should migrate to colorScheme)
// ══════════════════════════════════════════════════════════
val TextPrimary = Color(0xFFF6F6F8)
val TextSecondary = Color(0xFFBDC0C9)
val TextTertiary = Color(0xFFA7A9B3)
val TextOnPrimary = Color(0xFF101113)

val TextPrimaryLight = Color(0xFF10281F)
val TextSecondaryLight = Color(0xFF4F675D)
val TextTertiaryLight = Color(0xFF61766D)

// Misc
val ShimmerBase = Color(0xFF25262C)
val ShimmerHighlight = Color(0xFF383A41)
val Divider = Color(0xFF383A41)

// Legacy aliases – screens being migrated can still reference these
val CardBackground = CardBackgroundDark
val CardBorder = CardBorderDark
