package com.onikki.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.onikki.app.ui.theme.LocalOnIkkiColors

/**
 * Hold a row, lift it and drop it on another — the two change places (like dragging on a laptop).
 * The lifted row follows the finger; the row it would land on is outlined; near the edges the list scrolls.
 */
class DragSwapState(val listState: LazyListState) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    var target by mutableStateOf<Any?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    /** Which rows a lifted row may be dropped on. */
    var canDrop: (Any) -> Boolean = { true }

    fun start(key: Any) {
        dragging = key
        target = null
        offset = 0f
    }

    fun drag(dy: Float) {
        offset += dy
        val info = listState.layoutInfo
        val me = info.visibleItemsInfo.firstOrNull { it.key == dragging } ?: return
        val top = me.offset + offset
        val bottom = top + me.size
        // Close to the top / bottom: scroll, and keep the row under the finger.
        val step = when {
            top < info.viewportStartOffset + EDGE -> -SCROLL
            bottom > info.viewportEndOffset - EDGE -> SCROLL
            else -> 0f
        }
        if (step != 0f) offset += listState.dispatchRawDelta(step)
        val center = me.offset + offset + me.size / 2f
        target = info.visibleItemsInfo.firstOrNull {
            it.key != dragging && canDrop(it.key) && center >= it.offset && center < it.offset + it.size
        }?.key
    }

    /** The pair to swap (lifted, dropped on), or null if dropped on nothing. */
    fun end(): Pair<Any, Any>? {
        val result = dragging?.let { d -> target?.let { d to it } }
        dragging = null
        target = null
        offset = 0f
        return result
    }

    private companion object {
        const val EDGE = 120f
        const val SCROLL = 18f
    }
}

@Composable
fun rememberDragSwapState(listState: LazyListState): DragSwapState = remember(listState) { DragSwapState(listState) }

/** Makes a lazy-list row liftable ([key] = the row's key in the list). */
@Composable
fun Modifier.dragSwap(state: DragSwapState, key: Any, enabled: Boolean = true, onSwap: (Any, Any) -> Unit): Modifier {
    if (!enabled) return this
    val haptic = LocalHapticFeedback.current
    val swap by rememberUpdatedState(onSwap)
    val colors = LocalOnIkkiColors.current
    val lifted = state.dragging == key
    return this
        .zIndex(if (lifted) 10f else 0f)
        .graphicsLayer {
            if (state.dragging == key) {
                translationY = state.offset
                scaleX = 1.03f
                scaleY = 1.03f
                shadowElevation = 18f
            }
        }
        .then(if (state.target == key) Modifier.border(2.dp, colors.accent, RoundedCornerShape(16.dp)) else Modifier)
        .pointerInput(key) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.start(key)
                },
                onDrag = { change, amount ->
                    change.consume()
                    state.drag(amount.y)
                },
                onDragEnd = { state.end()?.let { (a, b) -> swap(a, b) } },
                onDragCancel = { state.end() }
            )
        }
}
