package com.onikki.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.OnIkkiApplication
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.LineIcon
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.formatFullDateUz
import com.onikki.app.ui.util.formatHmsCountdown
import com.onikki.app.ui.util.formatSom
import java.time.LocalDate

/** A flat card with the thin outline every block of the design has. */
@Composable
internal fun FlatCard(modifier: Modifier = Modifier, padding: Int = 14, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding.dp)
    ) { content() }
}

/** "Bugungi reja 3/5": the day's progress as a ring, with what's left. */
@Composable
internal fun TodayHero(done: Int, total: Int, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            val track = colors.neutral800
            val gold = colors.accent
            Canvas(modifier = Modifier.size(64.dp)) {
                val w = 7.dp.toPx()
                val inset = w / 2
                val arc = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                if (total > 0) drawArc(gold, -90f, 360f * done / total, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(text = if (total == 0) "–" else "$done/$total", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Bugungi reja", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            Text(
                text = formatFullDateUz(LocalDate.now()) + when {
                    total == 0 -> " · reja yo'q"
                    done >= total -> " · hammasi bajarildi"
                    else -> " · ${total - done} ta qoldi"
                },
                color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 3.dp)
            )
        }
    }
}

/** The next prayer in one line (the big countdown card was too tall for the top of a one-hand screen). */
@Composable
internal fun PrayerLine(state: HomeUiState) {
    val colors = LocalOnIkkiColors.current
    FlatCard(modifier = Modifier.fillMaxWidth(), padding = 12) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LineIcon(Glyph.MOON, colors.accent, size = 18.dp)
            Text(
                text = "${state.nextPrayerName} · %02d:%02d".format(state.nextPrayerTime.hour, state.nextPrayerTime.minute),
                color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f)
            )
            Text(text = formatHmsCountdown(state.secondsUntilNextPrayer.coerceAtLeast(0)), color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
        }
    }
}

@Composable
internal fun HomeSection(title: String, trailing: String? = null, onTrailing: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
            if (trailing != null) Text(
                text = trailing, color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).then(if (onTrailing != null) Modifier.clickable(onClick = onTrailing) else Modifier).padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        content()
    }
}

/** Odatlar · Qadam · Seriya — three numbers. */
@Composable
internal fun HabitTrio(state: HomeUiState, onHabits: () -> Unit, onSteps: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val steps by produceState(initialValue = -1, LocalDate.now()) {
        value = runCatching { com.onikki.app.data.local.MoveStore(context).day(LocalDate.now()).second.sumOf { it.steps } }.getOrDefault(0)
    }
    val due = state.habits.count { it.isActiveToday }
    val done = state.habits.count { it.isActiveToday && it.isDoneToday }
    val streak = state.habits.maxOfOrNull { it.currentStreak } ?: 0
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat(if (due == 0) "–" else "$done/$due", "Odatlar", colors.habitAccent, Modifier.weight(1f), onHabits)
        Stat(if (steps < 0) "…" else if (steps >= 1000) "%.1fk".format(steps / 1000.0) else "$steps", "Qadam", colors.planAccent, Modifier.weight(1f), onSteps)
        Stat("$streak", "Kun seriya", colors.accent, Modifier.weight(1f), onHabits)
    }
}

@Composable
private fun Stat(value: String, label: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    FlatCard(modifier = modifier, padding = 12, onClick = onClick) {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = value, color = tint, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
            Text(text = label, color = colors.text.muted(0.6f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Balans · So'z — the two quick cards. */
@Composable
internal fun QuickCards(state: HomeUiState, onMoney: () -> Unit, onWords: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val db = (LocalContext.current.applicationContext as OnIkkiApplication).database
    val words by remember { db.vocabWordDao().observeInPathOrder() }.collectAsState(initial = emptyList())
    val today = LocalDate.now()
    val due = words.count { com.onikki.app.domain.vocab.Srs.isDue(it, today) }
    val newCount = words.count { it.status == com.onikki.app.data.db.entity.WordStatus.NEW }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FlatCard(modifier = Modifier.weight(1f), onClick = onMoney) {
            Column {
                Text(text = "Balans", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                Text(text = formatSom(state.balance), color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                Text(text = "so'm", color = colors.habitAccent, fontSize = 11.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 2.dp))
            }
        }
        FlatCard(modifier = Modifier.weight(1f), onClick = onWords) {
            Column {
                Text(text = if (due > 0) "Takror so'z" else "Yangi so'z", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                Text(text = "${if (due > 0) due else newCount}", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 3.dp))
                Text(text = if (due > 0) "muddati keldi" else "o'rganish kutmoqda", color = colors.accent, fontSize = 11.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** 🔗 the chain as one quiet row. */
@Composable
internal fun ChainRow(onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val prefs = remember { com.onikki.app.data.local.LearnPrefs(context) }
    val today = LocalDate.now()
    val start = prefs.chainStart() ?: today
    val n = com.onikki.app.domain.vocab.WordChain.dayNumber(start, today)
    val rule = com.onikki.app.ui.learn.ChainWords.rule(prefs, start, today)
    val done = n in prefs.chainDone()
    FlatCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(colors.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                LineIcon(if (done) Glyph.CHECK else Glyph.BOOK, colors.accent, size = 18.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (n > 0) "So'z zanjiri · $n-kun" + if (done) " · bajarildi" else " · +${rule.newCount(n)} so'z" else "So'z zanjiri",
                    color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily
                )
                Text(text = "${if (n > 0) rule.reached(n) else 0} / ${prefs.chainGoal()} ta so'z · tartib bilan ayting", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
            LineIcon(Glyph.CHEVRON, colors.text.muted(0.5f), size = 18.dp, strokeWidth = 2f)
        }
    }
}
