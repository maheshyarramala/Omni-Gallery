package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import com.example.data.prefs.SubtitleBgStyle
import com.example.data.prefs.SubtitleColorOption
import java.util.Locale

data class VideoTrackOption(
    val group: Tracks.Group,
    val trackIndex: Int,
    val title: String,
    val subtitle: String,
    val isSelected: Boolean,
    val isSupported: Boolean
)

fun extractTrackOptions(tracks: Tracks, trackType: Int): List<VideoTrackOption> {
    val result = mutableListOf<VideoTrackOption>()
    var indexCounter = 1
    for (group in tracks.groups) {
        if (group.type != trackType) continue
        for (i in 0 until group.length) {
            val format = group.getTrackFormat(i)
            val isSelected = group.isTrackSelected(i)
            val isSupported = group.isTrackSupported(i)
            val title = buildTrackTitle(format, trackType, indexCounter)
            val subtitle = buildTrackSubtitle(format, trackType, isSupported)
            result.add(
                VideoTrackOption(
                    group = group,
                    trackIndex = i,
                    title = title,
                    subtitle = subtitle,
                    isSelected = isSelected,
                    isSupported = isSupported
                )
            )
            indexCounter++
        }
    }
    return result
}

private fun buildTrackTitle(format: Format, trackType: Int, fallbackIndex: Int): String {
    val langCode = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED && it != "und" }
    val langName = langCode?.let {
        runCatching {
            val display = Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault())
            display.takeIf { name -> name.isNotBlank() && !name.equals(it, ignoreCase = true) }
                ?: it.uppercase(Locale.getDefault())
        }.getOrDefault(it.uppercase(Locale.getDefault()))
    }
    val label = format.label?.trim()?.takeIf { it.isNotEmpty() }
    val kind = if (trackType == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitle"
    return when {
        langName != null && label != null && !label.equals(langName, ignoreCase = true) -> "$langName • $label"
        langName != null -> langName
        label != null -> label
        else -> "$kind Track $fallbackIndex"
    }
}

private fun buildTrackSubtitle(format: Format, trackType: Int, isSupported: Boolean): String {
    val parts = mutableListOf<String>()
    val codecLabel = when (format.sampleMimeType) {
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_AC3 -> "AC-3"
        MimeTypes.AUDIO_E_AC3 -> "E-AC-3"
        MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3 Atmos"
        MimeTypes.AUDIO_DTS -> "DTS"
        MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
        MimeTypes.AUDIO_DTS_EXPRESS -> "DTS Express"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_VORBIS -> "Vorbis"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        MimeTypes.AUDIO_MPEG -> "MP3"
        MimeTypes.AUDIO_MPEG_L2 -> "MP2"
        MimeTypes.AUDIO_ALAC -> "ALAC"
        MimeTypes.AUDIO_RAW -> "PCM"
        MimeTypes.TEXT_SSA -> "ASS/SSA"
        MimeTypes.APPLICATION_SUBRIP -> "SRT"
        MimeTypes.APPLICATION_PGS -> "PGS"
        MimeTypes.TEXT_VTT -> "WebVTT"
        MimeTypes.APPLICATION_DVBSUBS -> "DVB"
        MimeTypes.APPLICATION_VOBSUB -> "VobSub"
        MimeTypes.APPLICATION_TTML -> "TTML"
        else -> format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
    }
    if (!codecLabel.isNullOrBlank()) parts.add(codecLabel)

    if (trackType == C.TRACK_TYPE_AUDIO) {
        when (format.channelCount) {
            1 -> parts.add("Mono")
            2 -> parts.add("Stereo")
            6 -> parts.add("5.1")
            8 -> parts.add("7.1")
            else -> if (format.channelCount > 0) parts.add("${format.channelCount} ch")
        }
    }
    if ((format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) parts.add("Forced")
    if ((format.roleFlags and C.ROLE_FLAG_CAPTION) != 0) parts.add("CC")
    if (!isSupported) parts.add("Unsupported")
    return parts.joinToString(" • ").ifBlank { if (trackType == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitle" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoTrackPickerSheet(
    audioTracks: List<VideoTrackOption>,
    subtitleTracks: List<VideoTrackOption>,
    subtitlesDisabled: Boolean,
    externalSubtitleName: String?,
    subtitleScale: Float,
    subtitleColor: SubtitleColorOption,
    subtitleBgStyle: SubtitleBgStyle,
    subtitleDelayMs: Long,
    onSelectAudio: (VideoTrackOption) -> Unit,
    onSelectSubtitle: (VideoTrackOption) -> Unit,
    onDisableSubtitles: () -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onClearExternalSubtitle: () -> Unit = {},
    onSubtitleScaleChange: (Float) -> Unit,
    onSubtitleColorChange: (SubtitleColorOption) -> Unit,
    onSubtitleBgStyleChange: (SubtitleBgStyle) -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val rawPrimary = MaterialTheme.colorScheme.primary
    val accent = remember(rawPrimary) {
        if (rawPrimary.luminance() < 0.42f) lerp(rawPrimary, Color.White, 0.36f) else rawPrimary
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14141B),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Audio & Subtitles",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Spacer(Modifier.height(16.dp))

            // Audio Section
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Audiotrack,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Audio Language",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
            }
            Spacer(Modifier.height(8.dp))

            if (audioTracks.isEmpty()) {
                Text(
                    text = "No audio tracks detected in this file.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                audioTracks.forEach { option ->
                    TrackOptionRow(
                        title = option.title,
                        subtitle = option.subtitle,
                        selected = option.isSelected,
                        enabled = option.isSupported,
                        accent = accent,
                        onClick = {
                            onSelectAudio(option)
                            onDismiss()
                        }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(16.dp))

            // Subtitles Section
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Subtitles,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Subtitles",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onLoadExternalSubtitle()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = externalSubtitleName?.let { "Loaded: $it" } ?: "Load external subtitle (.srt / .vtt / .ass)",
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (externalSubtitleName != null) {
                    IconButton(
                        onClick = onClearExternalSubtitle
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove external subtitle",
                            tint = Color(0xFFFF8A80)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            val offSelected = subtitlesDisabled || subtitleTracks.none { it.isSelected }
            TrackOptionRow(
                title = "Off",
                subtitle = "Hide subtitles",
                selected = offSelected,
                enabled = true,
                accent = accent,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.SubtitlesOff,
                        contentDescription = null,
                        tint = if (offSelected) accent else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    onDisableSubtitles()
                    onDismiss()
                }
            )

            if (subtitleTracks.isEmpty()) {
                Text(
                    text = "No embedded subtitle tracks in this video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                )
            } else {
                subtitleTracks.forEach { option ->
                    TrackOptionRow(
                        title = option.title,
                        subtitle = option.subtitle,
                        selected = !subtitlesDisabled && option.isSelected,
                        enabled = option.isSupported,
                        accent = accent,
                        onClick = {
                            onSelectSubtitle(option)
                            onDismiss()
                        }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(14.dp))

            // Subtitle Appearance & Sync
            Text(
                text = "Subtitle Style & Sync",
                style = MaterialTheme.typography.titleSmall,
                color = accent
            )
            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Size",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.width(52.dp)
                )
                Slider(
                    value = subtitleScale,
                    onValueChange = onSubtitleScaleChange,
                    valueRange = 0.6f..1.8f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(subtitleScale * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.width(46.dp)
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                SubtitleColorOption.entries.forEach { option ->
                    val isSelected = option == subtitleColor
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(option.argb))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) accent else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .clickable { onSubtitleColorChange(option) }
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = option.label,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Style",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                SubtitleBgStyle.entries.forEach { style ->
                    val selected = style == subtitleBgStyle
                    Surface(
                        color = if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(50),
                        onClick = { onSubtitleBgStyleChange(style) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = style.label,
                            color = if (selected) accent else Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Timing sync",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        text = if (externalSubtitleName != null) {
                            "Shifts loaded subtitle (-5s to +5s)"
                        } else {
                            "Load .srt/.vtt for full ±5s sync"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                }
                val syncActive = externalSubtitleName != null || !subtitlesDisabled
                IconButton(
                    onClick = { onSubtitleDelayChange((subtitleDelayMs - 250L).coerceAtLeast(-5000L)) },
                    enabled = syncActive && (externalSubtitleName != null || subtitleDelayMs > 0L)
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Earlier subtitles", tint = Color.White)
                }
                Text(
                    text = String.format(Locale.US, "%+.2fs", subtitleDelayMs / 1000f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (subtitleDelayMs != 0L) accent else Color.White
                )
                IconButton(
                    onClick = { onSubtitleDelayChange((subtitleDelayMs + 250L).coerceAtMost(5000L)) },
                    enabled = syncActive
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Delay subtitles", tint = Color.White)
                }
                if (subtitleDelayMs != 0L) {
                    TextButton(onClick = { onSubtitleDelayChange(0L) }) {
                        Text("Reset", color = accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val bg = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.42f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else Color.White.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else if (!enabled) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.White.copy(alpha = 0.08f)
            ) {
                Text(
                    text = "N/A",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
