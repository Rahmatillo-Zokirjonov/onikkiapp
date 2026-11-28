package com.onikki.app.ui.plan

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.domain.permissions.PermissionChecker
import com.onikki.app.domain.plan.BlockGuide
import com.onikki.app.domain.plan.Displaced
import com.onikki.app.domain.plan.GuideAction
import com.onikki.app.domain.plan.ItemSource
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.components.SheetErrorText
import com.onikki.app.ui.components.SheetFieldLabel
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private val EXTRA_COLOR = Color(0xFFFB923C)

private val HABIT_COLOR = Color(0xFF4ADE80)

internal fun itemColor(item: PlanItem): Color = item.kind?.let(::kindColor) ?: if (item.habitId != null) HABIT_COLOR else EXTRA_COLOR

internal fun itemIcon(item: PlanItem): String = item.icon ?: item.kind?.icon ?: "⚡"

/** Big card: what is on now (how long is left) or what comes next (how soon). */
@Composable
internal fun NowCard(s: TodayPlanState, onOpen: (PlanItem) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val cur = s.current
    val next = s.next
    val b = cur ?: next
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface)
            .border(BorderStroke(1.5.dp, b?.let(::itemColor) ?: colors.heroBorder), RoundedCornerShape(22.dp))
            .clickable(enabled = b != null) { b?.let(onOpen) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (b == null) {
            Text(text = "BUGUNGI REJA TUGADI", color = colors.accent, style = OnIkkiType.kicker)
            Text(text = "Yaxshi dam oling 🌙", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            return@Column
        }
        if (cur != null) {
            val left = ChronoUnit.MINUTES.between(s.now, cur.end).coerceAtLeast(0)
            Text(text = "HOZIR · ${span(cur.start, cur.end)} · ${duration(left)} qoldi", color = itemColor(cur), style = OnIkkiType.kicker)
        } else {
            val until = ChronoUnit.MINUTES.between(s.now, b.start).coerceAtLeast(0)
            Text(text = "KEYINGI · ${hhmm(b.start)} da · ${duration(until)}dan keyin", color = itemColor(b), style = OnIkkiType.kicker)
        }
        Text(text = "${itemIcon(b)} ${b.title}", color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        b.block?.let { blk ->
            val guide = BlockGuide.explain(blk, s.english, s.plan?.tips.orEmpty())
            if (guide.headline != b.title) Text(text = guide.headline, color = colors.text.muted(0.7f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        }
        if (cur != null) LinearProgressTrack(
            progress = (ChronoUnit.MINUTES.between(cur.start, s.now).toFloat() / cur.minutes.coerceAtLeast(1)).coerceIn(0f, 1f),
            trackColor = colors.neutral800,
            progressColor = itemColor(cur),
            height = 6.dp
        )
        if (cur != null && next != null && next.key != cur.key) Text(text = "Keyin: ${hhmm(next.start)} — ${next.title}", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        Text(text = "Bosing — nima qilishni ko'rsataman", color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
}

/**
 * One line of the day ("Bir qo'lli dizayn"): a check square, the title with its colour dot, a line of
 * what's known (time, timer, alert, why not done), the time on the right. Tap opens the item.
 */
@Composable
internal fun ItemRow(item: PlanItem, s: TodayPlanState, onOpen: () -> Unit, onCheck: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val tint = itemColor(item)
    val past = s.isToday && !item.end.isAfter(s.now)
    val now = s.isToday && item.isNow(s.now)
    val mark = s.marks[item.key]
    val done = mark == com.onikki.app.domain.plan.Mark.DONE || (item.habitId != null && item.done)
    val level = s.levels[item.key] ?: NotifyLevel.OFF
    val log = s.logs[item.key]
    val tickNow = rememberNow(log?.running == true)
    val warm = item.conflict || mark == com.onikki.app.domain.plan.Mark.MISSED
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (now) Color(0xFF1C1A14) else colors.surface)
            .border(BorderStroke(1.dp, if (warm) colors.warmBorder else if (now) Color(0xFF3A2E1A) else colors.cardBorder), RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // The check: done / half / not done at a glance; tap ticks it.
        val partial = mark == com.onikki.app.domain.plan.Mark.PARTIAL
        Box(
            modifier = Modifier.padding(top = 1.dp).size(22.dp).clip(RoundedCornerShape(7.dp))
                .background(if (done) colors.habitAccent else if (partial) colors.accent.copy(alpha = 0.25f) else Color.Transparent)
                .border(BorderStroke(2.dp, if (done) colors.habitAccent else if (mark == com.onikki.app.domain.plan.Mark.MISSED) colors.warmAccent else colors.neutral700), RoundedCornerShape(7.dp))
                .clickable(enabled = !item.free, onClick = onCheck),
            contentAlignment = Alignment.Center
        ) {
            when {
                done -> com.onikki.app.ui.components.LineIcon(com.onikki.app.ui.components.Glyph.CHECK, colors.onAccent, size = 14.dp, strokeWidth = 2.8f)
                partial -> Text(text = "½", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                mark == com.onikki.app.domain.plan.Mark.MISSED -> Text(text = "✗", color = colors.warmAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tint.copy(alpha = if (past && !now) 0.5f else 1f)))
                Text(
                    text = item.title,
                    color = if (done || past) colors.text.muted(0.6f) else colors.text,
                    fontSize = 14.sp,
                    fontWeight = if (now) FontWeight.SemiBold else FontWeight.Medium,
                    textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 2
                )
            }
            val meta = listOfNotNull(
                when {
                    now -> "hozir"
                    item.source == ItemSource.MOVED -> "ko'chirildi"
                    item.source == ItemSource.EXTRA -> "kutilmagan ish"
                    item.habitId != null -> "odat"
                    else -> null
                },
                "⚠ to'qnashuv".takeIf { item.conflict },
                s.reasons[item.key]?.let { "✗ $it" },
                s.workNotes[item.key]?.size?.takeIf { it > 0 }?.let { "📝 $it" }
            )
            val running = log?.running == true
            if (meta.isNotEmpty() || log?.started == true || (!item.free && level != NotifyLevel.OFF && s.blockNotify)) Row(
                modifier = Modifier.padding(top = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (log?.started == true) Text(
                    text = if (running) "⏱ Hisoblanmoqda · ${log.minutes(tickNow)} daq" else workTag(log, tickNow).orEmpty(),
                    color = if (running) colors.accent else colors.text.muted(0.6f), fontSize = 11.sp,
                    fontWeight = if (running) FontWeight.SemiBold else FontWeight.Normal, fontFamily = OnIkkiFontFamily
                )
                if (!item.free && s.blockNotify && level != NotifyLevel.OFF) Text(text = level.icon, fontSize = 11.sp)
                if (meta.isNotEmpty()) Text(
                    text = meta.joinToString(" · "),
                    color = if (warm) colors.warmAccent else colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily, maxLines = 1
                )
            }
        }
        Text(text = span(item.start, item.end), color = if (now) colors.accent else colors.neutral600, fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
    }
}

@Composable
internal fun SmallAction(text: String, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Text(
        text = text,
        color = colors.text,
        fontSize = 13.sp,
        fontFamily = OnIkkiFontFamily,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(colors.background).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
internal fun LevelChips(level: NotifyLevel, onPick: (NotifyLevel) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        NotifyLevel.entries.forEach { l ->
            FilterChip(selected = level == l, onClick = { onPick(l) }, label = { Text("${l.icon} ${l.label}") })
        }
    }
}

/** After adding a task: the plan blocks it pushed out, each with "ko'chirish / qoldirish / shunday qolsin". */
@Composable
internal fun ConflictCard(pending: List<Displaced>, viewModel: TodayPlanViewModel) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
            .border(BorderStroke(1.5.dp, colors.warmAccent), RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "⚠ YANGI ISH BU BLOKLAR O'RNIGA TUSHDI", color = colors.warmAccent, style = OnIkkiType.kicker)
        pending.forEach { d ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = "${itemIcon(d.item)} ${d.item.title}", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                Text(
                    text = "${span(d.item.start, d.item.end)} · ${duration(d.item.minutes)}" + (d.suggestion?.let { " → bo'sh vaqt: ${span(it.first, it.second)}" } ?: " · bugun mos bo'sh vaqt yo'q"),
                    color = colors.text.muted(0.6f),
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    d.suggestion?.let { slot -> SmallAction("✅ ${hhmm(slot.first)} ga ko'chirish") { viewModel.resolve(d, move = true, skip = false) } }
                    SmallAction("⏭ Bugun qoldirish") { viewModel.resolve(d, move = false, skip = true) }
                    SmallAction("Shunday qolsin") { viewModel.resolve(d, move = false, skip = false) }
                }
            }
        }
    }
}

@Composable
internal fun SkippedRow(s: TodayPlanState, viewModel: TodayPlanViewModel) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = "BUGUN QOLDIRILGANLAR", color = colors.text.muted(0.55f), style = OnIkkiType.kicker)
        s.skippedBlocks.forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "${span(b.start, b.end)}  ${b.block.kind.icon} ${b.block.title}", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                SmallAction("↺ Qaytarish") { viewModel.restore(com.onikki.app.domain.plan.DayAdjust.key(b)) }
            }
        }
    }
}

@Composable
internal fun BlockNotifyRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).clickable { onChange(!on) }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "🔔 Bloklar boshlanganda bildirishnoma", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
            Text(text = "Har blokni ochib darajasini tanlang: 🔕 o'chiq · 🔔 oddiy · 📣 muhim · 🚨 to'liq ekran", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** "Kutilmagan ish": name, time and how loudly to remind. */
@Composable
internal fun ExtraSheet(s: TodayPlanState, onDismiss: () -> Unit, onSave: (String, String, String, NotifyLevel, Boolean) -> String?) {
    val start0 = LocalTime.now().let { t -> t.withMinute(0).withSecond(0).withNano(0).plusMinutes(((t.minute / 15) + 1) * 15L) }
    var title by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf(hhmm(start0)) }
    var end by rememberSaveable { mutableStateOf(hhmm(start0.plusMinutes(60))) }
    var level by rememberSaveable { mutableStateOf(NotifyLevel.IMPORTANT) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    OnIkkiSheet(title = "Kutilmagan ish · ${s.date.dayOfMonth}-${com.onikki.app.ui.util.monthNameUz(s.date.monthValue)}", onDismiss = onDismiss) {
        SheetFieldLabel("Nima ish?")
        OutlinedTextField(value = title, onValueChange = { title = it.take(80) }, singleLine = true, placeholder = { Text("masalan: Dekanatga borish") }, modifier = Modifier.fillMaxWidth())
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
        SheetFieldLabel("Qachon")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !weekly, onClick = { weekly = false }, label = { Text("Faqat shu kun") })
            FilterChip(selected = weekly, onClick = { weekly = true }, label = { Text("Har hafta (${com.onikki.app.ui.util.weekdayNameUz(s.date.dayOfWeek).lowercase()})") })
        }
        if (!weekly) {
            SheetFieldLabel("Eslatish")
            LevelChips(level) { level = it }
        }
        SheetErrorText(error)
        Text(
            text = "Agar bu vaqtda rejadagi ish bo'lsa, ilova uni bo'sh vaqtga ko'chirishni taklif qiladi yoki bugun qoldirasiz.",
            color = LocalOnIkkiColors.current.text.muted(0.5f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = "Qo'shish", onClick = { error = onSave(title, start, end, level, weekly) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

/** "Nega qilinmadi?" — a ready reason or one's own words. */
@Composable
internal fun MissReasonSheet(title: String, current: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val colors = LocalOnIkkiColors.current
    var picked by rememberSaveable { mutableStateOf(current?.takeIf { it in com.onikki.app.domain.plan.MissReasons.COMMON }) }
    var own by rememberSaveable { mutableStateOf(current?.takeIf { it !in com.onikki.app.domain.plan.MissReasons.COMMON }.orEmpty()) }
    OnIkkiSheet(title = "✗ Nega qilinmadi?", onDismiss = onDismiss) {
        Text(text = title, color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        com.onikki.app.domain.plan.MissReasons.COMMON.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { r ->
                    val on = picked == r && own.isBlank()
                    Text(
                        text = r,
                        color = if (on) colors.onAccent else colors.text,
                        fontSize = 13.sp,
                        fontFamily = OnIkkiFontFamily,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) colors.warmAccent else colors.background)
                            .border(BorderStroke(1.dp, if (on) colors.warmAccent else colors.cardBorder), RoundedCornerShape(12.dp))
                            .clickable { picked = r; own = "" }.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
                if (row.size == 1) Box(modifier = Modifier.weight(1f))
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = own,
            onValueChange = { own = it.take(120) },
            label = { Text("Yoki o'zingiz yozing") },
            modifier = Modifier.fillMaxWidth()
        )
        OnIkkiButton(
            text = "Saqlash",
            onClick = { (own.ifBlank { picked.orEmpty() }).takeIf { it.isNotBlank() }?.let(onSave) },
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        )
    }
}
