package com.stalks.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Paleta STalks (Discord-dark + acentos), agora como design tokens do Compose e não cores hardcoded. */
fun stalksDarkColors() = darkColorScheme(
    primary = Color(0xFF009BDB),      // STalks cyan
    secondary = Color(0xFF014694),    // STalks navy
    background = Color(0xFF2F3035),
    surface = Color(0xFF26272B),
    error = Color(0xFFF23F43),
    onPrimary = Color.White,
    onBackground = Color(0xFFF2F3F5),
    onSurface = Color(0xFFF2F3F5),
)
