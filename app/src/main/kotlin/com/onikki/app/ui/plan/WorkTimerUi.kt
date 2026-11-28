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
    val running = log?.running == true
    // "Sarflangan vaqt": the clock in the middle, the main button wide under it (as in the design).
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, if (running) colors.accent else colors.cardBorder), RoundedCornerShape(18.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = when {
                log == null || !log.started -> "Sarflangan vaqt · boshlanmagan"
                running -> "Sarflangan vaqt · ketmoqda"
                log.finished -> "Sarflangan vaqt · tugatildi"
                else -> "Sarflangan vaqt · pauzada"
            },
            color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily
        )
        Text(
            text = clock(elapsed),
            color = if (running) colors.accent else colors.text,
            fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = OnIkkiFontFamily,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = "rejada $planned daq" + if (log?.started == true && planned > 0) " · ${Math.round(elapsed / 60_000.0 * 100 / planned)}%" else "",
            color = colors.neutral600, fontSize = 12.sp, fontFamily = OnIkkiFontFamily
        )
        Box(modifier = Modifier.padding(vertical = 10.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(colors.background)) {
            Box(modifier = Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (running) colors.accent else colors.accent.copy(alpha = 0.5f)))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isToday) {
                val (label, act) = when {
                    log == null || !log.started -> "▶  Boshlash" to { viewModel.startWork(item) }
                    running -> "⏸  To'xtatish" to { viewModel.pauseWork(item) }
                    log.finished -> "▶  Davom ettirish" to { viewModel.startWork(item) }
                    else -> "▶  Davom" to { viewModel.startWork(item) }
                }
                TimerButton(label, primary = true, modifier = Modifier.weight(1f), onClick = act)
                if (log != null && log.started && !log.finished) TimerButton("■", onClick = { viewModel.finishWork(item) })
            }
            TimerButton("✏️", modifier = if (isToday) Modifier else Modifier.weight(1f), onClick = { typing = true })
            if (log?.started == true && !running) TimerButton("↺", onClick = { viewModel.resetWork(item) })
        }
        Text(text = "■ tugatish · ✏️ qancha qildim · ↺ nolga", color = colors.neutral600, fontSize = 10.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun TimerButton(text: String, primary: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Text(
        text = text,
        color = if (primary) colors.onAccent else colors.text,
        fontSize = 14.sp,
        fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal,
        fontFamily = OnIkkiFontFamily,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(13.dp))
            .background(if (primary) colors.accent else Color(0xFF21252E))
            .border(BorderStroke(1.dp, if (primary) colors.accent else colors.cardBorder), RoundedCornerShape(13.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp)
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
