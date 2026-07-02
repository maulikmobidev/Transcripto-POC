package com.transcripto.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// ─── Light Color Scheme ───────────────────────────────────────────────────────
private val LightColorScheme = lightColorScheme(
    primary              = Primary10,           // #0F172A — dark navy
    onPrimary            = NeutralSurface,      // #FFFFFF
    primaryContainer     = Primary20,           // #1E293B
    onPrimaryContainer   = Primary90,           // #E2E8F0

    secondary            = Secondary40,         // #3B82F6 — blue
    onSecondary          = NeutralSurface,      // #FFFFFF
    secondaryContainer   = Secondary90,         // #DBEaFE
    onSecondaryContainer = Secondary10,         // #1D4ED8

    tertiary             = Tertiary40,          // #64748B
    onTertiary           = NeutralSurface,
    tertiaryContainer    = Tertiary90,          // #E2E8F0
    onTertiaryContainer  = Primary10,

    background           = NeutralBackground,  // #F8FAFC
    onBackground         = Primary10,          // #0F172A

    surface              = NeutralSurface,     // #FFFFFF
    onSurface            = Primary10,          // #0F172A
    surfaceVariant       = NeutralVariant,     // #E2E8F0
    onSurfaceVariant     = Tertiary40,         // #64748B

    outline              = NeutralOutline,     // #CBD5E1
    outlineVariant       = NeutralVariant,

    error                = Error,              // #EF4444
    onError              = OnError             // #FFFFFF
)

// ─── Dark Color Scheme ────────────────────────────────────────────────────────
private val DarkColorScheme = darkColorScheme(
    primary              = Primary80,           // #CBD5E1
    onPrimary            = Primary10,           // #0F172A
    primaryContainer     = Primary20,           // #1E293B
    onPrimaryContainer   = Primary90,           // #E2E8F0

    secondary            = Secondary80,         // #BFDBFE
    onSecondary          = Secondary10,         // #1D4ED8
    secondaryContainer   = Secondary10,
    onSecondaryContainer = Secondary90,

    tertiary             = Tertiary80,          // #CBD5E1
    onTertiary           = Primary10,
    tertiaryContainer    = Primary30,           // #334155
    onTertiaryContainer  = Tertiary90,

    background           = Primary10,           // #0F172A — full dark BG
    onBackground         = Primary99,           // #F8FAFC

    surface              = Primary20,           // #1E293B
    onSurface            = Primary90,           // #E2E8F0
    surfaceVariant       = Primary30,           // #334155
    onSurfaceVariant     = Primary80,           // #CBD5E1

    outline              = Primary40,           // #475569
    outlineVariant       = Primary30,

    error                = Error,
    onError              = OnError
)

// ─── Theme Entry Point ────────────────────────────────────────────────────────
@Composable
fun TranscriptoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Dynamic color intentionally disabled — we use our curated design system tokens.
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = Typography,
        content     = content
    )
}