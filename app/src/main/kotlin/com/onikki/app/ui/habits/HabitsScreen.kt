package com.onikki.app.ui.habits

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.db.entity.ALL_DAYS
import com.onikki.app.data.db.entity.Habit
import com.onikki.app.data.db.entity.WEEKDAYS
import com.onikki.app.data.repository.HabitRepository
import com.onikki.app.domain.habits.HabitDay
import com.onikki.app.domain.habits.HabitDayState
import com.onikki.app.domain.habits.HabitStats
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiCard
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiColorTokens
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.weekdayAbbrUz
import java.time.DayOfWeek

@Composable
fun HabitsRoute() {
    val app = LocalContext.current.applicationContext as OnIkkiApplication
    val habitRepository = remember { HabitRepository(app.database.habitDao(), app.database.habitLogDao()) }
    val metaStore = remember { com.onikki.app.data.local.HabitMetaStore(app) }
    val viewModel: HabitsViewModel = viewModel(factory = HabitsViewModel.factory(habitRepository, metaStore) { com.onikki.app.domain.notifications.ReminderScheduler(app).resync() })
    val state by viewModel.uiState.collectAsState()
    var openHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    val openStats = openHabitId?.let(state::find)

    // The open habit was deleted (from its own edit sheet) → fall back to the list.
    LaunchedEffect(openHabitId, openStats, state.isLoaded) {
        if (openHabitId != null && openStats == null && state.isLoaded) openHabitId = null
    }
    BackHandler(enabled = openHabitId != null) { openHabitId = null }

    if (openStats != null) {
        HabitDetailScreen(
            stats = openStats,
            today = state.today,
            onBack = { openHabitId = null },
            onEdit = { viewModel.openEdit(openStats.habit) },
            onSetTodayCount = { viewModel.setTodayCount(openStats, it) },
            onToggleDay = { day -> viewModel.toggleDay(openStats, day.date, day.state == HabitDayState.DONE) }
        )
    } else {
        HabitsScreen(
            state = state,
            onTapToday = viewModel::tapToday,
            onOpenHabit = { openHabitId = it.habit.id },
            onAddHabit = viewModel::openNewHabit
        )
    }

    state.sheet?.let { target ->
        HabitSheet(
            habit = target.habit,
            meta = target.habit?.let { state.meta(it.id) } ?: com.onikki.app.domain.habits.HabitMeta(),
            onDismiss = viewModel::dismissSheet,
            onSave = { name, icon, dailyTarget, activeDays, meta ->
                viewModel.saveHabit(target.habit, name, icon, dailyTarget, activeDays, meta)
            },
            onDelete = { target.habit?.let(viewModel::deleteHabit) }
        )
    }
}

@Composable
fun HabitsScreen(
    state: HabitsUiState,
    onTapToday: (HabitStats) -> Unit,
    onOpenHabit: (HabitStats) -> Unit,
    onAddHabit: () -> Unit
) {
    val colors = LocalOnIkkiColors.current
    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.habits.isNotEmpty()) item(key = "hero") { HabitsHero(state) }

            if (state.isLoaded && state.habits.isEmpty()) {
                item(key = "empty") { EmptyHabits(onAddHabit) }
            }

            // Grouped: to do (most important first), done, resting today.
            state.habits.groupBy { com.onikki.app.domain.habits.HabitOrder.groupOf(it) }.toSortedMap().forEach { (group, list) ->
                item(key = "g-${group.name}") {
                    Text(text = "${group.label} · ${list.size}".uppercase(), color = colors.text.muted(0.55f), style = OnIkkiType.kicker, modifier = Modifier.padding(top = 6.dp))
                }
                items(list, key = { it.habit.id }) { stats ->
                    HabitRow(stats = stats, meta = state.meta(stats.habit.id), onTapToday = { onTapToday(stats) }, onOpen = { onOpenHabit(stats) })
                }
            }
        }
        com.onikki.app.ui.components.AddFab(onClick = onAddHabit, modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp))
    }
}

/** Today in one card: a ring of done / due, the week's share and the best running streak. */
@Composable
private fun HabitsHero(state: HabitsUiState) {
    val colors = LocalOnIkkiColors.current
    val due = state.dueTodayCount
    val done = state.doneTodayCount
    Row(
        modifier = Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        com.onikki.app.ui.components.CircularProgressRing(
            progress = if (due == 0) 0f else done / due.toFloat(),
            trackColor = colors.neutral800,
            progressColor = colors.habitAccent,
            size = 62.dp,
            strokeWidth = 6.dp
        ) {
            Text(text = "$done/$due", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = when {
                    due == 0 -> "Bugun dam kuni"
                    done == due -> "🎉 Bugungi odatlar bajarildi"
                    else -> "Yana ${due - done} ta odat qoldi"
                },
                color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily
            )
            state.weekCompletionPercent?.let {
                Text(text = "Shu hafta: $it% bajarildi", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
            state.topStreak?.let { top ->
                Text(
                    text = "🔥 ${top.currentStreak} kun ketma-ket — ${top.habit.name}",
                    color = colors.habitAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyHabits(onAddHabit: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
        Text(text = "Hali odat qo'shilmagan", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
        Text(
            text = "Kichikdan boshlang: bitta odat, har kuni bir marta belgilang. Ketma-ket kunlar streak bo'lib yig'iladi.",
            color = colors.text.muted(0.55f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = "Birinchi odatni qo'shish", onClick = onAddHabit, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun HabitRow(stats: HabitStats, meta: com.onikki.app.domain.habits.HabitMeta, onTapToday: () -> Unit, onOpen: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val edge = when (meta.importance) { 3 -> colors.warmAccent; 2 -> colors.habitAccent; else -> colors.divider }
    OnIkkiCard(
        modifier = Modifier.fillMaxWidth().border(BorderStroke(1.dp, edge.copy(alpha = if (stats.isDoneToday) 0.25f else 0.7f)), RoundedCornerShape(16.dp)).clickable(onClick = onOpen),
        padding = PaddingValues(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 13.dp),
        gap = 9.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HabitIcon(stats.habit.icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stats.habit.name,
                    color = colors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        meta.stars,
                        meta.time?.let { "⏰ %02d:%02d %s".format(it.hour, it.minute, meta.level.icon) },
                        if (stats.isActiveToday) scheduleLabel(stats.habit) else "bugun dam · ${scheduleLabel(stats.habit)}"
                    ).joinToString(" · "),
                    color = colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stats.currentStreak.toString(),
                    color = if (stats.currentStreak > 0) colors.accent else colors.text.muted(0.4f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = OnIkkiFontFamily
                )
                Text(text = "kun", color = colors.text.muted(0.45f), fontSize = 10.sp, fontFamily = OnIkkiFontFamily)
            }
            TodayCheck(stats = stats, onClick = onTapToday, size = 44.dp)
        }
        WeekStrip(stats.last7Days)
    }
}

/** The quick "today" control: a check for one-shot habits, a count ring ("3/8") for counted ones. */
@Composable
fun TodayCheck(stats: HabitStats, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 38.dp) {
    val colors = LocalOnIkkiColors.current
    val done = stats.isDoneToday
    val partial = !done && stats.todayCount > 0
    Box(
        modifier = Modifier
            .size(size)
            .background(if (done) colors.accent else Color.Transparent, CircleShape)
            .border(
                BorderStroke(if (partial) 2.dp else 1.dp, if (done || partial) colors.accent else colors.divider),
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            done -> Text(text = "✓", color = colors.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            stats.target > 1 -> Text(
                text = "${stats.todayCount}/${stats.target}",
                color = if (partial) colors.accent else colors.text.muted(0.5f),
                fontSize = 10.sp,
                fontFamily = OnIkkiFontFamily
            )
            else -> Unit
        }
    }
}

@Composable
private fun WeekStrip(days: List<HabitDay>) {
    val colors = LocalOnIkkiColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
        days.forEach { day ->
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .dayCell(day.state, colors, RoundedCornerShape(50))
                )
                Text(
                    text = weekdayAbbrUz(day.date.dayOfWeek),
                    color = colors.text.muted(0.35f),
                    fontSize = 9.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

@Composable
fun HabitIcon(icon: String, boxSize: androidx.compose.ui.unit.Dp = 30.dp) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = Modifier.size(boxSize).background(colors.accent900, RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(text = icon, color = colors.accent300, fontSize = (boxSize.value * 0.47f).sp)
    }
}

/** Shared fill/outline per day state, used by the 7-day strip and the detail history grid. */
fun Modifier.dayCell(
    state: HabitDayState,
    colors: OnIkkiColorTokens,
    shape: androidx.compose.ui.graphics.Shape
): Modifier = when (state) {
    HabitDayState.DONE -> background(colors.accent, shape)
    HabitDayState.PARTIAL -> background(colors.accent700, shape)
    HabitDayState.MISSED -> background(colors.neutral700, shape)
    HabitDayState.PENDING -> border(BorderStroke(1.dp, colors.accent600), shape)
    HabitDayState.OFF -> border(BorderStroke(1.dp, colors.divider), shape)
    HabitDayState.NONE -> background(colors.neutral800.copy(alpha = 0.35f), shape)
}

fun scheduleLabel(habit: Habit): String {
    val days = when (habit.activeDays) {
        ALL_DAYS -> "har kuni"
        WEEKDAYS -> "ish kunlari"
        ALL_DAYS xor WEEKDAYS -> "dam olish kunlari"
        else -> DayOfWeek.entries.filter { habit.activeDays and (1 shl (it.value - 1)) != 0 }
            .joinToString(", ") { weekdayAbbrUz(it) }
    }
    return if (habit.dailyTarget > 1) "$days · ${habit.dailyTarget} marta" else days
}
