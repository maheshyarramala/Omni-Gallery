package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.ThemeMode

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TagVaultTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColors: Boolean = false,
    accentPreset: AccentPreset = AccentPreset.OCEAN,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val useAmoled = themeMode == ThemeMode.AMOLED

    val accentBase = parseHexColor(accentPreset.primaryHex, BrandPrimaryLight)

    val colorScheme = when {
        dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            val base = if (useDark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (useAmoled) {
                base.copy(
                    background = AmoledCanvas,
                    surface = AmoledCanvas,
                    surfaceContainerLowest = AmoledCanvas,
                    surfaceContainerLow = AmoledSurface,
                    surfaceContainer = AmoledSurface,
                    surfaceContainerHigh = AmoledSurfaceVariant,
                    surfaceContainerHighest = AmoledSurfaceHighest
                )
            } else {
                base
            }
        }
        useDark -> {
            val primary = lerp(accentBase, Color.White, 0.34f)
            val onPrimary = if (primary.luminance() > 0.45f) Color(0xFF0A0D1F) else Color.White
            val primaryContainer = lerp(accentBase, DarkCanvas, 0.62f)
            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = lerp(accentBase, Color.White, 0.78f),
                secondary = lerp(accentBase, Color(0xFFB4B6CC), 0.58f),
                onSecondary = Color(0xFF12131C),
                secondaryContainer = if (useAmoled) AmoledSurfaceVariant else DarkSurfaceVariant,
                onSecondaryContainer = DarkOnSurface,
                tertiary = Color(0xFF66D1C1),
                onTertiary = Color(0xFF06201C),
                background = if (useAmoled) AmoledCanvas else DarkCanvas,
                onBackground = DarkOnSurface,
                surface = if (useAmoled) AmoledCanvas else DarkCanvas,
                onSurface = DarkOnSurface,
                surfaceVariant = if (useAmoled) AmoledSurfaceVariant else DarkSurfaceVariant,
                onSurfaceVariant = DarkOnSurfaceVariant,
                surfaceContainerLowest = if (useAmoled) AmoledCanvas else DarkCanvas,
                surfaceContainerLow = if (useAmoled) AmoledSurface else DarkSurface,
                surfaceContainer = if (useAmoled) AmoledSurface else DarkSurface,
                surfaceContainerHigh = if (useAmoled) AmoledSurfaceVariant else DarkSurfaceVariant,
                surfaceContainerHighest = if (useAmoled) AmoledSurfaceHighest else DarkSurfaceHighest,
                outline = DarkOutline,
                outlineVariant = DarkOutlineVariant
            )
        }
        else -> {
            val onPrimary = if (accentBase.luminance() > 0.52f) Color(0xFF121217) else Color.White
            val primaryContainer = lerp(accentBase, Color.White, 0.86f)
            lightColorScheme(
                primary = accentBase,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = lerp(accentBase, Color(0xFF0E1120), 0.50f),
                secondary = lerp(accentBase, Color(0xFF4F5062), 0.48f),
                onSecondary = Color.White,
                secondaryContainer = LightSurfaceVariant,
                onSecondaryContainer = LightOnSurface,
                tertiary = Color(0xFF0F8F7D),
                onTertiary = Color.White,
                background = LightCanvas,
                onBackground = LightOnSurface,
                surface = LightCanvas,
                onSurface = LightOnSurface,
                surfaceVariant = LightSurfaceVariant,
                onSurfaceVariant = LightOnSurfaceVariant,
                surfaceContainerLowest = LightSurface,
                surfaceContainerLow = LightSurface,
                surfaceContainer = LightSurfaceVariant,
                surfaceContainerHigh = LightSurfaceHigh,
                surfaceContainerHighest = LightSurfaceHighest,
                outline = LightOutline,
                outlineVariant = LightOutlineVariant
            )
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
