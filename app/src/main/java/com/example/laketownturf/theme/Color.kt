package com.example.laketownturf.theme

import androidx.compose.ui.graphics.Color

// ══════════════════════════════════════════════════════════
// DARK PALETTE
// ══════════════════════════════════════════════════════════
val DarkNavy = Color(0xFF091712)
val DarkNavySurface = Color(0xFF10231D)
val DarkNavyVariant = Color(0xFF06130F)
val CardBackgroundDark = Color(0xFF152B24)
val CardBorderDark = Color(0xFF2B433A)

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
val GreenSurface = Color(0xFF134732)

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
val TextPrimary = Color(0xFFF3FAF6)
val TextSecondary = Color(0xFFA8BEB4)
val TextTertiary = Color(0xFF89A398)
val TextOnPrimary = Color(0xFF082218)

val TextPrimaryLight = Color(0xFF10281F)
val TextSecondaryLight = Color(0xFF4F675D)
val TextTertiaryLight = Color(0xFF61766D)

// Misc
val ShimmerBase = Color(0xFF19362C)
val ShimmerHighlight = Color(0xFF2B433A)
val Divider = Color(0xFF2B433A)

// Legacy aliases – screens being migrated can still reference these
val CardBackground = CardBackgroundDark
val CardBorder = CardBorderDark
