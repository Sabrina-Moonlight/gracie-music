/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

@Composable
fun DraggableScrollbar(
    scrollState: LazyListState,
    modifier: Modifier = Modifier,
    thumbColor: Color = LocalContentColor.current.copy(alpha = 0.8f),
    thumbColorActive: Color = MaterialTheme.colorScheme.secondary,
    thumbHeight: Dp = 72.dp,
    thumbWidth: Dp = 8.dp,
    thumbCornerRadius: Dp = 4.dp,
    trackWidth: Dp = 24.dp,
    minItemCountForScroll: Int = 15,
    minScrollRangeForDrag: Int = 5,
    headerItems: Int = 0
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var lastScrollTime by remember { mutableLongStateOf(0L) }
    var smoothedY by remember { mutableFloatStateOf(0f) }
    var smoothedThumbY by remember { mutableFloatStateOf(0f) }
    var lastThumbPosition by remember { mutableFloatStateOf(0f) }
    val animatedThumbY = remember { Animatable(0f) }

    val isUserScrolling by remember(scrollState) {
        derivedStateOf { scrollState.isScrollInProgress }
    }

    val isScrollable by remember {
        derivedStateOf {
            val layoutInfo = scrollState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val visible = layoutInfo.visibleItemsInfo.size
            val contentCount = total - headerItems
            contentCount > minItemCountForScroll && contentCount > visible
        }
    }

    if (!isScrollable) return

    var lastTargetIndex by remember { mutableIntStateOf(-1) }

    BoxWithConstraints(
        modifier = modifier
            .width(trackWidth)
            .fillMaxHeight()
            .pointerInput(scrollState) {
                // Solo arrastres verticales: un deslizamiento hacia un lado (gesto "atrás" de
                // Android desde el borde) no debe mover la lista.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var sideways = false
                    val start = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
                        if (!sideways && abs(overSlop.y) > abs(overSlop.x)) {
                            change.consume()
                        } else {
                            sideways = true
                        }
                    } ?: return@awaitEachGesture

                    fun scrollTo(change: PointerInputChange) {
                        val currentTime = System.currentTimeMillis()
                        val viewportHeight = size.height.toFloat()
                        val constThumbHeight = with(density) { thumbHeight.toPx() }
                        val maxThumbY = viewportHeight - constThumbHeight
                    
                        val targetThumbY = (change.position.y - constThumbHeight / 2).coerceIn(0f, maxThumbY)
                    
                        val layoutInfo = scrollState.layoutInfo
                        val totalContentItems = layoutInfo.totalItemsCount - headerItems
                    
                        val thumbSmoothingFactor = 0.7f
                    
                        smoothedThumbY = smoothedThumbY * (1f - thumbSmoothingFactor) + targetThumbY * thumbSmoothingFactor
                    
                        if (currentTime - lastScrollTime < 40) return
                        lastScrollTime = currentTime

                        val visibleItems = layoutInfo.visibleItemsInfo
                        if (visibleItems.isEmpty()) return

                        val maxScrollIndex = max(1, totalContentItems - visibleItems.size)

                        if (maxScrollIndex > minScrollRangeForDrag) {
                            val touchProgress = (change.position.y / size.height).coerceIn(0f, 1f)
                        
                            val listSmoothingFactor = 0.8f
                        
                            smoothedY = smoothedY * (1f - listSmoothingFactor) + touchProgress * listSmoothingFactor
                        
                            val targetFractionalIndex = smoothedY * maxScrollIndex
                            val targetIndex = (headerItems + targetFractionalIndex.toInt())
                                .coerceIn(headerItems, layoutInfo.totalItemsCount - 1)

                            if (abs(targetIndex - lastTargetIndex) >= 1) {
                                lastTargetIndex = targetIndex
                                coroutineScope.launch {
                                    try {
                                        scrollState.animateScrollToItem(
                                            index = targetIndex,
                                            scrollOffset = 0
                                        )
                                    } catch (e: Exception) {
                                    }
                                }
                            }
                        }
                    }

                    isDragging = true
                    lastTargetIndex = -1
                    val constThumbHeight = with(density) { thumbHeight.toPx() }
                    smoothedThumbY = (start.position.y - constThumbHeight / 2)
                        .coerceIn(0f, size.height - constThumbHeight)
                    scrollTo(start)
                    drag(start.id) { change ->
                        change.consume()
                        scrollTo(change)
                    }
                    isDragging = false
                    lastScrollTime = 0L
                }
            }
    ) {
        val viewportHeight = with(density) { this@BoxWithConstraints.maxHeight.toPx() }
        val constThumbHeight = with(density) { thumbHeight.toPx() }

        val targetThumbY by remember {
            derivedStateOf {
                val layoutInfo = scrollState.layoutInfo
                val visibleItems = layoutInfo.visibleItemsInfo
                if (visibleItems.isEmpty()) return@derivedStateOf lastThumbPosition

                val totalContentItems = layoutInfo.totalItemsCount - headerItems
                val maxScrollIndex = max(1, totalContentItems - visibleItems.size)
                if (maxScrollIndex <= minScrollRangeForDrag) return@derivedStateOf lastThumbPosition

                val rawIndex = (scrollState.firstVisibleItemIndex - headerItems).coerceAtLeast(0)

                val scrollProgress = (rawIndex.toFloat() / maxScrollIndex).coerceIn(0f, 1f)

                val maxThumbY = viewportHeight - constThumbHeight
                val newPosition = (scrollProgress * maxThumbY).coerceIn(0f, maxThumbY)

                lastThumbPosition = newPosition
                newPosition
            }
        }

        LaunchedEffect(targetThumbY, isDragging, isUserScrolling, smoothedThumbY) {
            when {
                isDragging -> {
                    animatedThumbY.snapTo(smoothedThumbY)
                }
                else -> {
                    animatedThumbY.snapTo(targetThumbY)
                }
            }
        }

        Canvas(
            modifier = Modifier
                .width(thumbWidth)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
        ) {
            val color = if (isDragging) thumbColorActive else thumbColor
            val cornerRadiusPx = thumbCornerRadius.toPx()

            drawRoundRect(
                color = color,
                topLeft = Offset(0f, animatedThumbY.value),
                size = Size(this.size.width, constThumbHeight),
                cornerRadius = CornerRadius(cornerRadiusPx)
            )
        }
    }
}
