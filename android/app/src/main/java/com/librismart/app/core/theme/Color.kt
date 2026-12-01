package com.librismart.app.core.theme

import androidx.compose.ui.graphics.Color

// ==============================================================================
// LibriSmart "Cream & Pastel Green / Pastel Blue" Palette (Easy on the Eyes)
// Warm, calm, academic library aesthetic designed for maximum reading comfort.
// ==============================================================================

// Primary: Botanical Pastel Green (Rich, calming, accessible WCAG AA contrast)
val PastelGreenPrimary = Color(0xFF386641)      // Main action buttons, primary branding
val PastelGreen = Color(0xFF52825D)             // Soft pastel green
val PastelGreenLight = Color(0xFFE8F2EA)        // Soft mint cream container
val PastelGreenDark = Color(0xFF224229)         // Deep evergreen accent
val PastelGreenContainer = Color(0xFFD6E8D9)    // Subtle green container highlight

// Secondary: Gentle Pastel Slate Blue (For secondary tabs, badges, links)
val PastelBluePrimary = Color(0xFF4A778E)       // Calming soft blue
val PastelBlueLight = Color(0xFFE6EFF3)         // Soft baby blue tint
val PastelBlueDark = Color(0xFF274A5C)          // Deep slate blue
val PastelBlueContainer = Color(0xFFD3E4ED)     // Highlight chip

// Legacy Aliases mapped to the new Cream & Pastel palette for full system compatibility
val NavyPrimary = PastelGreenPrimary            // Replaces harsh dark navy with elegant botanical green
val NavyDark = PastelGreenDark
val NavyLight = PastelBluePrimary               // Replaces heavy navy with soothing pastel blue
val NavySecondary = PastelBluePrimary

val SageGreen = PastelGreen
val SageGreenLight = PastelGreenLight
val SageGreenDark = PastelGreenDark

// Backgrounds & Surfaces: Warm Soothing Cream
val CreamBackground = Color(0xFFF9F7F2)         // Soothing warm cream (glare-free, easy on eyes)
val BackgroundIvory = CreamBackground           // Pure warm ivory cream
val CreamSurface = Color(0xFFFFFFFF)            // Pure white card surfaces for clean contrast
val SurfaceWhite = Color(0xFFFFFFFF)
val SurfaceCard = Color(0xFFFFFFFF)
val SurfaceBorder = Color(0xFFE4DFD5)           // Warm cream border
val CreamSurfaceVariant = Color(0xFFF1EEE6)     // Muted cream for unselected chips & inputs

// Text & Typography (Deep Botanical Charcoal - Zero Eye Strain, 100% Readable)
val TextCharcoal = Color(0xFF1B241E)            // Deep charcoal with soft green undertone (ultra-crisp)
val TextSecondary = Color(0xFF536359)           // Soft slate moss (readable secondary text)
val TextMuted = Color(0xFF7A8B81)               // Muted captions

// Status & Indicator Colors (Seating Map & Loans)
val SeatAvailable = Color(0xFF386641)           // Pastel Botanical Green
val SeatOccupied = Color(0xFFC84040)            // Soft Terracotta Red
val SeatReserved = Color(0xFF4A778E)            // Pastel Slate Blue
val SeatMaintenance = Color(0xFF88968D)         // Soft Slate Grey

val AlertError = Color(0xFFC84040)              // Softened Coral / Crimson
val AlertWarning = Color(0xFFC67D26)            // Warm Amber
val AlertSuccess = Color(0xFF386641)            // Pastel Botanical Green
val AlertInfo = Color(0xFF4A778E)               // Soft Pastel Blue

// Dark Theme Variants: Warm Night Cream & Forest Slate (Soft, never harsh pitch-black)
val DarkBackground = Color(0xFF141815)          // Warm dark forest charcoal
val DarkSurface = Color(0xFF1E2520)             // Soothing deep slate
val DarkCard = Color(0xFF27312A)                // Slightly elevated card
val DarkTextPrimary = Color(0xFFF4F6F4)         // Warm cream white text
val DarkTextSecondary = Color(0xFFA6B6AA)       // Muted sage text
