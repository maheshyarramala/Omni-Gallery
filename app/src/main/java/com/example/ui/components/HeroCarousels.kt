package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.MediaItemUi
import com.example.ui.theme.TabularMetaStyle
import java.util.Calendar

data class MemoryHighlight(
    val id: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val coverUri: String,
    val targetItem: MediaItemUi,
    val orderedIds: List<Long>,
    val accentTint: Color
)

/**
 * Builds lightweight, 100% offline highlight cards from the user's current media list.
 */
fun buildMemoryHighlights(
    items: List<MediaItemUi>,
    primaryAccent: Color,
    tertiaryAccent: Color
): List<MemoryHighlight> {
    if (items.size < 4) return emptyList()
    val highlights = mutableListOf<MemoryHighlight>()

    val nowCal = Calendar.getInstance()
    val todayMonth = nowCal.get(Calendar.MONTH)
    val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)
    val todayYear = nowCal.get(Calendar.YEAR)
    val tmpCal = Calendar.getInstance()

    val onThisDay = items.filter { item ->
        if (item.dateTaken <= 0L) return@filter false
        tmpCal.timeInMillis = item.dateTaken
        tmpCal.get(Calendar.MONTH) == todayMonth &&
            tmpCal.get(Calendar.DAY_OF_MONTH) == todayDay &&
            tmpCal.get(Calendar.YEAR) < todayYear
    }
    if (onThisDay.isNotEmpty()) {
        val cover = onThisDay.first()
        highlights += MemoryHighlight(
            id = "on_this_day",
            badge = "ON THIS DAY",
            title = "Memories from today",
            subtitle = "${onThisDay.size} moment${if (onThisDay.size == 1) "" else "s"}",
            icon = Icons.Filled.History,
            coverUri = cover.contentUri,
            targetItem = cover,
            orderedIds = onThisDay.map { it.id },
            accentTint = primaryAccent
        )
    }

    val favorites = items.filter { it.isFavorite }
    if (favorites.isNotEmpty()) {
        val cover = favorites.first()
        highlights += MemoryHighlight(
            id = "favorites",
            badge = "SAVED",
            title = "Favorite shots",
            subtitle = "${favorites.size} saved",
            icon = Icons.Filled.Favorite,
            coverUri = cover.contentUri,
            targetItem = cover,
            orderedIds = favorites.map { it.id },
            accentTint = Color(0xFFFF5C8A)
        )
    }

    val recentPhotos = items.filter { !it.isVideo }.take(24)
    if (recentPhotos.isNotEmpty() && highlights.size < 3) {
        val cover = recentPhotos.first()
        highlights += MemoryHighlight(
            id = "recent_highlights",
            badge = "HIGHLIGHTS",
            title = "Latest captures",
            subtitle = "${recentPhotos.size} recent",
            icon = Icons.Filled.AutoAwesome,
            coverUri = cover.contentUri,
            targetItem = cover,
            orderedIds = recentPhotos.map { it.id },
            accentTint = tertiaryAccent
        )
    }

    val topBucket = items.groupBy { it.bucketId }
        .maxByOrNull { it.value.size }
        ?.value
    if (topBucket != null && topBucket.size >= 3) {
        val cover = topBucket.first()
        val bucketTitle = cover.bucketName.ifBlank { "Collection" }
        highlights += MemoryHighlight(
            id = "top_bucket_${cover.bucketId}",
            badge = "COLLECTION",
            title = bucketTitle,
            subtitle = "${topBucket.size} items",
            icon = Icons.Filled.AutoAwesome,
            coverUri = cover.contentUri,
            targetItem = cover,
            orderedIds = topBucket.map { it.id },
            accentTint = primaryAccent
        )
    }

    return highlights.distinctBy { it.id }.take(4)
}

@Composable
fun MemoriesHeroCarousel(
    highlights: List<MemoryHighlight>,
    onOpenHighlight: (MemoryHighlight) -> Unit,
    modifier: Modifier = Modifier
) {
    if (highlights.isEmpty()) return
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp)
            .testTag("memories_hero_carousel")
    ) {
        EditorialSectionHeader(
            title = "Highlights",
            badgeText = "${highlights.size}"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(highlights, key = { it.id }) { highlight ->
                val interactionSource = remember { MutableInteractionSource() }
                val cacheKey = remember(highlight.targetItem.id, highlight.targetItem.dateModified) {
                    "hero_${highlight.targetItem.id}_${highlight.targetItem.dateModified}"
                }
                val request = remember(highlight.coverUri, cacheKey) {
                    ImageRequest.Builder(context)
                        .data(Uri.parse(highlight.coverUri))
                        .size(480)
                        .memoryCacheKey(cacheKey)
                        .diskCacheKey(cacheKey)
                        .allowRgb565(true)
                        .crossfade(false)
                        .build()
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 4.dp,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .width(236.dp)
                        .height(142.dp)
                        .pressScale(interactionSource, pressedScale = 0.96f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenHighlight(highlight)
                            }
                        )
                        .testTag("memory_card_${highlight.id}")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = request,
                            contentDescription = highlight.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0f to Color.Black.copy(alpha = 0.14f),
                                            0.45f to Color.Black.copy(alpha = 0.25f),
                                            1f to Color.Black.copy(alpha = 0.84f)
                                        )
                                    )
                                )
                        )
                        Surface(
                            shape = CircleShape,
                            color = highlight.accentTint.copy(alpha = 0.90f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = highlight.icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = highlight.badge,
                                    style = TabularMetaStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = highlight.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = highlight.subtitle,
                                style = TabularMetaStyle,
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

data class ContinueWatchingEntry(
    val item: MediaItemUi,
    val positionMs: Long,
    val progress: Float
)

@Composable
fun ContinueWatchingCarousel(
    entries: List<ContinueWatchingEntry>,
    onOpenVideo: (MediaItemUi) -> Unit,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp)
            .testTag("continue_watching_carousel")
    ) {
        EditorialSectionHeader(
            title = "Continue Watching",
            badgeText = "${entries.size}"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { it.item.id }) { entry ->
                val interactionSource = remember { MutableInteractionSource() }
                val remainingMs = (entry.item.durationMs - entry.positionMs).coerceAtLeast(0L)
                val cacheKey = remember(entry.item.id, entry.item.dateModified) {
                    "cw_${entry.item.id}_${entry.item.dateModified}"
                }
                val request = remember(entry.item.contentUri, cacheKey) {
                    ImageRequest.Builder(context)
                        .data(Uri.parse(entry.item.contentUri))
                        .size(440)
                        .memoryCacheKey(cacheKey)
                        .diskCacheKey(cacheKey)
                        .allowRgb565(true)
                        .crossfade(false)
                        .build()
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(204.dp)
                        .pressScale(interactionSource, pressedScale = 0.96f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenVideo(entry.item)
                            }
                        )
                        .testTag("continue_watching_${entry.item.id}")
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 4.dp,
                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = request,
                                contentDescription = entry.item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.15f),
                                                Color.Black.copy(alpha = 0.72f)
                                            )
                                        )
                                    )
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.52f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Resume video",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (remainingMs > 0L) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.68f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 8.dp, bottom = 10.dp)
                                ) {
                                    Text(
                                        text = "${formatDuration(remainingMs)} left",
                                        style = TabularMetaStyle,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(Color.White.copy(alpha = 0.25f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(entry.progress.coerceIn(0.03f, 1f))
                                        .height(4.dp)
                                        .background(Brush.horizontalGradient(listOf(primary, tertiary)))
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        Text(
                            text = entry.item.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                }
            }
        }
    }
}
