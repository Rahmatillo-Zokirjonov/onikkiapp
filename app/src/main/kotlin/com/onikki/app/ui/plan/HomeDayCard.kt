package com.onikki.app.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.domain.plan.BlockGuide
import com.onikki.app.domain.plan.BlockKind
import com.onikki.app.domain.plan.ItemSource
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.components.SheetErrorText
import com.onikki.app.ui.components.SheetFieldLabel
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.monthNameUz
import com.onikki.app.ui.util.weekdayNameUz
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The day's cards on Bosh sahifa: work and classes, not free time or sleep. */
private fun cardsOf(s: TodayPlanState): List<PlanItem> = s.items.filter { !it.free && it.kind != BlockKind.SLEEP }

/**
 * Bosh sahifa → "Bugun nima qilaman": the day's plan as pages swiped like photos, starting at what's on
 * now. Each page has ⋮ — edit, remove for today, move to another day (onto its free time), swap.
 */
@Composable
fun HomeDayCard(onOpenFull: () -> Unit, overdueTasks: Int = 0) {
    val viewModel: TodayPlanViewModel = viewModel()
    val s by viewModel.state.collectAsState()
    // Back on Bosh sahifa: the plan may have been changed on another screen.
    LaunchedEffect(Unit) { viewModel.reload() }
    val colors = LocalOnIkkiColors.current
    val cards = cardsOf(s)

    UrgentCard(s, cards, overdueTasks, onOpenFull)

    if (s.loaded && s.plan == null) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).clickable(onClick = onOpenFull).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = "📋 BUGUN NIMA QILAMAN", color = colors.accent, style = OnIkkiType.kicker)
            Text(text = "Excel rejangizni yuklang yoki rejani o'zingiz tuzing — kun shu yerda sahifa-sahifa chiqadi", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
        return
    }
    if (cards.isEmpty()) {
        if (s.loaded && s.plan?.blocks?.isEmpty() == true) Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).clickable(onClick = onOpenFull).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = "📋 BUGUN NIMA QILAMAN", color = colors.accent, style = OnIkkiType.kicker)
            Text(text = "Haftalik rejangiz hali bo'sh — oching va 🗓 Haftalik reja'da ishlarni qo'shing", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
        return
    }

    val startAt = remember(s.date, cards.size) {
        cards.indexOfFirst { it.isNow(s.now) }.takeIf { it >= 0 } ?: cards.indexOfFirst { it.start.isAfter(s.now) }.takeIf { it >= 0 } ?: (cards.size - 1)
    }
    val pager = rememberPagerState(initialPage = startAt) { cards.size }
    LaunchedEffect(s.date, cards.size, s.loaded) { if (pager.currentPage != startAt) pager.scrollToPage(startAt) }

    var editing by remember { mutableStateOf<PlanItem?>(null) }
    var moving by remember { mutableStateOf<PlanItem?>(null) }
    var swapping by remember { mutableStateOf<PlanItem?>(null) }
    var extending by remember { mutableStateOf<PlanItem?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "📋 BUGUN NIMA QILAMAN · ${pager.currentPage + 1}/${cards.size}", color = colors.accent, style = OnIkkiType.kicker, modifier = Modifier.weight(1f))
            Text(text = "Hammasi ›", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenFull).padding(4.dp))
        }
        HorizontalPager(state = pager, pageSpacing = 10.dp, key = { cards.getOrNull(it)?.key ?: it }) { page ->
            cards.getOrNull(page)?.let { item ->
                DayPage(
                    item, s, onOpen = onOpenFull, onEdit = { editing = item }, onRemove = { viewModel.skip(item) }, onMove = { moving = item }, onSwap = { swapping = item },
                    onHabitDone = { viewModel.markHabitDone(item) }, onDone = { viewModel.finishNow(item) }, onExtend = { extending = item }
                )
            }
        }
        // Where you are in the day: one dot per card, the current one long.
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            cards.forEachIndexed { i, c ->
                Box(
                    modifier = Modifier.height(6.dp).width(if (i == pager.currentPage) 18.dp else 6.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) itemColor(c) else colors.text.muted(if (!c.end.isAfter(s.now)) 0.15f else 0.3f))
                )
            }
        }
    }

    editing?.let { item ->
        if (item.block != null) BlockEditSheet(
            item = item,
            onDismiss = { editing = null },
            onSave = { t, st, en, weekly -> viewModel.editBlock(item, t, st, en, weekly).also { if (it == null) editing = null } },
            onDeleteWeekly = { viewModel.deleteBlockWeekly(item); editing = null }
        ) else ExtraEditSheet(item, onDismiss = { editing = null }) { t, st, en -> viewModel.editExtra(item, t, st, en).also { if (it == null) editing = null } }
    }
    moving?.let { item -> MoveDaySheet(item, viewModel, onDismiss = { moving = null }) }
    extending?.let { item -> ExtendSheet(item, onDismiss = { extending = null }) { m, shift -> viewModel.extend(item, m, shift); extending = null } }
    swapping?.let { item ->
        OnIkkiSheet(title = "⇄ Qaysi ish bilan almashtiramiz?", onDismiss = { swapping = null }) {
            Text(text = "\"${item.title}\" (${span(item.start, item.end)}) tanlagan ishingiz vaqtiga o'tadi, u esa bunisining o'rniga.", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            cards.filter { it.key != item.key }.forEach { other ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.background).clickable { viewModel.swap(item, other); swapping = null }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = span(other.start, other.end), color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.width(96.dp))
                    Text(text = "${itemIcon(other)} ${other.title}", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DayPage(
    item: PlanItem, s: TodayPlanState, onOpen: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit, onMove: () -> Unit, onSwap: () -> Unit,
    onHabitDone: () -> Unit, onDone: () -> Unit, onExtend: () -> Unit
) {
    val colors = LocalOnIkkiColors.current
    val tint = itemColor(item)
    val now = item.isNow(s.now)
    val past = !item.end.isAfter(s.now)
    var menu by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 168.dp).clip(RoundedCornerShape(22.dp))
            .background(if (now) tint.copy(alpha = 0.14f) else colors.surface)
            .border(BorderStroke(if (now) 2.dp else 1.dp, if (past) colors.cardBorder else tint), RoundedCornerShape(22.dp))
            .clickable(onClick = onOpen).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    now -> "HOZIR · ${duration(ChronoUnit.MINUTES.between(s.now, item.end).coerceAtLeast(0))} qoldi"
                    past -> "O'TDI · ${span(item.start, item.end)}"
                    else -> "${span(item.start, item.end)} · ${duration(ChronoUnit.MINUTES.between(s.now, item.start).coerceAtLeast(0))}dan keyin"
                },
                color = if (past) colors.text.muted(0.45f) else tint,
                style = OnIkkiType.kicker,
                modifier = Modifier.weight(1f)
            )
            Box {
                Text(text = "⋮", color = colors.text.muted(0.7f), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable { menu = true }.padding(horizontal = 10.dp, vertical = 2.dp))
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (item.habitId != null) {
                        DropdownMenuItem(text = { Text(if (item.done) "✓ Bugun bajarildi" else "✓ Bajardim") }, onClick = { menu = false; if (!item.done) onHabitDone() })
                        return@DropdownMenu
                    }
                    if (s.marks[item.key] != com.onikki.app.domain.plan.Mark.DONE) {
                        DropdownMenuItem(text = { Text(if (now) "✓ Hozir tugatdim" else "✓ Bajarildi") }, onClick = { menu = false; onDone() })
                    }
                    DropdownMenuItem(text = { Text("⏱ Uzaytirish") }, onClick = { menu = false; onExtend() })
                    DropdownMenuItem(text = { Text("✎ Tahrirlash") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("📅 Boshqa kunga o'tkazish") }, onClick = { menu = false; onMove() })
                    DropdownMenuItem(text = { Text("⇄ Almashtirish") }, onClick = { menu = false; onSwap() })
                    DropdownMenuItem(text = { Text(if (item.source == ItemSource.EXTRA) "🗑 O'chirish" else "🗑 Bugun o'chirish") }, onClick = { menu = false; onRemove() })
                }
            }
        }
        Text(text = (if (s.marks[item.key] == com.onikki.app.domain.plan.Mark.DONE) "✓ " else "") + "${itemIcon(item)} ${item.title}", color = colors.text.muted(if (past) 0.55f else 1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, maxLines = 3, overflow = TextOverflow.Ellipsis)
        // The plan's own words for it today (the Excel line), when there is one.
        item.block?.let { blk ->
            val headline = BlockGuide.explain(blk, s.english, s.plan?.tips.orEmpty()).headline
            if (headline != item.title) Text(text = headline, color = colors.text.muted(0.7f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = (if (item.habitId != null) (if (item.done) "🔁 odat · ✓ bajarildi" else "🔁 odat") else "⏱ ${duration(item.minutes)}") + (if (item.source == ItemSource.EXTRA) " · qo'shimcha ish" else "") + (if (item.source == ItemSource.MOVED) " · ko'chirilgan" else "") + (if (item.conflict) " · ⚠ to'qnashuv" else ""),
            color = if (item.conflict) colors.warmAccent else colors.text.muted(0.5f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        if (now) LinearProgressTrack(
            progress = (ChronoUnit.MINUTES.between(item.start, s.now).toFloat() / item.minutes.coerceAtLeast(1)).coerceIn(0f, 1f),
            trackColor = colors.neutral800,
            progressColor = tint,
            height = 6.dp
        )
        Text(text = "‹ suring › · bosing — batafsil", color = colors.text.muted(0.35f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
    }
}

/** "🔥 Shoshilinch va muhim": overdue tasks and today's important or urgent items still ahead. */
@Composable
private fun UrgentCard(s: TodayPlanState, cards: List<PlanItem>, overdueTasks: Int, onOpen: () -> Unit) {
    val important = cards.filter { it.end.isAfter(s.now) && (s.levels[it.key] ?: NotifyLevel.OFF).ordinal >= NotifyLevel.IMPORTANT.ordinal }.take(4)
    if (important.isEmpty() && overdueTasks == 0) return
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, colors.warmAccent.copy(alpha = 0.6f)), RoundedCornerShape(20.dp)).clickable(onClick = onOpen).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = "🔥 SHOSHILINCH VA MUHIM", color = colors.warmAccent, style = OnIkkiType.kicker)
        if (overdueTasks > 0) Text(text = "⚠ $overdueTasks ta vazifa muddati o'tgan", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        important.forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = hhmm(i.start), color = colors.text.muted(0.55f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.width(52.dp))
                Text(text = "${(s.levels[i.key] ?: NotifyLevel.IMPORTANT).icon} ${i.title}", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Editing an extra (unplanned) task. */
@Composable
private fun ExtraEditSheet(item: PlanItem, onDismiss: () -> Unit, onSave: (String, String, String) -> String?) {
    var title by rememberSaveable(item.key) { mutableStateOf(item.title) }
    var start by rememberSaveable(item.key) { mutableStateOf(hhmm(item.start)) }
    var end by rememberSaveable(item.key) { mutableStateOf(hhmm(item.end)) }
    var error by rememberSaveable(item.key) { mutableStateOf<String?>(null) }
    OnIkkiSheet(title = "✎ Ishni tahrirlash", onDismiss = onDismiss) {
        SheetFieldLabel("Nomi")
        OutlinedTextField(value = title, onValueChange = { title = it.take(120) }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                SheetFieldLabel("Boshlanishi")
                OutlinedTextField(value = start, onValueChange = { start = it.take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Column(modifier = Modifier.weight(1f)) {
                SheetFieldLabel("Tugashi")
                OutlinedTextField(value = end, onValueChange = { end = it.take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        SheetErrorText(error)
        OnIkkiButton(text = "Saqlash", onClick = { error = onSave(title, start, end) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

/** "📅 Boshqa kunga": pick a day, then one of its free times that fit (or type a time). */
@Composable
private fun MoveDaySheet(item: PlanItem, viewModel: TodayPlanViewModel, onDismiss: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val today = LocalDate.now()
    val days = (0L..7L).map { today.plusDays(it) }
    var day by remember { mutableStateOf(today.plusDays(1)) }
    var slots by remember { mutableStateOf<List<Pair<LocalTime, LocalTime>>?>(null) }
    var manual by rememberSaveable { mutableStateOf(hhmm(item.start)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(day) { slots = null; viewModel.freeSlots(day, item.minutes) { slots = it } }
    OnIkkiSheet(title = "📅 \"${item.title}\" — qaysi kunga?", onDismiss = onDismiss) {
        Text(text = "Davomiyligi: ${duration(item.minutes)}", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            days.forEach { d ->
                FilterChip(
                    selected = d == day,
                    onClick = { day = d },
                    label = { Text(if (d == today) "Bugun" else if (d == today.plusDays(1)) "Ertaga" else "${weekdayNameUz(d.dayOfWeek).take(3)} ${d.dayOfMonth}") }
                )
            }
        }
        Text(text = "${weekdayNameUz(day.dayOfWeek)}, ${day.dayOfMonth}-${monthNameUz(day.monthValue)} — bo'sh vaqtlar:", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        val list = slots
        when {
            list == null -> Text(text = "Qidirilmoqda…", color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            list.isEmpty() -> Text(text = "Bu kunda ${duration(item.minutes)} sig'adigan bo'sh vaqt yo'q — vaqtni o'zingiz yozing", color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            else -> list.forEach { slot ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.accent.copy(alpha = 0.12f))
                        .clickable { viewModel.moveToDay(item, day, slot); onDismiss() }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "✅ ${span(slot.first, slot.second)}", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                    Text(text = "Shu yerga ›", color = colors.accent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                }
            }
        }
        SheetFieldLabel("Yoki vaqtni o'zim yozaman (boshlanishi)")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = manual, onValueChange = { manual = it.take(5) }, singleLine = true, modifier = Modifier.weight(1f))
            OnIkkiButton(text = "O'tkazish", onClick = {
                val st = com.onikki.app.domain.plan.StudyPlanParser.timeRange(manual)?.first
                if (st == null) error = "Vaqtni 14:30 kabi yozing"
                else { viewModel.moveToDay(item, day, st to st.plusMinutes(item.minutes)); onDismiss() }
            })
        }
        SheetErrorText(error)
        Box(modifier = Modifier.size(12.dp))
    }
}
