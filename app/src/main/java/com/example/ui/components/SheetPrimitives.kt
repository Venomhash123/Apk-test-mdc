package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Returns exactly 1 physical pixel in Dp for crisp Excel-like grid borders. */
@Composable
fun rememberHairlineDp(): Dp = with(LocalDensity.current) { 1f.toDp() }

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
