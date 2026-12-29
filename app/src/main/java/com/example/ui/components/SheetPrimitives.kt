package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import kotlin.math.abs

/** Returns exactly 1 physical pixel in Dp for crisp Excel-like grid borders. */
@Composable
fun rememberHairlineDp(): Dp = with(LocalDensity.current) { 1f.toDp() }

/**
 * Draws subtle proportional scrollbar thumbs on the right (vertical) and bottom (horizontal)
 * viewport edges whenever content overflows in that axis. Must be placed BEFORE `.verticalScroll`
 * / `.horizontalScroll` (or on an outer wrapper) so `size` reflects the viewport bounds.
 */
fun Modifier.drawScrollIndicators(
    vScroll: ScrollState? = null,
    hScroll: ScrollState? = null,
    indicatorColor: Color? = null
): Modifier = composed {
    val thumbColor = indicatorColor ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    drawWithContent {
        drawContent()
        val thicknessPx = 3.dp.toPx()
        val marginPx = 2.dp.toPx()
        val hasV = vScroll != null && vScroll.maxValue > 0 && size.height > 12f
        val hasH = hScroll != null && hScroll.maxValue > 0 && size.width > 12f
        val cornerGap = if (hasV && hasH) thicknessPx + marginPx * 2f else marginPx * 2f

        if (hasV && vScroll != null) {
            val usableH = (size.height - cornerGap).coerceAtLeast(12f)
            val totalH = usableH + vScroll.maxValue.toFloat()
            val thumbH = ((usableH / totalH) * usableH).coerceIn(18.dp.toPx().coerceAtMost(usableH), usableH * 0.78f)
            val trackRange = (usableH - thumbH).coerceAtLeast(1f)
            val thumbY = marginPx + (vScroll.value.toFloat() / vScroll.maxValue.toFloat()) * trackRange
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(size.width - thicknessPx - marginPx, thumbY),
                size = Size(thicknessPx, thumbH),
                cornerRadius = CornerRadius(thicknessPx / 2f, thicknessPx / 2f)
            )
        }
        if (hasH && hScroll != null) {
            val usableW = (size.width - cornerGap).coerceAtLeast(12f)
            val totalW = usableW + hScroll.maxValue.toFloat()
            val thumbW = ((usableW / totalW) * usableW).coerceIn(22.dp.toPx().coerceAtMost(usableW), usableW * 0.78f)
            val trackRange = (usableW - thumbW).coerceAtLeast(1f)
            val thumbX = marginPx + (hScroll.value.toFloat() / hScroll.maxValue.toFloat()) * trackRange
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(thumbX, size.height - thicknessPx - marginPx),
                size = Size(thumbW, thicknessPx),
                cornerRadius = CornerRadius(thicknessPx / 2f, thicknessPx / 2f)
            )
        }
    }
}

/**
 * Universal 4-way scrollable container (up, down, left, right) that keeps children aligned to at
 * least the viewport width when bounded, automatically activates vertical and/or horizontal
 * scrolling whenever content overflows, and renders clean edge scroll thumbs so hidden content
 * is always discoverable.
 */
@Composable
fun UniversalScrollBox(
    modifier: Modifier = Modifier,
    minHeight: Dp = Dp.Unspecified,
    maxHeight: Dp = Dp.Unspecified,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    enableVertical: Boolean = true,
    enableHorizontal: Boolean = true,
    selectable: Boolean = false,
    showScrollBars: Boolean = true,
    vScrollState: ScrollState = rememberScrollState(),
    hScrollState: ScrollState = rememberScrollState(),
    content: @Composable BoxScope.() -> Unit
) {
    val heightModifier = if (minHeight != Dp.Unspecified || maxHeight != Dp.Unspecified) {
        Modifier.heightIn(min = minHeight, max = maxHeight)
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .then(heightModifier)
            .then(
                if (showScrollBars) {
                    Modifier.drawScrollIndicators(
                        vScroll = if (enableVertical) vScrollState else null,
                        hScroll = if (enableHorizontal) hScrollState else null
                    )
                } else {
                    Modifier
                }
            )
    ) {
        val outerMinWidth = if (enableHorizontal && constraints.hasBoundedWidth) maxWidth else Dp.Unspecified
        val scrollChain = Modifier
            .fillMaxWidth()
            .then(if (minHeight != Dp.Unspecified) Modifier.heightIn(min = minHeight) else Modifier)
            .then(if (enableVertical) Modifier.verticalScroll(vScrollState) else Modifier)
            .then(if (enableHorizontal) Modifier.horizontalScroll(hScrollState) else Modifier)

        Box(modifier = scrollChain) {
            val innerWidthMod = when {
                enableHorizontal && outerMinWidth != Dp.Unspecified -> Modifier.widthIn(min = outerMinWidth)
                !enableHorizontal -> Modifier.fillMaxWidth()
                else -> Modifier
            }
            Box(
                modifier = innerWidthMod.padding(contentPadding)
            ) {
                if (selectable) {
                    SelectionContainer {
                        Box(content = content)
                    }
                } else {
                    Box(content = content)
                }
            }
        }
    }
}

/**
 * Recessed, selectable, 4-way scrollable monospace box for live previews, script outputs,
 * data source samples, diagnostics, warnings, and formatted reports.
 */
@Composable
fun UniversalMonospaceBox(
    text: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = 36.dp,
    maxHeight: Dp = 180.dp,
    fontSize: TextUnit = 11.sp,
    lineHeight: TextUnit = 16.sp,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
    borderColor: Color? = LocalToolkitColors.current.gridBorder,
    cornerRadius: Dp = 8.dp,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    selectable: Boolean = true,
    softWrap: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        modifier = modifier.fillMaxWidth()
    ) {
        UniversalScrollBox(
            minHeight = minHeight,
            maxHeight = maxHeight,
            contentPadding = contentPadding,
            enableVertical = true,
            enableHorizontal = !softWrap,
            selectable = selectable,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = text,
                fontFamily = JetBrainsMonoFont,
                fontSize = fontSize,
                lineHeight = lineHeight,
                softWrap = softWrap,
                color = textColor
            )
        }
    }
}

/**
 * Compact 26dp-scaled toolbar button matching the web app screenshots.
 * Avoids Material 3 Button's 40dp/48dp enforced height and extra horizontal padding.
 */
@Composable
fun CompactActionButton(
    onClick: () -> Unit,
    bgColor: Color,
    borderColor: Color?,
    height: Dp,
    cornerRadius: Dp,
    horizontalPadding: Dp = 8.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Row(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderColor != null) Modifier.border(BorderStroke(1.dp, borderColor), shape)
                else Modifier
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        content = content
    )
}

/**
 * Placement-phase-only horizontal offset synced to a single header [ScrollState].
 *
 * Eliminates nested `Modifier.horizontalScroll(hScroll)` containers inside `LazyColumn` rows,
 * avoiding per-row fling detectors, measure passes, and recompositions during vertical flings
 * on Android 7.0 (3 GB RAM) devices while keeping tap coordinates 100% accurate.
 */
fun Modifier.syncedHorizontalOffset(scrollState: ScrollState): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(
        constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-scrollState.value, 0)
    }
}

/**
 * Two-finger pinch-to-zoom detector that ignores single-finger gestures completely so
 * vertical flings and horizontal scrolling run at full native speed with zero delay.
 */
fun Modifier.pinchToZoom(
    currentZoom: Float,
    minZoom: Float = 0.7f,
    maxZoom: Float = 1.6f,
    onZoomChange: (Float) -> Unit
): Modifier = composed {
    val latestZoom = rememberUpdatedState(currentZoom)
    val latestCallback = rememberUpdatedState(onZoomChange)

    Modifier.pointerInput(minZoom, maxZoom) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var activeZoom = latestZoom.value
            var pinched = false
            do {
                val event = awaitPointerEvent()
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount >= 2) {
                    val zoomFactor = event.calculateZoom()
                    if (abs(zoomFactor - 1f) > 0.005f) {
                        pinched = true
                        activeZoom = (activeZoom * zoomFactor).coerceIn(minZoom, maxZoom)
                        latestCallback.value(activeZoom)
                        event.changes.forEach { change ->
                            if (change.pressed) change.consume()
                        }
                    } else if (pinched) {
                        event.changes.forEach { change ->
                            if (change.pressed) change.consume()
                        }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

/**
 * Returns a monotonically latched bottom padding for sheet [LazyColumn]s so:
 * 1) Users can freely slide ALL rows up underneath the sticky header and back down anytime.
 * 2) When the keyboard opens, the bottom space never shrinks back when the keyboard closes —
 *    eliminating Viewport resize lag and preventing the sheet from snapping back down automatically.
 */
@Composable
fun rememberSheetBottomClearance(
    minFreeScroll: Dp = 320.dp,
    extraMarginAboveKeyboard: Dp = 88.dp
): Dp {
    val imeInsets = androidx.compose.foundation.layout.WindowInsets.ime
    val density = LocalDensity.current
    val extraPx = with(density) { extraMarginAboveKeyboard.roundToPx() }
    val minPx = with(density) { minFreeScroll.roundToPx() }
    val latchedPx = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(minPx) }

    androidx.compose.runtime.LaunchedEffect(imeInsets, density) {
        androidx.compose.runtime.snapshotFlow { imeInsets.getBottom(density) }
            .collect { imePx ->
                val needed = imePx + extraPx
                if (needed > latchedPx.intValue) {
                    latchedPx.intValue = needed
                }
            }
    }

    return with(density) { latchedPx.intValue.toDp() }
}

/**
 * Smoothly scrolls ONLY upward when editing a lower row so it sits cleanly above the keyboard.
 * Never scrolls back down when the keyboard closes or focus clears — the user stays in full control.
 */
@Composable
fun SheetKeyboardAutoScroller(
    listState: androidx.compose.foundation.lazy.LazyListState,
    activeRowIndex: Int?,
    rowBuffer: Dp = 28.dp
) {
    val imeInsets = androidx.compose.foundation.layout.WindowInsets.ime
    val density = LocalDensity.current
    val bufferPx = with(density) { rowBuffer.roundToPx() }
    val fallbackImePx = with(density) { 280.dp.roundToPx() }
    val maxSeenImePx = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(listState, activeRowIndex, imeInsets, density) {
        if (activeRowIndex == null || activeRowIndex < 0) return@LaunchedEffect

        var prevImePx = -1
        var isClosing = false
        androidx.compose.runtime.snapshotFlow { imeInsets.getBottom(density) }
            .collect { liveImePx ->
                if (liveImePx > maxSeenImePx.intValue) {
                    maxSeenImePx.intValue = liveImePx
                }
                // Once keyboard starts dismissing, stop auto-scrolling completely so the sheet stays put.
                if (prevImePx > 0 && liveImePx < prevImePx) {
                    isClosing = true
                } else if (liveImePx > prevImePx && prevImePx >= 0) {
                    isClosing = false
                }
                prevImePx = liveImePx
                if (isClosing) return@collect

                val effectiveImePx = when {
                    liveImePx > 0 -> liveImePx
                    maxSeenImePx.intValue > 0 -> maxSeenImePx.intValue
                    else -> fallbackImePx
                }
                val layoutInfo = listState.layoutInfo
                val viewportBottom = layoutInfo.viewportEndOffset
                if (viewportBottom <= 0) return@collect

                val safeBottom = (viewportBottom - effectiveImePx - bufferPx)
                    .coerceAtLeast(layoutInfo.viewportStartOffset + bufferPx)
                val targetItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeRowIndex }

                if (targetItem != null) {
                    val itemBottom = targetItem.offset + targetItem.size
                    val deltaUp = itemBottom - safeBottom
                    if (deltaUp > 6) {
                        listState.scrollBy(deltaUp.toFloat())
                    }
                } else if (liveImePx > 0) {
                    listState.animateScrollToItem(activeRowIndex)
                }
            }
    }
}



