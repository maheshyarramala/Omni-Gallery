package com.example.ui.audio

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import kotlin.math.abs

private val PalettePairs = listOf(
    Pair(Color(0xFF4F46E5), Color(0xFF7C3AED)),
    Pair(Color(0xFF0EA5E9), Color(0xFF2563EB)),
    Pair(Color(0xFFEC4899), Color(0xFFF43F5E)),
    Pair(Color(0xFF10B981), Color(0xFF0D9488)),
    Pair(Color(0xFFF59E0B), Color(0xFFEA580C)),
    Pair(Color(0xFF8B5CF6), Color(0xFFD946EF)),
    Pair(Color(0xFF14B8A6), Color(0xFF06B6D4)),
    Pair(Color(0xFF6366F1), Color(0xFF3B82F6))
)

fun gradientForSeed(seed: String): Brush {
    val pair = PalettePairs[abs(seed.hashCode()) % PalettePairs.size]
    return Brush.linearGradient(listOf(pair.first, pair.second))
}

fun paletteColorsForSeed(seed: String): Pair<Color, Color> =
    PalettePairs[abs(seed.hashCode()) % PalettePairs.size]

@Composable
fun AudioArtwork(
    artUri: Uri?,
    seed: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    fallbackIcon: ImageVector = Icons.Filled.MusicNote,
    iconSize: Dp = 24.dp
) {
    val context = LocalContext.current
    val gradient = remember(seed) { gradientForSeed(seed) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(gradient)
    ) {
        if (artUri != null) {
            val request = remember(artUri) {
                ImageRequest.Builder(context)
                    .data(artUri)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                loading = {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(iconSize)
                    )
                },
                error = {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(iconSize)
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
