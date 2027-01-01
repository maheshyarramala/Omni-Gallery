package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Default architectural emerald palette (warm paper light / deep obsidian dark)
val EmeraldPrimaryLight = Color(0xFF1B6E53)
val EmeraldPrimaryDark = Color(0xFF6DD9B1)
val EmeraldContainerLight = Color(0xFFCFF2E3)
val EmeraldContainerDark = Color(0xFF0E4735)

val LightCanvas = Color(0xFFFAF9F6)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEFEDE8)
val LightOnSurface = Color(0xFF181C1A)
val LightOnSurfaceVariant = Color(0xFF565E59)

val DarkCanvas = Color(0xFF111413)
val DarkSurface = Color(0xFF181C1B)
val DarkSurfaceVariant = Color(0xFF232927)
val DarkOnSurface = Color(0xFFECEFE9)
val DarkOnSurfaceVariant = Color(0xFFB3BCB7)

val AmoledCanvas = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0C0B)
val AmoledSurfaceVariant = Color(0xFF171A18)

private val parsedColorCache = java.util.concurrent.ConcurrentHashMap<String, Color>()

fun parseHexColor(hex: String, fallback: Color = EmeraldPrimaryLight): Color {
    parsedColorCache[hex]?.let { return it }
    val parsed = runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
    parsedColorCache[hex] = parsed
    return parsed
}
