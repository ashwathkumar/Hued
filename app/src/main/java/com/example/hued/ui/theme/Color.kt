package com.example.hued.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * A deliberately neutral palette.
 *
 * Hued's whole job is judging colour, and simultaneous contrast is real: a tinted surface shifts
 * how the swatch sitting on it is perceived. Every token here is achromatic or very nearly so,
 * so the only colour on screen is the colour being looked at.
 */

// Light
val InkLight = Color(0xFF121212)
val InkMutedLight = Color(0xFF4A4A4A)
val SurfaceLight = Color(0xFFFBFBFB)
val SurfaceVariantLight = Color(0xFFE8E8E8)
val BackgroundLight = Color(0xFFF4F4F4)
val AccentLight = Color(0xFF2B2B2B)
val AccentContainerLight = Color(0xFFE0E0E0)
val OutlineLight = Color(0xFF8C8C8C)
val OutlineVariantLight = Color(0xFFD0D0D0)

// Dark
val InkDark = Color(0xFFF1F1F1)
val InkMutedDark = Color(0xFFBDBDBD)
val SurfaceDark = Color(0xFF151515)
val SurfaceVariantDark = Color(0xFF2E2E2E)
val BackgroundDark = Color(0xFF0E0E0E)
val AccentDark = Color(0xFFEDEDED)
val AccentContainerDark = Color(0xFF343434)
val OutlineDark = Color(0xFF8A8A8A)
val OutlineVariantDark = Color(0xFF454545)

// Errors keep a hue — a warning that reads as "just more grey" is no warning at all.
val ErrorLight = Color(0xFFB3261E)
val ErrorContainerLight = Color(0xFFF9DEDC)
val OnErrorContainerLight = Color(0xFF410E0B)
val ErrorDark = Color(0xFFF2B8B5)
val ErrorContainerDark = Color(0xFF601410)
val OnErrorContainerDark = Color(0xFFF9DEDC)
