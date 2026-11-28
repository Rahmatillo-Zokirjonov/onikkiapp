package com.onikki.app.ui.dailyplan

import com.onikki.app.data.db.entity.Goal
import com.onikki.app.ui.components.HeroCard
import com.onikki.app.ui.components.ModuleCard
import com.onikki.app.ui.components.AppModule
import com.onikki.app.data.db.entity.PlannedExpense
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.onikki.app.ui.components.dragSwap
import androidx.compose.ui.draw.clip
import com.onikki.app.ui.components.AddFab
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.db.entity.Task
import com.onikki.app.data.local.CityLocation
import com.onikki.app.data.local.LocationStore
import com.onikki.app.data.local.UZBEKISTAN_CITIES
import com.onikki.app.domain.prayer.PrayerTimeCalculator
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiCard
import com.onikki.app.ui.components.TaskRowCard
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiShapes
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.formatRelativeDateUz
import com.onikki.app.ui.util.formatSom
import com.onikki.app.ui.util.monthNameUz
import com.onikki.app.ui.util.weekdayAbbrUz
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

@Composable
fun DailyPlanRoute() {
    val app = LocalContext.current.applicationContext as OnIkkiApplication
    val locationStore = remember { LocationStore(app) }
    val city by locationStore.city.collectAsState(initial = UZBEKISTAN_CITIES.first())
    val viewModel: DailyPlanViewModel = viewModel(factory = DailyPlanViewModel.factory(app.database, app.getSharedPreferences("task_order", android.content.Context.MODE_PRIVATE)))
    val state by viewModel.uiState.collectAsState()
    val quick by com.onikki.app.ui.navigation.QuickAddLink.requested.collectAsState()
    LaunchedEffect(quick) { if (com.onikki.app.ui.navigation.QuickAddLink.consume(com.onikki.app.ui.navigation.QuickAddLink.Kind.TASK)) viewModel.openNewTask() }
    val orders by viewModel.order.collectAsState()
    val order = remember(orders, state.selectedDate) { viewModel.orderOf(state.selectedDate) }
    DailyPlanScreen(
        state = state,
        city = city,
        onSelectDate = viewModel::selectDate,
        onShiftWeek = viewModel::shiftWeek,
        onGoToToday = viewModel::goToToday,
        onToggleTask = viewModel::toggleTask,
        onNewTask = viewModel::openNewTask,
        onOpenTask = viewModel::openTask,
        onMoveOverdue = viewModel::moveOverdueToToday,
        onCompleteMoney = viewModel::completeMoney,
        onAddForGoal = viewModel::openNewTaskForGoal,
        onQuickAdd = { title -> viewModel.saveTask(null, title, state.selectedDate, null, com.onikki.app.data.db.entity.TaskCategory.SHAXSIY) },
        order = order,
        onSwap = viewModel::swapTasks
    )

    state.sheet?.let { target ->
        TaskSheet(
            task = target.task,
            defaultDate = state.selectedDate,
            onDismiss = viewModel::dismissSheet,
            onSave = { title, date, time, category, goalId -> viewModel.saveTask(target.task, title, date, time, category, goalId) },
            onDelete = { target.task?.let(viewModel::deleteTask) },
            goals = state.goals,
            presetGoalId = target.presetGoalId
        )
    }
}

@Composable
fun DailyPlanScreen(
    state: DailyPlanUiState,
    city: CityLocation,
    onSelectDate: (LocalDate) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onGoToToday: () -> Unit,
    onToggleTask: (Task) -> Unit,
    onNewTask: () -> Unit,
    onOpenTask: (Task) -> Unit,
    onMoveOverdue: () -> Unit,
    onCompleteMoney: (PlannedExpense) -> Unit = {},
    onAddForGoal: (Long) -> Unit = {},
    onQuickAdd: (String) -> Unit = {},
    order: List<Long> = emptyList(),
    onSwap: (Task, Task, List<Long>) -> Unit = { _, _, _ -> }
) {
    val isToday = state.selectedDate == state.today
    val colors = LocalOnIkkiColors.current
    val prayerTimes = remember(state.selectedDate, city) {
        PrayerTimeCalculator.calculate(state.selectedDate, city.latitude, city.longitude, city.utcOffsetHours)
    }
    // To do first (by time, untimed last), done at the bottom.
    // By time; the same time / untimed ones in the order the user dragged them into.
    val rank = order.withIndex().associate { (i, id) -> id to i }
    val pending = remember(state.tasks, order) {
        state.tasks.filter { !it.isCompleted }.sortedWith(compareBy<Task, LocalTime?>(nullsLast()) { it.time }.thenBy { rank[it.id] ?: Int.MAX_VALUE }.thenBy { it.id })
    }
    val done = remember(state.tasks) { state.tasks.filter { it.isCompleted }.sortedWith(compareBy(nullsLast()) { it.time }) }
    var showDone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val swapState = com.onikki.app.ui.components.rememberDragSwapState(listState)
    swapState.canDrop = { k -> pending.any { "t-${it.id}" == k } }
    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
        androidx.compose.foundation.lazy.LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "week") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekStrip(
                        selectedDate = state.selectedDate,
                        today = state.today,
                        weekLoad = state.weekLoad,
                        onSelectDate = onSelectDate,
                        onShiftWeek = onShiftWeek,
                        onGoToToday = onGoToToday
                    )
                }
            }
            item(key = "summary") { DaySummary(state, isToday, prayerTimes) }
            item(key = "quick") { QuickAddField(onQuickAdd) }
            if (isToday && state.overdue.isNotEmpty()) item(key = "overdue") {
                OverdueCard(overdue = state.overdue, onMoveToToday = onMoveOverdue, onOpenTask = onOpenTask)
            }
            if (state.money.isNotEmpty()) item(key = "money") {
                MoneyPlanCard(items = state.money, today = state.today, onComplete = onCompleteMoney)
            }
            if (isToday) {
                // Goals with nothing scheduled today: the plan should move every active goal a little.
                val covered = state.tasks.mapNotNull { it.goalId }.toSet()
                val idle = state.goals.filter { it.id !in covered }
                if (idle.isNotEmpty()) item(key = "goals") { GoalsNudgeCard(idle, onAdd = onAddForGoal) }
            }
            if (state.tasks.isEmpty()) item(key = "empty") {
                Text(
                    text = if (state.selectedDate.isBefore(state.today)) "Bu kunda vazifa bo'lmagan" else "Bu kun uchun vazifa yo'q — yuqoridagi qatorga yozing yoki ＋ ni bosing",
                    color = colors.text.muted(0.5f),
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            if (pending.isNotEmpty()) item(key = "h-pending") {
                Column {
                    SectionHeader("Qilinadi", pending.size)
                    if (pending.size > 1) Text(text = "Bosib turib suring — joylari almashadi", color = colors.text.muted(0.4f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                }
            }
            pending.forEach { task ->
                item(key = "t-${task.id}") {
                    Box(
                        modifier = Modifier.dragSwap(swapState, "t-${task.id}", enabled = pending.size > 1) { a, b ->
                            val x = pending.firstOrNull { "t-${it.id}" == a }
                            val y = pending.firstOrNull { "t-${it.id}" == b }
                            if (x != null && y != null) onSwap(x, y, pending.map { it.id })
                        }
                    ) { TaskLine(task, state, onToggleTask, onOpenTask) }
                }
            }
            if (done.isNotEmpty()) item(key = "h-done") {
                Row(modifier = Modifier.fillMaxWidth().clickable { showDone = !showDone }, verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader("Bajarildi", done.size, Modifier.weight(1f))
                    Text(text = if (showDone) "yashirish ▲" else "ko'rsatish ▼", color = colors.text.muted(0.45f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                }
            }
            if (showDone) done.forEach { task ->
                item(key = "t-${task.id}") { TaskLine(task, state, onToggleTask, onOpenTask) }
            }
        }
        AddFab(onClick = onNewTask, modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp))
    }
}

@Composable
private fun SectionHeader(label: String, count: Int, modifier: Modifier = Modifier) {
    val colors = LocalOnIkkiColors.current
    Text(text = "${label.uppercase()} · $count", color = colors.text.muted(0.5f), style = OnIkkiType.kicker, modifier = modifier.padding(top = 6.dp))
}

@Composable
private fun TaskLine(task: Task, state: DailyPlanUiState, onToggle: (Task) -> Unit, onOpen: (Task) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (task.time != null) TimeLabel(task.time)
        TaskRowCard(
            task = task,
            onToggle = { onToggle(task) },
            onClick = { onOpen(task) },
            showTime = false,
            modifier = Modifier.weight(1f),
            goalLabel = task.goalId?.let(state.goalLabels::get)
        )
    }
}

/** The day at a glance: a ring of done / all, and the next prayer in one line. */
@Composable
private fun DaySummary(state: DailyPlanUiState, isToday: Boolean, prayerTimes: PrayerTimeCalculator.PrayerTimes) {
    val colors = LocalOnIkkiColors.current
    val total = state.totalCount
    val doneCount = state.completedCount
    Row(
        modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(colors.surface).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        com.onikki.app.ui.components.CircularProgressRing(
            progress = if (total == 0) 0f else doneCount / total.toFloat(),
            trackColor = colors.neutral800,
            progressColor = colors.planAccent,
            size = 58.dp,
            strokeWidth = 6.dp
        ) {
            Text(text = if (total == 0) "–" else "${doneCount * 100 / total}%", color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = when {
                    total == 0 -> if (isToday) "Bugun vazifa yo'q" else "Vazifa yo'q"
                    doneCount == total -> "🎉 Hammasi bajarildi"
                    else -> "${total - doneCount} ta vazifa qoldi"
                },
                color = colors.text, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontFamily = OnIkkiFontFamily
            )
            Text(text = "$doneCount / $total bajarildi" + if (isToday && state.overdue.isNotEmpty()) " · ${state.overdue.size} ta kechikkan" else "", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            if (isToday) NextPrayerLine(prayerTimes)
        }
    }
}

@Composable
private fun NextPrayerLine(prayerTimes: PrayerTimeCalculator.PrayerTimes) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = LocalTime.now() } }
    val next = prayerTimes.asOrderedList().firstOrNull { it.second.isAfter(now) } ?: return
    val mins = java.time.Duration.between(now, next.second).toMinutes()
    Text(
        text = "🕌 ${next.first} %02d:%02d · ".format(next.second.hour, next.second.minute) + if (mins >= 60) "${mins / 60} soat ${mins % 60} daq qoldi" else "$mins daq qoldi",
        color = LocalOnIkkiColors.current.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily
    )
}

/** Type and press ✓ — the task is added to the shown day (time and details can be set later). */
@Composable
private fun QuickAddField(onAdd: (String) -> Unit) {
    val colors = LocalOnIkkiColors.current
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val submit = { if (text.isNotBlank()) { onAdd(text.trim()); text = "" } }
    Row(
        modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, colors.cardBorder), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = text,
            onValueChange = { text = it.take(200) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            decorationBox = { inner ->
                if (text.isEmpty()) Text(text = "＋ Tez qo'shish: vazifani yozing…", color = colors.text.muted(0.4f), fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                inner()
            }
        )
        if (text.isNotBlank()) Text(
            text = "✓",
            color = colors.onAccent,
            fontSize = 16.sp,
            modifier = Modifier.clip(CircleShape).background(colors.accent).clickable { submit() }.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun OverdueCard(overdue: List<Task>, onMoveToToday: () -> Unit, onOpenTask: (Task) -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiCard(modifier = Modifier.fillMaxWidth(), gap = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "O'tgan kunlardan", color = colors.accent, style = OnIkkiType.kicker)
                Text(
                    text = "${overdue.size} ta bajarilmagan vazifa",
                    color = colors.text,
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            OnIkkiButton(
                text = "Bugunga ko'chirish",
                onClick = onMoveToToday,
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
            )
        }
        overdue.take(OVERDUE_PREVIEW).forEach { task ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpenTask(task) },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = task.title,
                    color = colors.text.muted(0.75f),
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatRelativeDateUz(task.date),
                    color = colors.text.muted(0.45f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
        }
        if (overdue.size > OVERDUE_PREVIEW) {
            Text(
                text = "va yana ${overdue.size - OVERDUE_PREVIEW} ta",
                color = colors.text.muted(0.45f),
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
    }
}

private const val OVERDUE_PREVIEW = 3

@Composable
private fun TimeLabel(time: LocalTime?) {
    val colors = LocalOnIkkiColors.current
    Text(
        text = time?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "",
        color = colors.text.muted(0.45f),
        fontSize = 11.sp,
        fontFamily = OnIkkiFontFamily,
        textAlign = androidx.compose.ui.text.style.TextAlign.End,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.width(46.dp).padding(end = 8.dp)
    )
}

@Composable
private fun WeekStrip(
    selectedDate: LocalDate,
    today: LocalDate,
    weekLoad: Map<LocalDate, DayLoad>,
    onSelectDate: (LocalDate) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onGoToToday: () -> Unit
) {
    val colors = LocalOnIkkiColors.current
    val monday = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val days = (0..6).map { monday.plusDays(it.toLong()) }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "${monthNameUz(selectedDate.monthValue).replaceFirstChar { it.uppercase() }} ${selectedDate.year}",
            color = colors.text,
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.weight(1f)
        )
        if (selectedDate != today) {
            Text(
                text = "Bugun",
                color = colors.accent,
                fontSize = 12.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.clickable(onClick = onGoToToday).padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        WeekArrow(label = "‹", onClick = { onShiftWeek(-1) })
        WeekArrow(label = "›", onClick = { onShiftWeek(1) })
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        days.forEach { day ->
            val isSelected = day == selectedDate
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelectDate(day) }
                    .background(
                        if (isSelected) colors.accent800 else androidx.compose.ui.graphics.Color.Transparent,
                        OnIkkiShapes.medium
                    )
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = weekdayAbbrUz(day.dayOfWeek),
                    color = if (isSelected) colors.accent100 else colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
                Text(
                    text = day.dayOfMonth.toString(),
                    color = when {
                        isSelected -> colors.accent100
                        day == today -> colors.accent
                        else -> colors.text
                    },
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.padding(top = 2.dp)
                )
                LoadDot(load = weekLoad[day], selected = isSelected)
            }
        }
    }
}

@Composable
private fun WeekArrow(label: String, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = Modifier.size(32.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = colors.text.muted(0.7f), fontSize = 20.sp, fontFamily = OnIkkiFontFamily)
    }
}

/** Small dot under a day: accent while tasks are pending, faint once everything is done. */
@Composable
private fun LoadDot(load: DayLoad?, selected: Boolean) {
    val colors = LocalOnIkkiColors.current
    val color = when {
        load == null || load.total == 0 -> androidx.compose.ui.graphics.Color.Transparent
        load.done < load.total -> if (selected) colors.accent100 else colors.accent
        else -> colors.text.muted(0.3f)
    }
    Box(modifier = Modifier.padding(top = 4.dp).size(5.dp).background(color, CircleShape))
}

/** Planned payments/incomes from Moliya that fall on this day — "To'landi"/"Olindi" records them. */
@Composable
private fun MoneyPlanCard(items: List<PlannedExpense>, today: LocalDate, onComplete: (PlannedExpense) -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiCard(modifier = Modifier.fillMaxWidth(), borderColor = colors.warmBorder, gap = 9.dp) {
        Text(text = "PUL REJALARI", color = colors.warmAccent, style = OnIkkiType.kicker)
        items.forEach { item ->
            val overdueDays = java.time.temporal.ChronoUnit.DAYS.between(item.dueDate, today)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = item.title, color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 1)
                    Text(
                        text = (if (item.isIncome) "+ " else "− ") + formatSom(item.amount) + " so'm" +
                            if (overdueDays > 0) " · $overdueDays kun kechikdi" else "",
                        color = if (overdueDays > 0) colors.warmAccent else colors.text.muted(0.55f),
                        fontSize = 12.sp,
                        fontFamily = OnIkkiFontFamily
                    )
                }
                OnIkkiButton(
                    text = item.doneLabel,
                    onClick = { onComplete(item) },
                    variant = OnIkkiButtonVariant.SECONDARY,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/** "🎯 IELTS 7.0 — bugun vazifa yo'q · + Qo'shish" for each active goal without a task today. */
@Composable
private fun GoalsNudgeCard(goals: List<Goal>, onAdd: (Long) -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiCard(modifier = Modifier.fillMaxWidth(), gap = 8.dp) {
        Text(text = "MAQSADLAR · BUGUN VAZIFA YO'Q", color = colors.accent, style = OnIkkiType.kicker)
        goals.take(3).forEach { goal ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = goal.icon, fontSize = 18.sp)
                Text(
                    text = goal.title,
                    color = colors.text,
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "+ Qo'shish",
                    color = colors.accent,
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clickable { onAdd(goal.id) }.padding(4.dp)
                )
            }
        }
    }
}
