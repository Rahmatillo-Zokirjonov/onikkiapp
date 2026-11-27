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

private val EXTRA_COLOR = Color(0xFFFF8A3D)

internal fun itemColor(item: PlanItem): Color = item.kind?.let(::kindColor) ?: EXTRA_COLOR

internal fun itemIcon(item: PlanItem): String = item.kind?.icon ?: "⚡"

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

/** One line of the day: time, colour, title, its alert level; tap opens what to do. */
@Composable
internal fun ItemRow(item: PlanItem, s: TodayPlanState, open: Boolean, onToggle: () -> Unit, viewModel: TodayPlanViewModel, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val tint = itemColor(item)
    val past = s.isToday && !item.end.isAfter(s.now)
    val now = s.isToday && item.isNow(s.now)
    val level = s.levels[item.key] ?: NotifyLevel.OFF
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (now) tint.copy(alpha = 0.14f) else colors.surface)
            .border(BorderStroke(1.dp, if (item.conflict) colors.warmAccent else if (now || open) tint else colors.cardBorder), RoundedCornerShape(16.dp))
    ) {
        Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(tint.copy(alpha = if (past) 0.35f else 1f)))
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    text = span(item.start, item.end) + when {
                        now -> "  · hozir"
                        item.source == ItemSource.MOVED -> "  · ko'chirildi"
                        item.source == ItemSource.EXTRA -> "  · kutilmagan ish"
                        else -> ""
                    } + if (item.conflict) "  · ⚠ to'qnashuv" else "",
                    color = if (item.conflict) colors.warmAccent else if (now) tint else colors.text.muted(if (past) 0.35f else 0.55f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OnIkkiFontFamily
                )
                Text(text = "${itemIcon(item)} ${item.title}", color = colors.text.muted(if (past) 0.45f else 1f), fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
            }
            if (!item.free) Text(text = if (s.blockNotify) level.icon else "🔕", fontSize = 15.sp, modifier = Modifier.padding(horizontal = 4.dp))
            Text(text = if (open) "▲" else "▼", color = colors.text.muted(0.35f), fontSize = 11.sp)
        }
        if (open) ItemDetails(item, s, level, viewModel, onAction)
    }
}

@Composable
private fun ItemDetails(item: PlanItem, s: TodayPlanState, level: NotifyLevel, viewModel: TodayPlanViewModel, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    var noSlot by rememberSaveable(item.key) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "⏱ ${duration(item.minutes)}", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        item.block?.let { blk -> GuideContent(blk, item, s, onAction) }
        if (!item.free) {
            SheetFieldLabel("Bildirishnoma (har hafta shu blok uchun)")
            LevelChips(level) { viewModel.setLevel(item, it) }
            if (level == NotifyLevel.URGENT && !PermissionChecker.canDrawOverlays(context)) {
                Text(
                    text = "⚠ To'liq ekranda chiqishi uchun \"boshqa ilovalar ustida ko'rsatish\" ruxsatini bering — bosing",
                    color = colors.warmAccent,
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }.padding(vertical = 4.dp)
                )
            }
            if (!s.blockNotify) Text(text = "Reja bildirishnomalari hozir o'chiq (pastda yoqing)", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            // The day changes: move to free time, leave out today, or back to the plan.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                if (item.source == ItemSource.MOVED) {
                    SmallAction("↺ Asl vaqtiga") { viewModel.restore(item.key) }
                } else if (item.source == ItemSource.PLAN) {
                    SmallAction("🕐 Bo'sh vaqtga ko'chirish") { noSlot = !viewModel.moveToFree(item) }
                }
                SmallAction(if (item.source == ItemSource.EXTRA) "🗑 O'chirish" else "⏭ Bugun qoldirish") { viewModel.skip(item) }
            }
            if (noSlot) Text(text = "Bugun bunga yetadigan bo'sh vaqt qolmadi", color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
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

/** A block's explanation: today's topic, the steps, links and what the app can open. */
@Composable
private fun GuideContent(blk: com.onikki.app.domain.plan.DayBlock, item: PlanItem, s: TodayPlanState, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val guide = BlockGuide.explain(blk, s.english, s.plan?.tips.orEmpty())
    if (item.source == ItemSource.MOVED) {
        Text(text = "Rejada: ${span(blk.start, blk.end)} edi", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
    if (guide.headline != blk.block.title) {
        Text(text = guide.headline, color = kindColor(blk.block.kind), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
    }
    guide.steps.forEachIndexed { i, step ->
        Text(text = "${i + 1}. $step", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
    guide.links.forEach { (label, url) ->
        Text(
            text = "🔗 $label",
            color = colors.accent,
            fontSize = 14.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.padding(vertical = 4.dp)
        )
    }
    if (GuideAction.VOCAB_AI in guide.actions && s.words.isNotEmpty()) {
        Text(text = "Bugungi ${s.words.size} ta so'z (lug'atga qo'shildi):", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        Text(text = s.words.joinToString("\n") { "• ${it.english} — ${it.uzbek}" }, color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
    }
    s.wordsError?.takeIf { GuideAction.VOCAB_AI in guide.actions }?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
    guide.actions.forEach { action ->
        when {
            // Once the words exist, the AI button gives way to the flashcards.
            action == GuideAction.VOCAB_AI && s.words.isNotEmpty() -> Unit
            action == GuideAction.VOCAB_AI -> OnIkkiButton(text = if (s.wordsLoading) "AI so'zlarni tuzyapti…" else action.label, onClick = { onAction(action) }, modifier = Modifier.fillMaxWidth())
            else -> OnIkkiButton(text = action.label, onClick = { onAction(action) }, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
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
internal fun ExtraSheet(s: TodayPlanState, onDismiss: () -> Unit, onSave: (String, String, String, NotifyLevel) -> String?) {
    val start0 = LocalTime.now().let { t -> t.withMinute(0).withSecond(0).withNano(0).plusMinutes(((t.minute / 15) + 1) * 15L) }
    var title by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf(hhmm(start0)) }
    var end by rememberSaveable { mutableStateOf(hhmm(start0.plusMinutes(60))) }
    var level by rememberSaveable { mutableStateOf(NotifyLevel.IMPORTANT) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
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
        SheetFieldLabel("Eslatish")
        LevelChips(level) { level = it }
        SheetErrorText(error)
        Text(
            text = "Agar bu vaqtda rejadagi ish bo'lsa, ilova uni bo'sh vaqtga ko'chirishni taklif qiladi yoki bugun qoldirasiz.",
            color = LocalOnIkkiColors.current.text.muted(0.5f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = "Qo'shish", onClick = { error = onSave(title, start, end, level) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}
