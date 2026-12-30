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
    accentPreset: AccentPreset = AccentPreset.EMERALD,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val useAmoled = themeMode == ThemeMode.AMOLED

    val accentBase = parseHexColor(accentPreset.primaryHex, EmeraldPrimaryLight)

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
                    surfaceContainerHighest = AmoledSurfaceVariant
                )
            } else {
                base
            }
        }
        useDark -> {
            val primary = lerp(accentBase, Color.White, 0.42f)
            val primaryContainer = lerp(accentBase, Color.Black, 0.45f)
            darkColorScheme(
                primary = primary,
                onPrimary = Color(0xFF062118),
                primaryContainer = primaryContainer,
                onPrimaryContainer = lerp(accentBase, Color.White, 0.80f),
                secondary = lerp(accentBase, Color(0xFF8FA79C), 0.5f),
                onSecondary = Color(0xFF10201A),
                secondaryContainer = if (useAmoled) AmoledSurfaceVariant else DarkSurfaceVariant,
                onSecondaryContainer = DarkOnSurface,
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
                surfaceContainerHighest = if (useAmoled) Color(0xFF202422) else Color(0xFF2D3532),
                outline = Color(0xFF39423E),
                outlineVariant = Color(0xFF262D2A)
            )
        }
        else -> {
            val primaryContainer = lerp(accentBase, Color.White, 0.84f)
            lightColorScheme(
                primary = accentBase,
                onPrimary = Color.White,
                primaryContainer = primaryContainer,
                onPrimaryContainer = lerp(accentBase, Color.Black, 0.55f),
                secondary = lerp(accentBase, Color(0xFF4F5D57), 0.4f),
                onSecondary = Color.White,
                secondaryContainer = LightSurfaceVariant,
                onSecondaryContainer = LightOnSurface,
                background = LightCanvas,
                onBackground = LightOnSurface,
                surface = LightCanvas,
                onSurface = LightOnSurface,
                surfaceVariant = LightSurfaceVariant,
                onSurfaceVariant = LightOnSurfaceVariant,
                surfaceContainerLowest = LightSurface,
                surfaceContainerLow = LightSurface,
                surfaceContainer = LightSurfaceVariant,
                surfaceContainerHigh = Color(0xFFE7E4DE),
                surfaceContainerHighest = Color(0xFFDFDCD5),
                outline = Color(0xFFC9C4BC),
                outlineVariant = Color(0xFFE2DDD5)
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
