package com.termux.redux.ui

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

fun Modifier.scrollMotionBlur(
    scrollState: ScrollState,
    enabled: Boolean,
    maxBlurDp: Float = 8f,
    velocityThreshold: Float = 1400f,
): Modifier = composed {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || maxBlurDp <= 0f) {
        return@composed this
    }
    var lastValue by remember { mutableIntStateOf(scrollState.value) }
    var lastTimeNs by remember { mutableLongStateOf(0L) }
    var blurPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(scrollState.value, scrollState.isScrollInProgress) {
        val now = System.nanoTime()
        if (scrollState.isScrollInProgress && lastTimeNs != 0L) {
            val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceAtLeast(0.008f)
            val velocity = abs(scrollState.value - lastValue) / dt
            val ratio = ((velocity - velocityThreshold * 0.25f) / velocityThreshold).coerceIn(0f, 1f)
            blurPx = ratio * maxBlurDp
        } else {
            blurPx = 0f
        }
        lastValue = scrollState.value
        lastTimeNs = now
    }

    LaunchedEffect(scrollState.isScrollInProgress) {
        if (!scrollState.isScrollInProgress) blurPx = 0f
    }

    this.graphicsLayer {
        renderEffect = if (blurPx > 0.5f) {
            BlurEffect(0f, blurPx * density, TileMode.Clamp)
        } else {
            null
        }
    }
}
