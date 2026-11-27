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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.domain.plan.WorkLog
import com.onikki.app.domain.plan.WorkTimer
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.muted
import kotlinx.coroutines.delay

/** The clock of a running item, ticking every second while shown. */
@Composable
internal fun rememberNow(running: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        now = System.currentTimeMillis()
        while (running) { delay(1_000); now = System.currentTimeMillis() }
    }
    return now
}

internal fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

/** Short tag for the collapsed row: "⏺ 12:34" while running, "⏱ 40/60 daq" after. */
internal fun workTag(l: WorkLog?, now: Long): String? = when {
    l == null || !l.started -> null
    l.running -> "⏺ ${clock(l.elapsedMs(now))}"
    l.finished -> "⏱ ${l.minutes(now)}/${l.plannedMin} daq"
    else -> "⏸ ${l.minutes(now)} daq"
}

/** ▶ Boshlash · ⏸ Pauza · ■ Tugatish, the live time against the plan, and "✏️ Qancha qildim". */
@Composable
internal fun WorkTimerPanel(item: PlanItem, log: WorkLog?, isToday: Boolean, viewModel: TodayPlanViewModel) {
    val colors = LocalOnIkkiColors.current
    val now = rememberNow(log?.running == true)
    var typing by rememberSaveable(item.key) { mutableStateOf(false) }
    if (typing) WorkMinutesSheet(item, log, now, onDismiss = { typing = false }) { m -> viewModel.setWorkMinutes(item, m); typing = false }

    val elapsed = log?.elapsedMs(now) ?: 0L
    val planned = item.minutes
    val share = if (planned > 0) (elapsed / 60_000f / planned).coerceIn(0f, 1f) else 0f
    val tint = if (log?.running == true) colors.accent else colors.text.muted(0.6f)
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.background)
            .border(BorderStroke(1.dp, if (log?.running == true) colors.accent else colors.cardBorder), RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        log == null || !log.started -> "Boshlanmagan"
                        log.running -> "Ketmoqda"
                        log.finished -> "Tugatildi"
                        else -> "Pauzada"
                    },
                    color = colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily
                )
                Text(text = clock(elapsed), color = tint, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = "rejada", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                Text(text = "$planned daq", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                if (log?.started == true && planned > 0) Text(text = "${Math.round(elapsed / 60_000.0 * 100 / planned)}%", color = tint, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.surface)) {
            Box(modifier = Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (log?.running == true) colors.accent else colors.accent.copy(alpha = 0.5f)))
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isToday) when {
                log == null || !log.started -> TimerButton("▶ Boshlash", primary = true) { viewModel.startWork(item) }
                log.running -> {
                    TimerButton("⏸ Pauza") { viewModel.pauseWork(item) }
                    TimerButton("■ Tugatish", primary = true) { viewModel.finishWork(item) }
                }
                log.finished -> TimerButton("▶ Davom ettirish") { viewModel.startWork(item) }
                else -> {
                    TimerButton("▶ Davom", primary = true) { viewModel.startWork(item) }
                    TimerButton("■ Tugatish") { viewModel.finishWork(item) }
                }
            }
            TimerButton("✏️ Qancha qildim") { typing = true }
            if (log?.started == true && log.running.not()) TimerButton("↺ Nolga") { viewModel.resetWork(item) }
        }
    }
}

@Composable
private fun TimerButton(text: String, primary: Boolean = false, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Text(
        text = text,
        color = if (primary) colors.onAccent else colors.text,
        fontSize = 14.sp,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        fontFamily = OnIkkiFontFamily,
        modifier = Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (primary) colors.accent else Color.Transparent)
            .border(BorderStroke(1.dp, if (primary) colors.accent else colors.cardBorder), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

/** "1 soat rejada edi, 40 daqiqa qildim" — the real minutes by hand. */
@Composable
private fun WorkMinutesSheet(item: PlanItem, log: WorkLog?, now: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by remember { mutableStateOf((log?.minutes(now)?.takeIf { it > 0 } ?: item.minutes).toString()) }
    OnIkkiSheet(title = "Qancha qildingiz?", onDismiss = onDismiss) {
        Text(text = "${item.title} · rejada ${item.minutes} daq", color = LocalOnIkkiColors.current.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf(15L, 30L, 40L, 45L, 60L, 90L, 120L) + item.minutes).distinct().sorted().forEach { m ->
                FilterChip(selected = text == m.toString(), onClick = { text = m.toString() }, label = { Text("$m daq") })
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { v -> text = v.filter(Char::isDigit).take(3) },
            singleLine = true,
            label = { Text("Daqiqa") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        val m = text.toLongOrNull()
        if (m != null && item.minutes > 0) Text(
            text = "Rejaning ${Math.round(m * 100.0 / item.minutes)}% i · " + if (m >= item.minutes * WorkTimer.DONE_SHARE) "✓ bajarildi deb belgilanadi" else "½ qisman deb belgilanadi",
            color = LocalOnIkkiColors.current.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = "Saqlash", onClick = { m?.let(onSave) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

/** At the top of the day while something runs: "⏺ Grammatika 23:15 / 60 daq  ⏸ ■". */
@Composable
internal fun RunningStrip(item: PlanItem, log: WorkLog, viewModel: TodayPlanViewModel, onOpen: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val now = rememberNow(true)
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.accent.copy(alpha = 0.14f))
            .border(BorderStroke(1.dp, colors.accent), RoundedCornerShape(16.dp)).clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "⏺ ${item.title}", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, maxLines = 1)
            Text(text = "${clock(log.elapsedMs(now))} / ${item.minutes} daq", color = colors.accent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
        Text(text = "⏸", fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { viewModel.pauseWork(item) }.padding(8.dp))
        Text(text = "■", color = colors.accent, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { viewModel.finishWork(item) }.padding(8.dp))
    }
}
