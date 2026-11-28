package com.onikki.app.ui.plan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.domain.plan.DayResult
import com.onikki.app.domain.plan.Mark
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.domain.plan.TestSection
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.weekdayAbbrUz
import java.time.LocalDate

/** 🌙 Kun yakuni for [date]: marks, the English test, the week. */
@Composable
fun DayEndRoute(date: LocalDate, onBack: () -> Unit) {
    val viewModel: DayEndViewModel = viewModel()
    val s by viewModel.state.collectAsState()
    LaunchedEffect(date) { viewModel.load(date) }
    val t = s.test
    if (t != null) {
        BackHandler(onBack = viewModel::closeTest)
        if (t.finished) TestResult(s, viewModel) else TestScreen(t, viewModel)
        return
    }
    BackHandler(onBack = onBack)
    val colors = LocalOnIkkiColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SubScreenHeader(title = "🌙 Kun yakuni", onBack = onBack) }
        item { SummaryCard(s) }
        item { TestCard(s, viewModel) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "BLOKLARNI BELGILANG", color = colors.text.muted(0.55f), style = OnIkkiType.kicker, modifier = Modifier.weight(1f))
                if (s.unmarked > 0) Text(
                    text = "Qolganlari ✓",
                    color = colors.accent,
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = viewModel::markRestDone).padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        if (s.items.isEmpty()) item { Text(text = "Bu kunga belgilanadigan blok yo'q", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily) }
        items(s.items, key = { it.key }) { item ->
            var asking by androidx.compose.runtime.saveable.rememberSaveable(item.key) { androidx.compose.runtime.mutableStateOf(false) }
            if (asking) MissReasonSheet(item.title, s.reasons[item.key], onDismiss = { asking = false }) { r -> viewModel.markMissed(item, r); asking = false }
            MarkRow(item, s.marks[item.key], workTag(s.logs[item.key], System.currentTimeMillis()), s.reasons[item.key]) { m ->
                // ✗ asks why (pressing it again on a missed one clears it).
                if (m == Mark.MISSED && s.marks[item.key] != Mark.MISSED) asking = true else viewModel.mark(item, m)
            }
        }
        if (s.topReasons.isNotEmpty()) item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = "✗ SHU HAFTA KO'PROQ NIMA XALAQIT BERDI", color = colors.warmAccent, style = OnIkkiType.kicker)
                s.topReasons.forEach { (r, n) -> Text(text = "$r — $n marta", color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
            }
        }
        item { WeekChart(s.history) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).clickable { viewModel.setEvening(!s.evening) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "🔔 Kechqurun 22:15 da \"Kun yakuni\"", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
                    Text(text = "Belgilash va testni eslatadi", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                }
                Switch(checked = s.evening, onCheckedChange = viewModel::setEvening)
            }
        }
    }
}

@Composable
private fun SummaryCard(s: DayEndState) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.heroBorder), RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "${s.date.dayOfMonth}-${com.onikki.app.ui.util.monthNameUz(s.date.monthValue)}".uppercase(), color = colors.accent, style = OnIkkiType.kicker)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigNumber("Reja bajarildi", s.percent, Modifier.weight(1f))
            BigNumber("Ingliz bloklari", s.englishPercent, Modifier.weight(1f))
            BigNumber("O'zlashtirish", s.score?.first, Modifier.weight(1f))
        }
        val (planned, real) = com.onikki.app.domain.plan.WorkTimer.totals(s.logs.values, System.currentTimeMillis())
        if (planned > 0 || real > 0) Text(
            text = "⏱ Vaqt bilan qilingan ishlar: rejada ${duration(planned)} · haqiqatda ${duration(real)}" + if (planned > 0) " (${Math.round(real * 100.0 / planned)}%)" else "",
            color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily
        )
        if (s.unmarked > 0) Text(text = "${s.unmarked} ta blok hali belgilanmagan", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
}

@Composable
private fun BigNumber(label: String, value: Int?, modifier: Modifier) {
    val colors = LocalOnIkkiColors.current
    Column(modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.background).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value?.let { "$it%" } ?: "—",
            color = when {
                value == null -> colors.text.muted(0.4f)
                value >= 80 -> colors.accent
                value >= 50 -> colors.habitAccent
                else -> colors.warmAccent
            },
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = OnIkkiFontFamily
        )
        Text(text = label, color = colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TestCard(s: DayEndState, viewModel: DayEndViewModel) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "🇬🇧 BUGUNGI INGLIZ TESTI", color = colors.accent, style = OnIkkiType.kicker)
        Text(
            text = "Bugungi 20 so'zdan, zanjirning yangi so'zlaridan va bugungi grammatika mavzusidan savollar. Natija — necha foiz o'zlashtirganingiz.",
            color = colors.text.muted(0.6f),
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily
        )
        s.score?.let { (overall, per) ->
            if (overall != null) Text(text = "Oxirgi natija: $overall%" + per.entries.joinToString("") { (k, v) -> " · ${k.icon} $v%" }, color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        }
        s.testError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
        OnIkkiButton(
            text = if (s.testLoading) "Test tayyorlanmoqda…" else if (s.score?.first != null) "Testni qayta ishlash" else "Testni boshlash",
            onClick = viewModel::startTest,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        )
    }
}

@Composable
private fun MarkRow(item: PlanItem, mark: Mark?, worked: String?, reason: String?, onMark: (Mark) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(itemColor(item)))
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(text = span(item.start, item.end) + (worked?.let { "  · $it" } ?: ""), color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
            Text(text = "${itemIcon(item)} ${item.title}", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, maxLines = 2)
            reason?.takeIf { mark == Mark.MISSED }?.let { Text(text = "✗ $it", color = colors.warmAccent, fontSize = 11.sp, fontFamily = OnIkkiFontFamily, maxLines = 1) }
        }
        Mark.entries.forEach { m ->
            val on = mark == m
            val tint = when (m) { Mark.DONE -> colors.accent; Mark.PARTIAL -> colors.habitAccent; Mark.MISSED -> colors.warmAccent }
            Box(
                modifier = Modifier.padding(start = 6.dp).clip(CircleShape).background(if (on) tint else colors.background)
                    .border(BorderStroke(1.dp, tint.copy(alpha = if (on) 1f else 0.5f)), CircleShape).clickable { onMark(m) }.padding(horizontal = 11.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = m.icon, color = if (on) colors.background else tint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The last 7 days: plan done (bar) and English learned (dot). */
@Composable
private fun WeekChart(history: List<DayResult>) {
    val colors = LocalOnIkkiColors.current
    if (history.all { it.done == null && it.test == null }) return
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "HAFTA", color = colors.text.muted(0.55f), style = OnIkkiType.kicker)
        Row(modifier = Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            history.forEach { r ->
                Column(modifier = Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(text = r.test?.let { "$it%" } ?: "", color = colors.habitAccent, fontSize = 9.sp, fontFamily = OnIkkiFontFamily)
                    Box(
                        modifier = Modifier.fillMaxWidth().height((80 * (r.done ?: 0) / 100).coerceAtLeast(2).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (r.done == null) colors.neutral800 else colors.accent)
                    )
                    Text(text = weekdayAbbrUz(r.date.dayOfWeek), color = colors.text.muted(0.5f), fontSize = 10.sp, fontFamily = OnIkkiFontFamily)
                }
            }
        }
        Text(text = "Ustun — reja bajarilishi · raqam — ingliz testi", color = colors.text.muted(0.45f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        val done = history.mapNotNull { it.done }
        val test = history.mapNotNull { it.test }
        Text(
            text = listOfNotNull(
                done.takeIf { it.isNotEmpty() }?.let { "o'rtacha bajarilish ${it.average().toInt()}%" },
                test.takeIf { it.isNotEmpty() }?.let { "o'rtacha o'zlashtirish ${it.average().toInt()}%" }
            ).joinToString(" · "),
            color = colors.text,
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily
        )
    }
}

@Composable
private fun TestScreen(t: TestRun, viewModel: DayEndViewModel) {
    val colors = LocalOnIkkiColors.current
    val q = t.shown ?: return
    Column(modifier = Modifier.fillMaxSize().background(colors.background).imePadding()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = "✕", color = colors.text.muted(0.7f), fontSize = 22.sp, modifier = Modifier.clip(CircleShape).clickable(onClick = viewModel::closeTest).padding(horizontal = 10.dp, vertical = 4.dp))
            Text(text = "${q.section.icon} ${q.section.label} · ${minOf(t.index + if (t.given == null) 1 else 0, t.questions.size)}/${t.questions.size}", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f).padding(start = 6.dp))
            Text(text = "✓ ${t.results.count { it.second }}", color = colors.accent, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
        }
        LinearProgressTrack(progress = t.index / t.questions.size.toFloat(), trackColor = colors.neutral800, progressColor = colors.accent, height = 6.dp, modifier = Modifier.padding(horizontal = 18.dp))
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            t.note?.takeIf { t.index == 0 }?.let { Text(text = it, color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily) }
            Text(text = q.prompt, color = colors.text, fontSize = if (q.section == TestSection.GRAMMAR) 19.sp else 26.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            q.hint?.let { Text(text = it, color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
            val given = t.given
            if (q.typed) {
                OutlinedTextField(
                    value = if (given != null) given else t.input,
                    onValueChange = viewModel::type,
                    singleLine = true,
                    enabled = given == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (given == null) viewModel.answer(t.input) else viewModel.nextQuestion() }),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                q.options.forEach { o ->
                    val right = given != null && o == q.answer
                    val wrong = given != null && o == given && o != q.answer
                    val tint = if (right) colors.accent else if (wrong) colors.warmAccent else colors.cardBorder
                    Text(
                        text = o + if (right) "  ✓" else if (wrong) "  ✗" else "",
                        color = colors.text,
                        fontSize = 16.sp,
                        fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (right || wrong) tint.copy(alpha = 0.14f) else colors.surface)
                            .border(BorderStroke(1.5.dp, tint), RoundedCornerShape(14.dp)).clickable(enabled = given == null) { viewModel.answer(o) }.padding(14.dp)
                    )
                }
            }
            t.lastRight?.let { ok ->
                Text(
                    text = if (ok) "✓ To'g'ri" else "✗ To'g'risi: ${q.answer}",
                    color = if (ok) colors.accent else colors.warmAccent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OnIkkiFontFamily
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth().background(colors.surface).padding(16.dp)) {
            if (t.given == null) {
                if (q.typed) OnIkkiButton(text = "Tekshirish", onClick = { viewModel.answer(t.input) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
            } else OnIkkiButton(text = if (t.index >= t.questions.size) "Natija" else "Keyingi", onClick = viewModel::nextQuestion, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
        }
    }
}

@Composable
private fun TestResult(s: DayEndState, viewModel: DayEndViewModel) {
    val colors = LocalOnIkkiColors.current
    val t = s.test ?: return
    val (overall, per) = s.score ?: (null to emptyMap())
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val p = overall ?: 0
        Text(text = if (p >= 85) "🌟" else if (p >= 60) "👍" else "💪", fontSize = 64.sp, modifier = Modifier.padding(top = 28.dp))
        Text(text = "Bugun $p% o'zlashtirdingiz", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        Text(text = "${t.questions.size} ta savoldan ${t.results.count { it.second }} tasi to'g'ri", color = colors.text.muted(0.6f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        per.forEach { (section, v) ->
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = "${section.icon} ${section.label}: $v%", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
                LinearProgressTrack(progress = v / 100f, trackColor = colors.neutral800, progressColor = if (v >= 80) colors.accent else if (v >= 50) colors.habitAccent else colors.warmAccent, height = 6.dp)
            }
        }
        val missed = t.results.filter { !it.second }
        if (missed.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(text = "Xato qilinganlar (so'zlar flashcard'da birinchi qutiga tushdi)", color = colors.warmAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                missed.forEach { (q, _) -> Text(text = "• ${q.prompt} → ${q.answer}", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily) }
            }
        }
        OnIkkiButton(text = "Tayyor", onClick = viewModel::closeTest, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp))
        OnIkkiButton(text = "Qayta ishlash", onClick = viewModel::startTest, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp))
    }
}
