package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_15("15m", 15),
    MIN_30("30m", 30),
    MIN_45("45m", 45),
    MIN_60("60m", 60),
    END_OF_VIDEO("End of video", -1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerOptionsSheet(
    autoPlayNext: Boolean,
    backgroundAudio: Boolean,
    sleepTimerRemainingMs: Long?,
    sleepTimerAtEndOfVideo: Boolean,
    loopStartMs: Long?,
    loopEndMs: Long?,
    currentPositionMs: Long,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onSetLoopA: () -> Unit,
    onSetLoopB: () -> Unit,
    onClearLoop: () -> Unit,
    onRestartFromStart: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenInfo: () -> Unit,
    onDeleteVideo: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val rawPrimary = MaterialTheme.colorScheme.primary
    val accent = remember(rawPrimary) {
        if (rawPrimary.luminance() < 0.42f) lerp(rawPrimary, Color.White, 0.36f) else rawPrimary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF14141B),
        contentColor = Color.White
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Playback Options",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )

            // Auto-play next
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-play next", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                    Text(
                        "Automatically play the next video in this folder or list",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                Switch(checked = autoPlayNext, onCheckedChange = onAutoPlayNextChange)
            }

            // Background audio
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Headphones, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background audio", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                    Text(
                        "Keep playing sound when switching apps or locking screen",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                Switch(checked = backgroundAudio, onCheckedChange = onBackgroundAudioChange)
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))

            // Sleep timer
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text("Sleep Timer", style = MaterialTheme.typography.titleSmall, color = accent, modifier = Modifier.weight(1f))
                if (sleepTimerAtEndOfVideo) {
                    Text("Stops at end", style = MaterialTheme.typography.labelMedium, color = accent)
                } else if (sleepTimerRemainingMs != null && sleepTimerRemainingMs > 0L) {
                    Text(formatDuration(sleepTimerRemainingMs), style = MaterialTheme.typography.labelMedium, color = accent)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                SleepTimerOption.entries.forEach { option ->
                    val selected = when (option) {
                        SleepTimerOption.OFF -> !sleepTimerAtEndOfVideo && (sleepTimerRemainingMs == null || sleepTimerRemainingMs <= 0L)
                        SleepTimerOption.END_OF_VIDEO -> sleepTimerAtEndOfVideo
                        else -> {
                            val mins = option.minutes
                            val rem = sleepTimerRemainingMs
                            !sleepTimerAtEndOfVideo && mins != null && rem != null && rem > 0L &&
                                rem > (mins - 15) * 60_000L && rem <= mins * 60_000L
                        }
                    }
                    Surface(
                        color = if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(50),
                        onClick = { onSelectSleepTimer(option) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = option.label,
                            color = if (selected) accent else Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))

            // A-B Loop
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Repeat, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text("A–B Loop", style = MaterialTheme.typography.titleSmall, color = accent, modifier = Modifier.weight(1f))
                if (loopStartMs != null || loopEndMs != null) {
                    TextButton(onClick = onClearLoop) {
                        Text("Clear", color = Color(0xFFFF8A80))
                    }
                }
            }
            Text(
                text = when {
                    loopStartMs != null && loopEndMs != null ->
                        "Looping ${formatDuration(loopStartMs)} → ${formatDuration(loopEndMs)}"
                    loopStartMs != null ->
                        "Start A set at ${formatDuration(loopStartMs)}. Tap Set B at the end point."
                    else ->
                        "Current time: ${formatDuration(currentPositionMs)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onSetLoopA,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = loopStartMs?.let { "A: ${formatDuration(it)}" } ?: "Set A",
                        color = if (loopStartMs != null) accent else Color.White,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onSetLoopB,
                    enabled = loopStartMs != null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = loopEndMs?.let { "B: ${formatDuration(it)}" } ?: "Set B",
                        color = if (loopEndMs != null) accent else Color.White.copy(alpha = if (loopStartMs != null) 1f else 0.45f),
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))

            OutlinedButton(
                onClick = {
                    onRestartFromStart()
                    onDismiss()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Restart from 0:00")
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenTags()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Label, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tags", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenInfo()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Video Info", maxLines = 1)
                }
            }

            if (onDeleteVideo != null) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onDeleteVideo()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8A80)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete Video…")
                }
            }
        }
    }
}
