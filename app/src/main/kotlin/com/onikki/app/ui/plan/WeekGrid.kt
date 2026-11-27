package com.onikki.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.onikki.app.domain.plan.RoutineBlock
import com.onikki.app.domain.plan.StudyPlan
import com.onikki.app.domain.plan.WeekEdit
import com.onikki.app.domain.plan.WeekGridMath
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.weekdayAbbrUz
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

private val HOUR = 56.dp
private val GUTTER = 34.dp

/**
 * The weekly plan as a timetable (days across, hours down).
 * Tap a block — edit; hold and drag — move it to another day / time (15 min steps);
 * drag the bar at its bottom — make it longer or shorter; tap an empty place — add a block there.
 */
@Composable
internal fun WeekGrid(
    plan: StudyPlan,
    onEdit: (RoutineBlock) -> Unit,
    onAdd: (DayOfWeek, LocalTime) -> Unit,
    onChange: (old: RoutineBlock, new: RoutineBlock) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOnIkkiColors.current
    val today = LocalDate.now().dayOfWeek
    val hours = WeekGridMath.hourRange(plan.blocks)
    val firstMin = hours.first * 60
    val density = LocalDensity.current
    val pxPerMin = with(density) { HOUR.toPx() } / 60f

    Column(modifier = modifier) {
        // Day names
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Box(modifier = Modifier.width(GUTTER))
            DayOfWeek.entries.forEach { d ->
                Text(
                    text = weekdayAbbrUz(d),
                    color = if (d == today) colors.accent else colors.text.muted(0.6f),
                    fontSize = 12.sp,
                    fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            val colW: Dp = (maxWidth - GUTTER) / 7
            val colPx = with(density) { colW.toPx() }
            val total = HOUR * (hours.last - hours.first)
            val addAt by rememberUpdatedState(onAdd)
            // Hour lines, today's column and taps on empty places.
            Box(
                modifier = Modifier.fillMaxWidth().height(total).pointerInput(firstMin, colPx, pxPerMin) {
                    detectTapGestures { o ->
                        val gutterPx = GUTTER.toPx()
                        if (o.x < gutterPx) return@detectTapGestures
                        val col = ((o.x - gutterPx) / colPx).toInt().coerceIn(0, 6)
                        val min = firstMin + (o.y / pxPerMin).toInt() / 30 * 30
                        addAt(DayOfWeek.entries[col], WeekGridMath.timeOf(min))
                    }
                }
            ) {
                Box(modifier = Modifier.offset(x = GUTTER + colW * (today.value - 1)).width(colW).height(total).background(colors.accent.copy(alpha = 0.05f)))
                for (h in hours.first until hours.last) {
                    val y = HOUR * (h - hours.first)
                    Box(modifier = Modifier.offset(x = GUTTER, y = y).fillMaxWidth().height(1.dp).background(colors.divider.copy(alpha = 0.6f)))
                    Text(text = "%02d".format(h % 24), color = colors.text.muted(0.45f), fontSize = 10.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.offset(x = 4.dp, y = y - 1.dp))
                }
                for (c in 1..6) Box(modifier = Modifier.offset(x = GUTTER + colW * c).width(1.dp).height(total).background(colors.divider.copy(alpha = 0.35f)))
                // Now
                if (LocalTime.now().hour in hours.first until hours.last) {
                    val y = with(density) { ((WeekGridMath.minuteOf(LocalTime.now()) - firstMin) * pxPerMin).toDp() }
                    Box(modifier = Modifier.offset(x = GUTTER + colW * (today.value - 1), y = y).width(colW).height(2.dp).background(colors.warmAccent))
                }
            }
            DayOfWeek.entries.forEach { d ->
                val dayBlocks = WeekEdit.blocksOf(plan, d)
                val lanes = WeekGridMath.lanes(dayBlocks)
                dayBlocks.forEach { b ->
                    val (lane, n) = lanes[b] ?: (0 to 1)
                    GridBlock(
                        b = b,
                        x = GUTTER + colW * (d.value - 1) + colW / n * lane,
                        width = colW / n,
                        colPx = colPx,
                        pxPerMin = pxPerMin,
                        firstMin = firstMin,
                        onEdit = onEdit,
                        onChange = onChange
                    )
                }
            }
        }
    }
}

@Composable
private fun GridBlock(
    b: RoutineBlock,
    x: Dp,
    width: Dp,
    colPx: Float,
    pxPerMin: Float,
    firstMin: Int,
    onEdit: (RoutineBlock) -> Unit,
    onChange: (RoutineBlock, RoutineBlock) -> Unit
) {
    val colors = LocalOnIkkiColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val tint = kindColor(b.kind)
    var drag by remember(b) { mutableStateOf(Offset.Zero) }
    var stretch by remember(b) { mutableStateOf(0f) }
    var dragging by remember(b) { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    val edit by rememberUpdatedState(onEdit)

    val startMin = WeekGridMath.startMin(b)
    val len = WeekGridMath.endMin(b) - startMin
    val y = with(density) { ((startMin - firstMin) * pxPerMin).toDp() }
    val h = with(density) { (len * pxPerMin + stretch).coerceAtLeast(WeekGridMath.STEP * pxPerMin).toDp() }
    // While dragging: where it will land.
    val previewMin = WeekGridMath.snap(startMin + (drag.y / pxPerMin).roundToInt())
    val previewDay = (b.day.value - 1 + (drag.x / colPx).roundToInt()).coerceIn(0, 6)
    val previewEnd = WeekGridMath.snap(startMin + len + (stretch / pxPerMin).roundToInt())

    Box(
        modifier = Modifier
            .offset(x = x, y = y)
            .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
            .zIndex(if (dragging || stretch != 0f) 10f else 1f)
            .size(width, h)
            .padding(1.dp)
            .then(if (dragging) Modifier.shadow(8.dp, RoundedCornerShape(6.dp)) else Modifier)
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = if (dragging) 0.95f else 0.82f))
            .border(BorderStroke(if (dragging) 2.dp else 0.dp, colors.text), RoundedCornerShape(6.dp))
            .pointerInput(b) { detectTapGestures(onTap = { edit(b) }) }
            .pointerInput(b, colPx, pxPerMin) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragging = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDragEnd = {
                        val moved = WeekGridMath.moved(b, DayOfWeek.entries[previewDayOf(b, drag.x, colPx)], startMin + (drag.y / pxPerMin).roundToInt())
                        dragging = false; drag = Offset.Zero
                        if (moved != b) change(b, moved)
                    },
                    onDragCancel = { dragging = false; drag = Offset.Zero },
                    onDrag = { c, amount -> c.consume(); drag += amount }
                )
            }
    ) {
        Column(modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)) {
            Text(
                text = if (dragging) "${weekdayAbbrUz(DayOfWeek.entries[previewDay])} ${hhmm(WeekGridMath.timeOf(previewMin))}" else hhmm(b.start),
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OnIkkiFontFamily,
                maxLines = 1
            )
            Text(
                text = b.title.substringAfter(':').trim().ifEmpty { b.title },
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontFamily = OnIkkiFontFamily,
                overflow = TextOverflow.Ellipsis,
                maxLines = ((len * pxPerMin / with(density) { 12.sp.toPx() }).toInt() - 1).coerceAtLeast(1)
            )
        }
        if (stretch != 0f) Text(
            text = "→ ${hhmm(WeekGridMath.timeOf(previewEnd))}",
            color = androidx.compose.ui.graphics.Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 3.dp, bottom = 8.dp)
        )
        // The handle at the bottom: drag to change the end time.
        Box(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(10.dp)
                .pointerInput(b, pxPerMin) {
                    detectDragGestures(
                        onDragEnd = {
                            val r = WeekGridMath.resized(b, startMin + len + (stretch / pxPerMin).roundToInt())
                            stretch = 0f
                            if (r != b) change(b, r)
                        },
                        onDragCancel = { stretch = 0f },
                        onDrag = { c, amount -> c.consume(); stretch += amount.y }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.width(16.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f)))
        }
    }
}

private fun previewDayOf(b: RoutineBlock, dx: Float, colPx: Float): Int = (b.day.value - 1 + (dx / colPx).roundToInt()).coerceIn(0, 6)
