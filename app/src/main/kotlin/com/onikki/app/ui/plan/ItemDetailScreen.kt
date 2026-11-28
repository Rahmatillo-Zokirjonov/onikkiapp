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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.domain.permissions.PermissionChecker
import com.onikki.app.domain.plan.GuideAction
import com.onikki.app.domain.plan.ItemSource
import com.onikki.app.domain.plan.Mark
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.LineIcon
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.muted
import java.time.Instant
import java.time.ZoneId

private fun clockOf(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

/** "Vazifa" — one item of the day opened: its timer, what was done, everything one can do with it. */
@Composable
internal fun ItemDetailScreen(item: PlanItem, s: TodayPlanState, viewModel: TodayPlanViewModel, onBack: () -> Unit, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val tint = itemColor(item)
    val mark = s.marks[item.key]
    val level = s.levels[item.key] ?: NotifyLevel.OFF
    val log = s.logs[item.key]
    var editing by rememberSaveable(item.key) { mutableStateOf(false) }
    var extending by rememberSaveable(item.key) { mutableStateOf(false) }
    var missing by rememberSaveable(item.key) { mutableStateOf(false) }
    var noSlot by rememberSaveable(item.key) { mutableStateOf(false) }
    if (missing) MissReasonSheet(item.title, s.reasons[item.key], onDismiss = { missing = false }) { r -> viewModel.markMissed(item, r); missing = false }
    if (extending) ExtendSheet(item, onDismiss = { extending = false }) { m, shift -> viewModel.extend(item, m, shift); extending = false }
    if (editing) BlockEditSheet(
        item = item,
        onDismiss = { editing = false },
        onSave = { t, st, en, weekly -> viewModel.editBlock(item, t, st, en, weekly).also { if (it == null) editing = false } },
        onDeleteWeekly = { viewModel.deleteBlockWeekly(item); editing = false; onBack() }
    )

    Column(modifier = Modifier.fillMaxSize().background(colors.background).imePadding()) {
        // Header: back, name of the screen, edit.
        Row(modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(Glyph.BACK, "Orqaga", onBack)
            Text(text = "Vazifa", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
            if (item.block != null) RoundButton(Glyph.NOTE, "Tahrirlash") { editing = true }
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Title
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(tint))
                    Text(
                        text = when {
                            item.habitId != null -> "Odat"
                            item.source == ItemSource.EXTRA -> "Kutilmagan ish"
                            else -> item.kind?.label ?: "Ish"
                        },
                        color = tint, fontSize = 10.sp, fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                    when (mark) {
                        Mark.DONE -> Badge("Bajarildi", colors.habitAccent)
                        Mark.PARTIAL -> Badge("Qisman", colors.accent)
                        Mark.MISSED -> Badge("Qilinmadi", colors.warmAccent)
                        null -> Unit
                    }
                }
                Text(text = item.title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, fontFamily = OnIkkiFontFamily)
                Text(text = "${span(item.start, item.end)} · ${duration(item.minutes)}", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                s.reasons[item.key]?.takeIf { mark == Mark.MISSED }?.let { Text(text = "✗ $it", color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
            }

            if (item.habitId != null) {
                Text(text = if (item.done) "✓ Bugun bajarildi" else "Odatning vaqti va eslatmasi Odatlar bo'limida sozlanadi.", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            } else {
                if (!item.free) WorkTimerPanel(item, log, s.isToday, viewModel)

                // What is known about it.
                Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(16.dp))) {
                    log?.takeIf { it.started }?.let { InfoRow(Glyph.CHECK, colors.habitAccent, "Sarflangan", "${it.minutes(System.currentTimeMillis())} / ${item.minutes} daq") }
                    InfoRow(Glyph.CLOCK, colors.planAccent, "Vaqti", span(item.start, item.end))
                    if (!item.free) InfoRow(Glyph.BELL, colors.neutral400, "Eslatma", if (!s.blockNotify) "o'chiq (hammasi)" else "${level.icon} ${level.label}", last = true)
                }

                // "Nima qilindi"
                if (!item.free) WorkNotesBlock(item, s, viewModel)

                // Everything else one can do with it.
                if (!item.free) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Amallar", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        if (mark != Mark.PARTIAL) SmallAction("½ Qisman") { viewModel.mark(item, Mark.PARTIAL) }
                        SmallAction(if (mark == Mark.MISSED) "✗ Sababni o'zgartirish" else "✗ Qilinmadi") { missing = true }
                        SmallAction("⏱ Uzaytirish") { extending = true }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        if (item.source == ItemSource.MOVED) SmallAction("↺ Asl vaqtiga") { viewModel.restore(item.key) }
                        else if (item.source == ItemSource.PLAN) SmallAction("🕐 Bo'sh vaqtga ko'chirish") { noSlot = !viewModel.moveToFree(item) }
                        SmallAction(if (item.source == ItemSource.EXTRA) "🗑 O'chirish" else "⏭ Bugun qoldirish") { viewModel.skip(item); onBack() }
                    }
                    if (noSlot) Text(text = "Bugun bunga yetadigan bo'sh vaqt qolmadi", color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                }

                // What to do in this block (the plan's guide, the day's English, AI helpers).
                item.block?.let { blk -> BlockContent(blk, item, s, viewModel, onAction) }

                if (!item.free) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Bildirishnoma (har hafta shu blok uchun)", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                    LevelChips(level) { viewModel.setLevel(item, it) }
                    if (level == NotifyLevel.URGENT && !PermissionChecker.canDrawOverlays(context)) Text(
                        text = "⚠ To'liq ekranda chiqishi uchun \"boshqa ilovalar ustida ko'rsatish\" ruxsatini bering — bosing",
                        color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }.padding(vertical = 4.dp)
                    )
                }
            }
        }

        // The main action at the bottom, under the thumb.
        if (!item.free) Box(modifier = Modifier.fillMaxWidth().background(colors.background).padding(horizontal = 18.dp, vertical = 14.dp)) {
            val done = mark == Mark.DONE || (item.habitId != null && item.done)
            val label = when {
                item.habitId != null -> if (done) "✓ Bugun bajarildi" else "Bajardim"
                done -> "Bajarilgan · bekor qilish"
                log?.running == true -> "Tugatish va bajarildi"
                s.isToday && item.isNow(s.now) -> "Hozir tugatdim"
                else -> "Bajarildi deb belgilash"
            }
            Text(
                text = label,
                color = if (done) colors.text else colors.onAccent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OnIkkiFontFamily,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (done) colors.surface else colors.habitAccent)
                    .border(BorderStroke(1.dp, if (done) colors.cardBorder else colors.habitAccent), RoundedCornerShape(14.dp))
                    .clickable(enabled = !(item.habitId != null && done)) {
                        when {
                            item.habitId != null -> viewModel.markHabitDone(item)
                            done -> viewModel.mark(item, null)
                            log?.running == true -> viewModel.finishWork(item)
                            s.isToday && item.isNow(s.now) -> viewModel.finishNow(item)
                            else -> viewModel.mark(item, Mark.DONE)
                        }
                    }
                    .padding(vertical = 15.dp)
            )
        }
    }
}

@Composable
private fun RoundButton(glyph: Glyph, label: String, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), CircleShape).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { LineIcon(glyph, colors.text, size = 19.dp, strokeWidth = 2f) }
}

@Composable
private fun Badge(text: String, tint: Color) {
    Text(text = text, color = tint, fontSize = 10.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp))
}

@Composable
private fun InfoRow(glyph: Glyph, tint: Color, label: String, value: String, last: Boolean = false) {
    val colors = LocalOnIkkiColors.current
    Column {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineIcon(glyph, tint, size = 17.dp)
            Text(text = label, color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
            Text(text = value, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily)
        }
        if (!last) Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
    }
}

/** "Nima qilindi" — a short line now and then while doing it; kept with the day. */
@Composable
private fun WorkNotesBlock(item: PlanItem, s: TodayPlanState, viewModel: TodayPlanViewModel) {
    val colors = LocalOnIkkiColors.current
    var text by rememberSaveable(item.key) { mutableStateOf("") }
    val notes = s.workNotes[item.key].orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Nima qilindi", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
        notes.forEach { (t, line) ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = clockOf(t), color = colors.neutral600, fontSize = 11.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.width(38.dp).padding(top = 1.dp))
                Text(text = line, color = colors.neutral300, fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                Text(text = "✕", color = colors.neutral600, fontSize = 12.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.removeWorkNote(item, t) }.padding(horizontal = 6.dp))
            }
        }
        val submit = { if (text.isNotBlank()) { viewModel.addWorkNote(item, text); text = "" } }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF14181E)).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(12.dp)).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LineIcon(Glyph.PLUS, colors.neutral600, size = 16.dp, strokeWidth = 2f)
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(300) },
                singleLine = true,
                textStyle = TextStyle(color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                decorationBox = { inner ->
                    if (text.isEmpty()) Text(text = "Nima qilganingizni yozib qo'ying...", color = colors.neutral600, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                    inner()
                }
            )
            if (text.isNotBlank()) Text(
                text = "✓", color = colors.onAccent, fontSize = 14.sp,
                modifier = Modifier.clip(CircleShape).background(colors.accent).clickable { submit() }.padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }
    }
}
