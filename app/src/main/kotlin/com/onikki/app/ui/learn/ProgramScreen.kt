package com.onikki.app.ui.learn

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.data.local.PlanStore
import com.onikki.app.domain.plan.DailyLesson
import com.onikki.app.domain.plan.EnglishDay
import com.onikki.app.domain.plan.LessonStep
import com.onikki.app.domain.plan.StudyPlan
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.weekdayAbbrUz
import java.time.LocalDate

/** "📅 Dastur": the Excel programme week by week — each day's topics and how much of its lesson is done. */
@Composable
fun ProgramRoute(onBack: () -> Unit, onOpenDay: (LocalDate) -> Unit) {
    BackHandler(onBack = onBack)
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val store = remember { PlanStore(context) }
    val plan by produceState<StudyPlan?>(null) { value = store.load() }
    val today = LocalDate.now()
    val weeks = plan?.let { DailyLesson.weeks(it.english) }.orEmpty()
    val currentWeek = weeks.firstOrNull { (_, days) -> days.any { it.date == today } }?.first
        ?: weeks.firstOrNull { (_, days) -> days.any { !it.date.isBefore(today) } }?.first
    var open by rememberSaveable { mutableStateOf(currentWeek) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SubScreenHeader(title = "📅 Dastur", onBack = onBack) }
        if (weeks.isEmpty()) {
            item {
                Text(
                    text = "Dastur yo'q — Reja → Kun tartibi → ⋮ → \"Excel'dan yuklash\". Excel'dagi \"Ingliz kunlik dastur\" varag'i shu yerda hafta-hafta chiqadi.",
                    color = colors.text.muted(0.6f),
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            return@LazyColumn
        }
        items(weeks, key = { it.first }) { (week, days) ->
            val doneDays = days.count { d -> stepsDone(store, d.date) >= LessonStep.entries.size }
            val isOpen = open == (week as Int?)
            val isNow = week == currentWeek
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface)
                    .border(BorderStroke(if (isNow) 1.5.dp else 1.dp, if (isNow) colors.accent else colors.cardBorder), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth().clickable { open = if (isOpen) null else week }, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$week-HAFTA · ${DailyLesson.levelFor(week)}" + if (isNow) " · HOZIR" else "",
                            color = if (isNow) colors.accent else colors.text.muted(0.6f),
                            style = OnIkkiType.kicker
                        )
                        Text(
                            text = "${days.first().date.dayOfMonth}.${"%02d".format(days.first().date.monthValue)} – ${days.last().date.dayOfMonth}.${"%02d".format(days.last().date.monthValue)} · $doneDays/${days.size} kun to'liq",
                            color = colors.text,
                            fontSize = 14.sp,
                            fontFamily = OnIkkiFontFamily
                        )
                    }
                    Text(text = if (isOpen) "▲" else "▼", color = colors.text.muted(0.4f), fontSize = 12.sp)
                }
                LinearProgressTrack(progress = doneDays / days.size.coerceAtLeast(1).toFloat(), trackColor = colors.neutral800, progressColor = colors.accent, height = 4.dp)
                if (isOpen) days.forEach { d -> DayRow(d, stepsDone(store, d.date), d.date == today) { onOpenDay(d.date) } }
            }
        }
    }
}

/** Steps finished on a day (the test counts once it was taken). */
private fun stepsDone(store: PlanStore, date: LocalDate): Int {
    val done = store.lessonDone(date)
    return (done + if (store.result(date).test != null) setOf(LessonStep.TEST) else emptySet()).size
}

@Composable
private fun DayRow(d: EnglishDay, done: Int, isToday: Boolean, onOpen: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val full = done >= LessonStep.entries.size
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (isToday) colors.accent.copy(alpha = 0.12f) else colors.background)
            .clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.width(44.dp)) {
            Text(text = weekdayAbbrUz(d.date.dayOfWeek), color = colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
            Text(text = "${d.date.dayOfMonth}.${"%02d".format(d.date.monthValue)}", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "📘 ${DailyLesson.topicPhrase(d.grammar)}", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = "📗 ${d.vocab.substringBefore(" / ")}", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = if (full) "✓" else "$done/${LessonStep.entries.size}",
            color = if (full) colors.accent else colors.text.muted(if (done > 0) 0.8f else 0.4f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}
