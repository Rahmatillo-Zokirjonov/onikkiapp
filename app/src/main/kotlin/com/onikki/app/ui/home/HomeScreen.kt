package com.onikki.app.ui.home

import androidx.compose.ui.unit.em
import com.onikki.app.ui.components.ModuleTile
import com.onikki.app.ui.components.ModuleIcon
import com.onikki.app.ui.components.ModuleCard
import com.onikki.app.ui.components.HeroCard
import com.onikki.app.ui.components.AppModule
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.db.entity.DailyReview
import com.onikki.app.data.db.entity.PlannedExpense
import com.onikki.app.data.db.entity.Task
import com.onikki.app.data.local.LocationStore
import com.onikki.app.data.local.ProfileStore
import com.onikki.app.data.repository.HabitRepository
import com.onikki.app.domain.habits.HabitStats
import com.onikki.app.ui.components.CircularProgressRing
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.goals.GoalDeepLink
import com.onikki.app.ui.timetable.TimetableDeepLink
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiCard
import com.onikki.app.ui.components.OnIkkiRowCard
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.components.OnIkkiTab
import com.onikki.app.ui.components.SheetActions
import com.onikki.app.ui.components.TaskRowCard
import com.onikki.app.ui.finance.FilledSparkline
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.formatFullDateUz
import com.onikki.app.ui.util.formatHmsCountdown
import com.onikki.app.ui.util.formatSom
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime

private const val HOME_TASK_LIMIT = 5

@Composable
fun HomeRoute(
    onNavigateToDayReview: () -> Unit = {},
    onNavigateToAssistant: () -> Unit = {},
    onNavigateToLearn: () -> Unit = {},
    onNavigateToWordChain: () -> Unit = {},
    onNavigateToTodayPlan: () -> Unit = {},
    onNavigateToReminders: () -> Unit = {},
    onNavigateToPlan: () -> Unit = {},
    onNavigateToTab: (OnIkkiTab) -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as OnIkkiApplication
    val db = app.database
    val habitRepository = remember { HabitRepository(db.habitDao(), db.habitLogDao()) }
    val locationStore = remember { LocationStore(app) }
    val profileStore = remember { ProfileStore(app) }
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(db, habitRepository, locationStore, profileStore))
    val state by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var editingName by rememberSaveable { mutableStateOf(false) }

    HomeScreen(
        state = state,
        onToggleTask = viewModel::toggleTask,
        onTapHabit = viewModel::tapHabit,
        onCompleteMoney = viewModel::completeMoney,
        onOpenDayReview = onNavigateToDayReview,
        onOpenAssistant = onNavigateToAssistant,
        onOpenLearn = onNavigateToLearn,
        onOpenWordChain = onNavigateToWordChain,
        onOpenTodayPlan = onNavigateToTodayPlan,
        onOpenReminders = onNavigateToReminders,
        onOpenGoal = { id ->
            GoalDeepLink.request(id)
            onNavigateToPlan()
        },
        onOpenTab = onNavigateToTab,
        onOpenPlan = onNavigateToPlan,
        onEditName = { editingName = true }
    )
    if (editingName) {
        NameSheet(
            current = state.name,
            onDismiss = { editingName = false },
            onSave = { name ->
                scope.launch { profileStore.setName(name) }
                editingName = false
            }
        )
    }
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleTask: (Task) -> Unit,
    onTapHabit: (HabitStats) -> Unit,
    onCompleteMoney: (PlannedExpense) -> Unit,
    onOpenDayReview: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenLearn: () -> Unit,
    onOpenWordChain: () -> Unit = {},
    onOpenTodayPlan: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenGoal: (Long) -> Unit,
    onOpenTab: (OnIkkiTab) -> Unit,
    onOpenPlan: () -> Unit = {},
    onEditName: () -> Unit
) {
    val colors = LocalOnIkkiColors.current
    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 150.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GreetingHeader(name = state.name, now = state.now, onEditName = onEditName)
        // "Bugungi reja": the plan's blocks and the tasks together.
        val planVm: com.onikki.app.ui.plan.TodayPlanViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
        val plan by planVm.state.collectAsState()
        val countable = if (plan.isToday) plan.items.filter { !it.free } else emptyList()
        val planDone = countable.count { plan.marks[it.key] == com.onikki.app.domain.plan.Mark.DONE || (it.habitId != null && it.done) }
        TodayHero(done = planDone + state.completedCount, total = countable.size + state.totalCount, onClick = onOpenTodayPlan)
        PrayerLine(state)
        HomeSection("Reja", trailing = "Barchasi", onTrailing = onOpenTodayPlan) {
            // The day from the plan, page by page (with "🔥 Shoshilinch va muhim" above it).
            com.onikki.app.ui.plan.HomeDayCard(onOpenFull = onOpenTodayPlan, overdueTasks = state.overdueCount)
        }
        if (state.tasks.isNotEmpty()) TodayPlanSection(state, onToggleTask = onToggleTask, onOpenPlan = onOpenPlan)
        AttentionCard(
            overdueCount = state.overdueCount,
            moneyDue = state.moneyDue,
            today = state.now.toLocalDate(),
            onOpenPlan = { onOpenPlan() },
            onCompleteMoney = onCompleteMoney
        )
        HomeSection("Odatlar") { HabitTrio(state, onHabits = { onOpenPlan() }, onSteps = { onOpenPlan() }) }
        QuickCards(state, onMoney = { onOpenTab(OnIkkiTab.MONEY) }, onWords = onOpenLearn)
        ChainRow(onClick = onOpenWordChain)
        state.timetable?.let { TimetableNowCard(it, onClick = { TimetableDeepLink.request(); onOpenPlan() }) }
        if (state.homework.isNotEmpty()) {
            HomeworkHomeCard(state.homework, state.now, onClick = { TimetableDeepLink.request(TimetableDeepLink.Target.HOMEWORK); onOpenPlan() })
        }
        AssistantEntryRow(onClick = onOpenAssistant)
        DayReviewEntryRow(review = state.review, now = state.now, onClick = onOpenDayReview)
    }
    // Reminders sit just above the ＋ (both under the right thumb).
    com.onikki.app.ui.reminders.FloatingRemindersButton(
        onClick = onOpenReminders,
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(end = 23.dp, bottom = 86.dp)
    )
    }
}

// ---------------------------------------------------------------- Salomlashuv

private fun greetingFor(time: LocalTime): String = when (time.hour) {
    in 4..10 -> "Xayrli tong"
    in 11..16 -> "Xayrli kun"
    in 17..22 -> "Xayrli kech"
    else -> "Assalomu alaykum"
}

@Composable
private fun GreetingHeader(name: String, now: LocalDateTime, onEditName: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (name.isBlank()) formatFullDateUz(now.toLocalDate()) else "Assalomu alaykum,",
                color = colors.text.muted(0.6f),
                fontSize = 13.sp,
                fontFamily = OnIkkiFontFamily
            )
            Text(
                text = name.ifBlank { greetingFor(now.toLocalTime()) },
                color = colors.text,
                style = OnIkkiType.greetingName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(colors.surface, CircleShape)
                .border(BorderStroke(1.dp, colors.cardBorder), CircleShape)
                .clickable(onClick = onEditName),
            contentAlignment = Alignment.Center
        ) {
            // The initial (tap to set the name) — no "+" up here: adding is the ＋ under the thumb.
            val initial = name.firstOrNull()?.uppercase()
            if (initial != null) Text(text = initial, color = colors.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            else com.onikki.app.ui.components.LineIcon(com.onikki.app.ui.components.Glyph.USER, colors.accent, size = 20.dp)
        }
    }
}

@Composable
fun NameSheet(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    OnIkkiSheet(title = "Sizga qanday murojaat qilaylik?", onDismiss = onDismiss) {
        OutlinedTextField(
            value = name,
            onValueChange = { if (it.length <= 30) name = it },
            label = { Text("Ismingiz") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        SheetActions(onSave = { onSave(name) }, onDelete = null)
    }
}

// ---------------------------------------------------------------- Namoz

/** The "Tun" hero: next prayer with a live countdown and all five of today's times. */
@Composable
private fun NextPrayerCard(state: HomeUiState) {
    val colors = LocalOnIkkiColors.current
    HeroCard(gap = 12.dp) {
        Text(text = "Keyingi namoz · ${state.nextPrayerName}", color = colors.accent, style = OnIkkiType.kicker)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formatHmsCountdown(state.secondsUntilNextPrayer.coerceAtLeast(0)),
                color = colors.text,
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.02).em,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "%02d:%02d".format(state.nextPrayerTime.hour, state.nextPrayerTime.minute),
                color = colors.accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        if (state.prayers.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                state.prayers.forEach { (name, time) ->
                    val isNext = name == state.nextPrayerName && time == state.nextPrayerTime
                    val passed = !isNext && time.isBefore(state.now.toLocalTime())
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(if (passed) 0.45f else 1f)) {
                        Text(
                            text = name,
                            color = if (isNext) colors.accent else colors.text.muted(0.55f),
                            fontSize = 11.sp,
                            fontFamily = OnIkkiFontFamily
                        )
                        Text(
                            text = "%02d:%02d".format(time.hour, time.minute),
                            color = if (isNext) colors.accent else colors.text,
                            fontSize = 14.sp,
                            fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Normal,
                            fontFamily = OnIkkiFontFamily
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Bo'lim plitkalari

/** The "Rangli" tiles: plan (blue) and habits (green) side by side, money (gold) full width. */
@Composable
private fun ModuleTiles(state: HomeUiState, onOpenTab: (OnIkkiTab) -> Unit, onOpenPlan: () -> Unit = {}) {
    val colors = LocalOnIkkiColors.current
    val dueHabits = state.habits.count { it.isActiveToday }
    val doneHabits = state.habits.count { it.isActiveToday && it.isDoneToday }
    val bestStreak = state.habits.maxOfOrNull { it.currentStreak } ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModuleTile(
                module = AppModule.PLAN,
                icon = "☑",
                value = if (state.totalCount == 0) "—" else "${state.completedCount}/${state.totalCount}",
                caption = if (state.totalCount == 0) "bugun vazifa yo'q" else "vazifa bajarildi",
                modifier = Modifier.weight(1f),
                onClick = { onOpenPlan() }
            )
            ModuleTile(
                module = AppModule.HABITS,
                icon = "🔥",
                value = if (bestStreak > 0) "$bestStreak kun" else "$doneHabits/$dueHabits",
                caption = if (bestStreak > 0) "eng uzun streak" else "odat bajarildi",
                modifier = Modifier.weight(1f),
                onClick = { onOpenPlan() }
            )
        }
        ModuleCard(module = AppModule.MONEY, modifier = Modifier.clickable { onOpenTab(OnIkkiTab.MONEY) }, gap = 6.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModuleIcon(AppModule.MONEY, "💰")
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatSom(state.balance) + " so'm",
                        color = colors.moneyAccent,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OnIkkiFontFamily,
                        maxLines = 1
                    )
                    Text(
                        text = "Balans · shu oy +${formatSom(state.monthIncome)} / −${formatSom(state.monthExpense)}",
                        color = colors.text.muted(0.6f),
                        fontSize = 12.sp,
                        fontFamily = OnIkkiFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state.balanceTrend.distinct().size > 1) {
                FilledSparkline(points = state.balanceTrend, strokeColor = colors.moneyAccent, fillColor = colors.moneyAccent.copy(alpha = 0.12f))
            }
        }
    }
}

// ---------------------------------------------------------------- Diqqat

/** Things that are already late or due right now — only shown when there are some. */
@Composable
private fun AttentionCard(
    overdueCount: Int,
    moneyDue: List<PlannedExpense>,
    today: java.time.LocalDate,
    onOpenPlan: () -> Unit,
    onCompleteMoney: (PlannedExpense) -> Unit
) {
    if (overdueCount == 0 && moneyDue.isEmpty()) return
    val colors = LocalOnIkkiColors.current
    OnIkkiCard(modifier = Modifier.fillMaxWidth(), borderColor = colors.warmBorder, gap = 9.dp) {
        Text(text = "DIQQAT", color = colors.warmAccent, style = OnIkkiType.kicker)
        if (overdueCount > 0) {
            Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPlan), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$overdueCount ta vazifa o'tgan kunlardan qolgan",
                    color = colors.text,
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.weight(1f)
                )
                Text(text = "→", color = colors.text.muted(0.5f), fontFamily = OnIkkiFontFamily)
            }
        }
        moneyDue.take(3).forEach { item ->
            val late = java.time.temporal.ChronoUnit.DAYS.between(item.dueDate, today)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = item.title, color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 1)
                    Text(
                        text = (if (item.isIncome) "+ " else "− ") + formatSom(item.amount) + " so'm" +
                            if (late > 0) " · $late kun kechikdi" else " · bugun",
                        color = if (late > 0) colors.warmAccent else colors.text.muted(0.55f),
                        fontSize = 12.sp,
                        fontFamily = OnIkkiFontFamily
                    )
                }
                OnIkkiButton(
                    text = item.doneLabel,
                    onClick = { onCompleteMoney(item) },
                    variant = OnIkkiButtonVariant.SECONDARY,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Bugungi reja

@Composable
private fun SectionTitle(title: String, trailing: String?, onTrailing: (() -> Unit)?) {
    val colors = LocalOnIkkiColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(text = title, color = colors.text, style = OnIkkiType.sectionHeader, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                text = trailing,
                color = colors.accent,
                fontSize = 12.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = if (onTrailing != null) Modifier.clickable(onClick = onTrailing).padding(start = 8.dp) else Modifier
            )
        }
    }
}

@Composable
private fun TodayPlanSection(state: HomeUiState, onToggleTask: (Task) -> Unit, onOpenPlan: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(
            title = "Vazifalar",
            trailing = if (state.totalCount > 0) "${state.completedCount}/${state.totalCount} · Hammasi →" else "Reja →",
            onTrailing = onOpenPlan
        )
        if (state.tasks.isEmpty()) {
            OnIkkiRowCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPlan)) {
                Text(
                    text = "Bugun uchun vazifa yo'q",
                    color = colors.text.muted(0.55f),
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.weight(1f)
                )
                Text(text = "+ Vazifa", color = colors.accent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            }
        } else {
            state.tasks.take(HOME_TASK_LIMIT).forEach { task ->
                TaskRowCard(task = task, onToggle = { onToggleTask(task) }, onClick = onOpenPlan)
            }
            val hidden = state.tasks.size - HOME_TASK_LIMIT
            if (hidden > 0) {
                Text(
                    text = "yana $hidden ta vazifa",
                    color = colors.text.muted(0.5f),
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clickable(onClick = onOpenPlan)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Odatlar

@Composable
private fun HabitsSection(habits: List<HabitStats>, onTapHabit: (HabitStats) -> Unit, onOpenAll: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val due = habits.count { it.isActiveToday }
    val done = habits.count { it.isActiveToday && it.isDoneToday }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(
            title = "Odatlar",
            trailing = if (habits.isEmpty()) "Qo'shish →" else "$done/$due · Hammasi →",
            onTrailing = onOpenAll
        )
        if (habits.isEmpty()) {
            Text(text = "Hali odat qo'shilmagan", color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(habits, key = { it.habit.id }) { stats -> HabitTodayCard(stats, onClick = { onTapHabit(stats) }) }
            }
        }
    }
}

/** Today's progress, not a long-term rate: a full ring = done today; "2/3" for counted habits. */
@Composable
private fun HabitTodayCard(stats: HabitStats, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val progress = (stats.todayCount.toFloat() / stats.target).coerceIn(0f, 1f)
    OnIkkiCard(
        modifier = Modifier
            .width(96.dp)
            .alpha(if (stats.isActiveToday || stats.isDoneToday) 1f else 0.5f)
            .clickable(onClick = onClick),
        padding = PaddingValues(vertical = 12.dp, horizontal = 6.dp),
        gap = 6.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressRing(progress = progress, trackColor = colors.neutral800, progressColor = colors.accent, size = 52.dp) {
                Text(
                    text = when {
                        stats.isDoneToday -> "✓"
                        stats.target > 1 -> "${stats.todayCount}/${stats.target}"
                        else -> stats.habit.icon
                    },
                    color = if (stats.isDoneToday) colors.accent else colors.text,
                    fontSize = if (stats.isDoneToday) 18.sp else 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = OnIkkiFontFamily
                )
            }
        }
        Text(
            text = stats.habit.name,
            color = colors.text,
            fontSize = 11.sp,
            fontFamily = OnIkkiFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Text(
            text = if (!stats.isActiveToday && !stats.isDoneToday) "bugun dam" else "${stats.currentStreak} kun",
            color = if (stats.currentStreak > 0 && stats.isActiveToday) colors.accent else colors.text.muted(0.45f),
            fontSize = 10.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

// ---------------------------------------------------------------- Uy vazifalari

@Composable
private fun HomeworkHomeCard(list: List<com.onikki.app.data.db.entity.Homework>, now: LocalDateTime, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val rules = com.onikki.app.domain.timetable.HomeworkRules
    val first = list.first()
    val blocking = rules.blocking(list, now)
    OnIkkiRowCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (blocking.isNotEmpty()) Modifier.border(BorderStroke(1.dp, colors.warmBorder), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Text(text = if (blocking.isNotEmpty()) "⚠" else "📝", fontSize = 18.sp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = "${first.subject}: ${first.title}" + if (list.size > 1) "  (+${list.size - 1})" else "",
                color = colors.text,
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val left = rules.formatLeft(rules.timeLeft(first, now))
            val start = rules.dangerStart(first)
            Text(
                text = when {
                    blocking.isNotEmpty() -> "Ilovalar bloklangan · muddatga $left"
                    start != null -> "Muddatga $left · ${"%02d:%02d".format(start.hour, start.minute)} dan bloklanadi" + if (start.toLocalDate() != now.toLocalDate()) " (${start.dayOfMonth}-${com.onikki.app.ui.util.monthNameUz(start.monthValue)})" else ""
                    else -> "Muddatga $left"
                },
                color = if (blocking.isNotEmpty()) colors.warmAccent else colors.text.muted(0.5f),
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(text = "→", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
}

// ---------------------------------------------------------------- Jadval: hozir / keyingi

@Composable
private fun TimetableNowCard(nn: com.onikki.app.domain.timetable.NowNext, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    fun hm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
    OnIkkiRowCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(text = "📚", fontSize = 18.sp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            val current = nn.current
            val next = nn.next
            if (current != null) {
                Text(
                    text = "Hozir: ${current.title}" + (com.onikki.app.domain.timetable.Timetable.roomLabel(current.place)?.let { " · $it" } ?: ""),
                    color = colors.text,
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${nn.minutesLeft} daq qoldi (${hm(current.end)} gacha)" + (next?.let { " · keyin ${hm(it.start)} ${it.title}" } ?: ""),
                    color = colors.accent,
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (next != null) {
                Text(
                    text = "Keyingi: ${hm(next.start)} ${next.title}" + (com.onikki.app.domain.timetable.Timetable.roomLabel(next.place)?.let { " · $it" } ?: ""),
                    color = colors.text,
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val m = nn.minutesUntilNext ?: 0
                Text(
                    text = if (m >= 60) "${m / 60} soat ${m % 60} daqiqadan keyin" else "$m daqiqadan keyin",
                    color = colors.text.muted(0.5f),
                    fontSize = 11.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
        }
        Text(text = "→", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
}

// ---------------------------------------------------------------- Asosiy maqsad

@Composable
private fun MainGoalCard(state: HomeUiState, onOpen: (Long) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val g = state.mainGoal
    if (g == null) {
        // Nothing active: a quiet invitation (or a nudge for a new one once everything is achieved).
        OnIkkiRowCard(modifier = Modifier.fillMaxWidth().clickable { onOpen(GoalDeepLink.ALL) }) {
            Text(text = "🎯", fontSize = 18.sp)
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(text = if (state.hasAnyGoal) "Yangi katta maqsad qo'ying" else "Katta maqsad qo'ying", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
                Text(text = "Bosqichlarga bo'lib, har kuni bir qadam", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
            }
            Text(text = "→", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        }
        return
    }
    val stage = g.activeStage
    val (doneToday, totalToday) = state.mainGoalToday
    HeroCard(modifier = Modifier.clickable { onOpen(g.goal.id) }, gap = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressRing(progress = g.fraction, trackColor = colors.neutral800, progressColor = colors.accent, size = 56.dp, strokeWidth = 5.dp) {
                Text(text = g.goal.icon, fontSize = 20.sp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "ASOSIY MAQSAD · ${g.percent}%", color = colors.accent, style = OnIkkiType.kicker)
                Text(
                    text = g.goal.title,
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val days = g.daysLeft
                Text(
                    text = listOfNotNull(
                        g.goal.area?.let { "${it.icon} ${it.label}" },
                        when {
                            days == null -> null
                            days < 0 -> "muddat ${-days} kun o'tdi"
                            days == 0L -> "muddat bugun"
                            days > 60 -> "${days / 30} oy qoldi"
                            else -> "$days kun qoldi"
                        }
                    ).joinToString(" · "),
                    color = if ((days ?: 1) < 0) colors.warmAccent else colors.text.muted(0.55f),
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
        }
        if (stage != null) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Bosqich ${g.stages.indexOf(stage) + 1}/${g.stages.size}: ${stage.goal.title}",
                    color = colors.text.muted(0.85f),
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressTrack(progress = stage.fraction, trackColor = colors.neutral800, progressColor = colors.accent, height = 4.dp)
                stage.perDayHint?.let { Text(text = it, color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily) }
            }
        } else if (g.stages.isEmpty()) {
            Text(text = "Bosqichlarga bo'lish uchun bosing (✨ AI yordam beradi)", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    totalToday == 0 -> "Bugun bu maqsad uchun qadam yo'q"
                    doneToday == totalToday -> "✓ Bugungi qadamlar bajarildi ($doneToday/$totalToday)"
                    else -> "Bugun: $doneToday/$totalToday qadam"
                },
                color = when {
                    totalToday == 0 -> colors.warmAccent
                    doneToday == totalToday -> colors.habitAccent
                    else -> colors.text.muted(0.7f)
                },
                fontSize = 12.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.weight(1f)
            )
            if (state.otherGoalCount > 0) {
                Text(text = "+${state.otherGoalCount} maqsad →", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
            }
        }
    }
}

// ---------------------------------------------------------------- O'rganish

/** Study Skills "so'z zanjiri" on Bosh sahifa: today's day and new word, one tap to recite. */
@Composable
private fun WordChainCard(onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { com.onikki.app.data.local.LearnPrefs(context) }
    val today = java.time.LocalDate.now()
    val start = prefs.chainStart() ?: today
    val n = com.onikki.app.domain.vocab.WordChain.dayNumber(start, today)
    val chainRule = com.onikki.app.ui.learn.ChainWords.rule(prefs, start, today)
    val chainGoal = prefs.chainGoal()
    val done = n in prefs.chainDone()
    OnIkkiRowCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        borderColor = if (!done) colors.accent700 else colors.cardBorder
    ) {
        Text(text = if (done) "✅" else "🔗", fontSize = 20.sp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = if (n > 0) "So'z zanjiri · $n-kun" + if (done) " · bajarildi" else " · bugun +${chainRule.newCount(n)} ta so'z" else "So'z zanjiri · 15-yanvargacha",
                color = colors.text,
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily
            )
            Text(
                text = if (n > 0) "Zanjir: ${chainRule.reached(n)} / $chainGoal ta so'z · tartib bilan ayting" else "Kuniga ${chainRule.perDay ?: 5} ta yangi so'z, jami $chainGoal ta",
                color = if (done) colors.text.muted(0.5f) else colors.accent,
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
        Text(text = "›", color = colors.text.muted(0.4f), fontSize = 20.sp)
    }
}

/** Streak + words due today, read straight from the vocab tables. */
@Composable
private fun LearnEntryCard(onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val db = (androidx.compose.ui.platform.LocalContext.current.applicationContext as OnIkkiApplication).database
    val words by remember { db.vocabWordDao().observeInPathOrder() }.collectAsState(initial = emptyList())
    val days by remember { db.vocabReviewDao().observeActiveDays() }.collectAsState(initial = emptyList())
    val today = java.time.LocalDate.now()
    val due = words.count { com.onikki.app.domain.vocab.Srs.isDue(it, today) }
    val newCount = words.count { it.status == com.onikki.app.data.db.entity.WordStatus.NEW }
    val streak = com.onikki.app.domain.notes.Journal.streak(days.toSet(), today)
    val studiedToday = today in days
    OnIkkiRowCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        borderColor = if (!studiedToday && (due > 0 || newCount > 0)) colors.accent700 else colors.cardBorder
    ) {
        Text(text = if (streak > 0) "🔥" else "📚", fontSize = 20.sp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = if (streak > 0) "O'rganish · $streak kun ketma-ket" else "O'rganish · ingliz tili",
                color = colors.text,
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily
            )
            Text(
                text = when {
                    due > 0 -> "$due ta so'z takrorlashni kutyapti"
                    newCount > 0 -> "$newCount ta yangi so'z · bugungi darsni boshlang"
                    else -> "Bugungi mashg'ulot tayyor"
                },
                color = if (due > 0) colors.accent else colors.text.muted(0.5f),
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
        Text(text = "→", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
}

// ---------------------------------------------------------------- AI yordamchi

@Composable
private fun AssistantEntryRow(onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiRowCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(text = "✨", fontSize = 18.sp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(text = "AI yordamchi", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
            Text(text = "Reja, maqsad, pul — istalgan savol", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        }
        Text(text = "→", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
}

// ---------------------------------------------------------------- Kun yakuni

@Composable
private fun DayReviewEntryRow(review: DailyReview?, now: LocalDateTime, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    // Evenings nudge harder: after 18:00 an unfinished review gets the warning border.
    val nudge = review == null && now.hour >= 18
    OnIkkiRowCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (nudge) Modifier.border(BorderStroke(1.dp, colors.warmBorder), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Kun yakuni", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
            Text(
                text = when {
                    review != null -> "Bugun yakunlandi · ${review.completedCount}/${review.totalCount} vazifa"
                    nudge -> "Kunni yakunlash vaqti"
                    else -> "Kechqurun kunni yakunlang"
                },
                color = when {
                    review != null -> colors.accent
                    nudge -> colors.warmAccent
                    else -> colors.text.muted(0.5f)
                },
                fontSize = 11.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
        Text(text = "→", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
}
