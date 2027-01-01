package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.model.MediaItemUi
import com.example.ui.theme.parseHexColor

private val TileShape = RoundedCornerShape(3.dp)
private val SelectedTileShape = RoundedCornerShape(10.dp)
private val SelectedInnerShape = RoundedCornerShape(7.dp)
private val PillShape = RoundedCornerShape(6.dp)
private val PillBackground = Color(0x99000000)
private val FavoriteTint = Color(0xFFFF5C7C)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGridItem(
    item: MediaItemUi,
    isSelected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbPixelSize: Int = 288,
    resumeProgress: Float? = null
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val outerShape = if (isSelected) SelectedTileShape else TileShape
    val cacheKey = remember(item.id, item.dateModified, thumbPixelSize) {
        "thumb_${item.id}_${item.dateModified}_$thumbPixelSize"
    }
    val imageRequest = remember(item.contentUri, thumbPixelSize, item.isVaultEncrypted, cacheKey) {
        ImageRequest.Builder(context)
            .data(Uri.parse(item.contentUri))
            .size(thumbPixelSize)
            .allowRgb565(true)
            .crossfade(false)
            .apply {
                if (item.isVaultEncrypted) {
                    diskCachePolicy(CachePolicy.DISABLED)
                    memoryCachePolicy(CachePolicy.DISABLED)
                } else {
                    memoryCacheKey(cacheKey)
                    diskCacheKey(cacheKey)
                    memoryCachePolicy(CachePolicy.ENABLED)
                    diskCachePolicy(CachePolicy.ENABLED)
                }
            }
            .build()
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(outerShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.5.dp, color = primaryColor, shape = outerShape)
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("media_item_${item.id}")
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isSelected) {
                        Modifier
                            .padding(4.dp)
                            .clip(SelectedInnerShape)
                    } else {
                        Modifier
                    }
                )
        )

        // Video badge (bottom-left)
        if (item.isVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 5.dp, end = 5.dp, bottom = if (resumeProgress != null && resumeProgress > 0.02f) 8.dp else 5.dp)
                    .clip(PillShape)
                    .background(PillBackground)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
                if (item.durationMs > 0L) {
                    Text(
                        text = formatDuration(item.durationMs),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            if (resumeProgress != null && resumeProgress > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x66000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(resumeProgress.coerceIn(0.02f, 1f))
                            .background(primaryColor)
                    )
                }
            }
        }

        // Tag count pill (bottom-right)
        if (item.tags.isNotEmpty()) {
            val dotColor = remember(item.tags.first().colorHex) {
                parseHexColor(item.tags.first().colorHex)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(PillShape)
                    .background(PillBackground)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Label,
                    contentDescription = "${item.tags.size} tags",
                    tint = dotColor,
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = item.tags.size.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        // Encrypted Private Vault badge (top-start)
        if (item.isVaultEncrypted) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(PillShape)
                    .background(PillBackground)
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Encrypted in Private Vault",
                    tint = primaryColor,
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        // Favorite heart (top-end)
        if (item.isFavorite && !selectionMode) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(PillBackground)
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = "Favorite",
                    tint = FavoriteTint,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        // Multi-select check indicator
        if (selectionMode) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x33000000))
                )
            }
            Icon(
                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) primaryColor else Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Color.White else Color(0x40000000))
            )
        }
    }
}
