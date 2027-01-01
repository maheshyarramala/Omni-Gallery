package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Overlay draggable fast-scroller for large photo/video grids with a floating
 * date indicator bubble and edge gesture exclusion so dragging never triggers
 * Android swipe-back.
 */
@Composable
fun GalleryFastScroller(
    gridState: LazyGridState,
    totalItems: Int,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
    minItemsToShow: Int = 24
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val canScroll by remember(gridState) {
        derivedStateOf {
            gridState.canScrollForward || gridState.canScrollBackward
        }
    }
    val scrollFraction by remember(gridState, totalItems) {
        derivedStateOf {
            if (totalItems <= 1) 0f
            else {
                val visible = gridState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                val maxFirst = (totalItems - visible).coerceAtLeast(1)
                (gridState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
            }
        }
    }
    val isScrolling by remember(gridState) {
        derivedStateOf { gridState.isScrollInProgress }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(isScrolling, isDragging) {
        if (isScrolling || isDragging) {
            isVisible = true
        } else if (isVisible) {
            delay(1500L)
            isVisible = false
        }
    }

    val activeFraction = if (isDragging) dragFraction else scrollFraction
    val currentLabel by remember(activeFraction, totalItems, labelForIndex) {
        derivedStateOf {
            val targetIdx = fastScrollFractionToIndex(activeFraction, totalItems)
            labelForIndex(targetIdx)
        }
    }

    if (totalItems < minItemsToShow || (!canScroll && !isDragging)) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val thumbHeightDp = 52.dp
        val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
        val trackHeightPx = (constraints.maxHeight.toFloat() - thumbHeightPx).coerceAtLeast(1f)
        val thumbOffsetY = (activeFraction * trackHeightPx).roundToInt()

        AnimatedVisibility(
            visible = isVisible || isDragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(200.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(0, thumbOffsetY) }
                ) {
                    if (isDragging && currentLabel.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            shape = RoundedCornerShape(14.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier.testTag("fast_scroll_date_bubble")
                        ) {
                            Text(
                                text = currentLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }

                    // 48.dp touch target enclosing the slim visual thumb
                    Box(
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier
                            .width(48.dp)
                            .height(thumbHeightDp)
                            .systemGestureExclusion()
                            .testTag("fast_scroll_thumb")
                            .pointerInput(totalItems, trackHeightPx) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                        dragFraction = scrollFraction
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        val next = (dragFraction + dragAmount / trackHeightPx).coerceIn(0f, 1f)
                                        dragFraction = next
                                        val targetIdx = fastScrollFractionToIndex(next, totalItems)
                                        scope.launch {
                                            gridState.scrollToItem(targetIdx)
                                        }
                                    },
                                    onDragEnd = { isDragging = false },
                                    onDragCancel = { isDragging = false }
                                )
                            }
                            .padding(end = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (isDragging) 10.dp else 6.dp)
                                .height(thumbHeightDp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isDragging) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                )
                        )
                    }
                }
            }
        }
    }
}

internal fun fastScrollFractionToIndex(fraction: Float, totalItems: Int): Int {
    if (totalItems <= 1) return 0
    return (fraction.coerceIn(0f, 1f) * (totalItems - 1)).roundToInt().coerceIn(0, totalItems - 1)
}

internal fun formatFastScrollDateLabel(
    timestampMs: Long,
    nowMs: Long = System.currentTimeMillis()
): String {
    if (timestampMs <= 0L) return ""
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val itemCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -1)
    }

    return when {
        sameDay(itemCal, nowCal) -> "Today"
        sameDay(itemCal, yesterdayCal) -> "Yesterday"
        itemCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) ->
            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
        else ->
            SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(timestampMs))
    }
}

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
