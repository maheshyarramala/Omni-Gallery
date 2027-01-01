package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Signature editorial palette: true neutral obsidian / crisp gallery paper + refined cobalt accent
val BrandPrimaryLight = Color(0xFF4259E6)
val BrandPrimaryDark = Color(0xFF8CA0FF)

// Legacy aliases kept for any references across theme helpers
val EmeraldPrimaryLight = BrandPrimaryLight
val EmeraldPrimaryDark = BrandPrimaryDark

val LightCanvas = Color(0xFFF7F7FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECECF2)
val LightSurfaceHigh = Color(0xFFE3E3EC)
val LightSurfaceHighest = Color(0xFFDADAE6)
val LightOnSurface = Color(0xFF121217)
val LightOnSurfaceVariant = Color(0xFF5D5D6B)
val LightOutline = Color(0xFFC8C8D4)
val LightOutlineVariant = Color(0xFFE4E4EC)

val DarkCanvas = Color(0xFF0A0A0E)
val DarkSurface = Color(0xFF13131A)
val DarkSurfaceVariant = Color(0xFF1C1C25)
val DarkSurfaceHighest = Color(0xFF252531)
val DarkOnSurface = Color(0xFFF2F2F7)
val DarkOnSurfaceVariant = Color(0xFF9A9AAA)
val DarkOutline = Color(0xFF343444)
val DarkOutlineVariant = Color(0xFF22222D)

val AmoledCanvas = Color(0xFF000000)
val AmoledSurface = Color(0xFF0C0C10)
val AmoledSurfaceVariant = Color(0xFF16161E)
val AmoledSurfaceHighest = Color(0xFF20202A)

private val parsedColorCache = java.util.concurrent.ConcurrentHashMap<String, Color>()

fun parseHexColor(hex: String, fallback: Color = BrandPrimaryLight): Color {
    parsedColorCache[hex]?.let { return it }
    val parsed = runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
    parsedColorCache[hex] = parsed
    return parsed
}
