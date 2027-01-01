package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs

@Composable
fun VerticalGestureHudPill(
    icon: ImageVector,
    fraction: Float,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .width(6.dp)
                    .height(104.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(fraction.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                )
            }
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun HorizontalSeekPreviewCard(
    targetMs: Long,
    deltaMs: Long,
    durationMs: Long,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val sign = if (deltaMs >= 0L) "+" else "-"
    val deltaText = "$sign${formatDuration(abs(deltaMs))}"
    val fraction = if (durationMs > 0L) (targetMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        color = Color.Black.copy(alpha = 0.8f),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (deltaMs >= 0L) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = deltaText,
                    color = accent,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${formatDuration(targetMs)} / ${formatDuration(durationMs)}",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .width(148.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                )
            }
        }
    }
}

@Composable
fun UnlockScreenPill(
    onUnlock: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(50),
        onClick = onUnlock,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("video_unlock_button")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Unlock screen",
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Tap to Unlock",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ResumePlaybackBanner(
    resumedAtMs: Long,
    accent: Color,
    onStartOver: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.8f),
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Text(
                text = "Resumed at ${formatDuration(resumedAtMs)}",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = onStartOver) {
                Text("Start Over", color = accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun StatusInfoChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onClick != null) {
        Surface(
            color = Color.Black.copy(alpha = 0.7f),
            shape = RoundedCornerShape(50),
            onClick = onClick,
            modifier = modifier.minimumInteractiveComponentSize()
        ) {
            StatusChipContent(icon, label, accent)
        }
    } else {
        Surface(
            color = Color.Black.copy(alpha = 0.7f),
            shape = RoundedCornerShape(50),
            modifier = modifier
        ) {
            StatusChipContent(icon, label, accent)
        }
    }
}

@Composable
private fun StatusChipContent(icon: ImageVector, label: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
        Text(text = label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ZoomResetPill(
    zoomScale: Float,
    accent: Color,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    StatusInfoChip(
        icon = Icons.Filled.ZoomIn,
        label = String.format(Locale.US, "%.1f×  Reset", zoomScale),
        accent = accent,
        onClick = onReset,
        modifier = modifier
    )
}

@Composable
fun LoopStatusPill(
    startMs: Long,
    endMs: Long?,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (endMs != null) {
        "A–B: ${formatDuration(startMs)} → ${formatDuration(endMs)}"
    } else {
        "A: ${formatDuration(startMs)}"
    }
    StatusInfoChip(icon = Icons.Filled.Repeat, label = label, accent = accent, onClick = onClick, modifier = modifier)
}

@Composable
fun SleepTimerPill(
    remainingMs: Long?,
    endOfVideo: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when {
        endOfVideo -> "Sleep: end"
        remainingMs != null && remainingMs > 0L -> "Sleep: ${formatDuration(remainingMs)}"
        else -> return
    }
    StatusInfoChip(icon = Icons.Filled.Timer, label = label, accent = accent, onClick = onClick, modifier = modifier)
}
