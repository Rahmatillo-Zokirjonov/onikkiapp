package com.onikki.app.ui.plan

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.domain.plan.BlockGuide
import com.onikki.app.domain.plan.BlockKind
import com.onikki.app.domain.plan.DayBlock
import com.onikki.app.domain.plan.EnglishDay
import com.onikki.app.domain.plan.GuideAction
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.learn.FlashcardScreen
import com.onikki.app.ui.learn.FlashcardViewModel
import com.onikki.app.ui.learn.GrammarRoute
import com.onikki.app.ui.learn.PodcastRoute
import com.onikki.app.ui.learn.SpeakingRoute
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.timetable.TimetableDeepLink
import com.onikki.app.ui.util.monthNameUz
import com.onikki.app.ui.util.weekdayNameUz
import com.onikki.app.ui.vocabulary.rememberSpeaker
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private const val LEVEL = "A2"

/** Bosh sahifa → 📋 Bugun: the day from the imported Excel plan, each block explained. */
@Composable
fun TodayPlanRoute(onBack: () -> Unit, onOpenChain: () -> Unit) {
    val viewModel: TodayPlanViewModel = viewModel()
    val flashVm: FlashcardViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val flash by flashVm.session.collectAsState()
    val speaker = rememberSpeaker()
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val f = flash
    when {
        f != null -> {
            BackHandler(onBack = flashVm::close)
            FlashcardScreen(f, speaker, flashVm)
        }
        sub == "grammar" -> GrammarRoute(LEVEL, onBack = { sub = null })
        sub == "speaking" -> SpeakingRoute(LEVEL, onBack = { sub = null })
        sub == "podcast" -> PodcastRoute(LEVEL, onBack = { sub = null })
        sub == "writing" -> {
            BackHandler { sub = null }
            WritingScreen(state, viewModel, onBack = { sub = null })
        }
        else -> {
            BackHandler(onBack = onBack)
            TodayPlanScreen(state, viewModel, onBack) { action ->
                when (action) {
                    GuideAction.GRAMMAR -> sub = "grammar"
                    GuideAction.SPEAKING -> sub = "speaking"
                    GuideAction.PODCAST -> sub = "podcast"
                    GuideAction.WRITING_AI -> sub = "writing"
                    GuideAction.CHAIN -> onOpenChain()
                    GuideAction.VOCAB_AI -> viewModel.makeWords()
                    GuideAction.FLASHCARDS -> viewModel.weekWords { flashVm.startWords(it) }
                    GuideAction.TIMETABLE -> { TimetableDeepLink.request(); onBack() }
                }
            }
        }
    }
}

/** Excel-like colours per kind, readable on both themes. */
internal fun kindColor(kind: BlockKind): Color = when (kind) {
    BlockKind.GRAMMAR, BlockKind.VOCAB, BlockKind.CHAIN, BlockKind.LISTEN_READ, BlockKind.WRITING, BlockKind.ENGLISH -> Color(0xFF4CAF50)
    BlockKind.CLASS -> Color(0xFF5B9BD5)
    BlockKind.STUDY -> Color(0xFF8BC34A)
    BlockKind.FOOD -> Color(0xFFE0B000)
    BlockKind.PERSONAL -> Color(0xFFE88D8D)
    BlockKind.REST, BlockKind.SLEEP -> Color(0xFF9E9E9E)
}

internal fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

internal fun span(b: DayBlock) = if (b.end == LocalTime.MAX) hhmm(b.start) else "${hhmm(b.start)}–${hhmm(b.end)}"

internal fun duration(minutes: Long): String = when {
    minutes < 60 -> "$minutes daq"
    minutes % 60 == 0L -> "${minutes / 60} soat"
    else -> "${minutes / 60} soat ${minutes % 60} daq"
}

@Composable
private fun TodayPlanScreen(s: TodayPlanState, viewModel: TodayPlanViewModel, onBack: () -> Unit, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }
    val pick = { picker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*")) }
    var open by rememberSaveable(s.date) { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SubScreenHeader(title = "📋 Bugun", onBack = onBack) {
                if (s.plan != null) Text(text = "📥", fontSize = 19.sp, modifier = Modifier.clip(CircleShape).clickable(onClick = pick).padding(8.dp))
            }
        }
        s.message?.let { m ->
            item {
                Text(
                    text = m,
                    color = if (m.startsWith("✓")) colors.accent else colors.warmAccent,
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).clickable(onClick = viewModel::dismissMessage).padding(12.dp)
                )
            }
        }
        if (s.loaded && s.plan == null) {
            item { ImportCard(s.importing, pick) }
            return@LazyColumn
        }
        item { DateRow(s, viewModel) }
        if (s.isToday) item { NowCard(s) { open = it.key() } }
        s.english?.let { e -> item { EnglishCard(e) } }
        if (s.blocks.isEmpty() && s.plan != null) {
            item { Text(text = "Bu kunga reja yo'q", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily) }
        }
        items(s.blocks, key = { it.key() }) { b ->
            BlockRow(
                b = b,
                s = s,
                open = open == b.key(),
                onToggle = { open = if (open == b.key()) null else b.key() },
                onAction = onAction
            )
        }
        item { MorningRow(s.morning, viewModel::setMorning) }
    }
}

private fun DayBlock.key() = "${hhmm(start)}-${block.title}"

@Composable
private fun ImportCard(importing: Boolean, onPick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.heroBorder), RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "Rejangizni ilovaga yuklang", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        Text(
            text = "Excel faylingizni (masalan study_skills.xlsx) tanlang. Ilova \"Kunlik reja\" (haftalik kun tartibi) va \"Ingliz kunlik dastur\" (har kunning grammatika, lug'at, listening, speaking, writing topshirig'i) varaqlarini o'qiydi. Excel'ni o'zgartirsangiz — qayta yuklaysiz.",
            color = colors.text.muted(0.6f),
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = if (importing) "Yuklanmoqda…" else "📥 Excel rejani yuklash", onClick = onPick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
    }
}

@Composable
private fun DateRow(s: TodayPlanState, viewModel: TodayPlanViewModel) {
    val colors = LocalOnIkkiColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = "‹", color = colors.accent, fontSize = 26.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.shiftDay(-1) }.padding(horizontal = 12.dp))
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${weekdayNameUz(s.date.dayOfWeek)}, ${s.date.dayOfMonth}-${monthNameUz(s.date.monthValue)}",
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OnIkkiFontFamily
            )
            Text(
                text = listOfNotNull(
                    if (s.isToday) "bugun" else null,
                    s.english?.week?.takeIf { it > 0 }?.let { "ingliz dasturi: $it-hafta" }
                ).joinToString(" · ").ifEmpty { "bugunga qaytish" },
                color = colors.text.muted(0.5f),
                fontSize = 12.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.clickable(enabled = !s.isToday, onClick = viewModel::today)
            )
        }
        Text(text = "›", color = colors.accent, fontSize = 26.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.shiftDay(1) }.padding(horizontal = 12.dp))
    }
}

/** Big card: the block on now (how long is left) or the next one (how soon). */
@Composable
private fun NowCard(s: TodayPlanState, onOpen: (DayBlock) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val cur = s.current
    val next = s.next
    val b = cur ?: next
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface)
            .border(BorderStroke(1.5.dp, b?.let { kindColor(it.block.kind) } ?: colors.heroBorder), RoundedCornerShape(22.dp))
            .clickable(enabled = b != null) { b?.let(onOpen) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (b == null) {
            Text(text = "BUGUNGI REJA TUGADI", color = colors.accent, style = OnIkkiType.kicker)
            Text(text = "Yaxshi dam oling 🌙", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            return@Column
        }
        val guide = BlockGuide.explain(b, s.english, s.plan?.tips.orEmpty())
        if (cur != null) {
            val left = ChronoUnit.MINUTES.between(s.now, cur.end).coerceAtLeast(0)
            Text(text = "HOZIR · ${span(cur)} · ${duration(left)} qoldi", color = kindColor(cur.block.kind), style = OnIkkiType.kicker)
        } else {
            val until = ChronoUnit.MINUTES.between(s.now, b.start).coerceAtLeast(0)
            Text(text = "KEYINGI · ${hhmm(b.start)} da · ${duration(until)}dan keyin", color = kindColor(b.block.kind), style = OnIkkiType.kicker)
        }
        Text(text = "${b.block.kind.icon} ${b.block.title}", color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        if (guide.headline != b.block.title) Text(text = guide.headline, color = colors.text.muted(0.7f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        if (cur != null) LinearProgressTrack(
            progress = (ChronoUnit.MINUTES.between(cur.start, s.now).toFloat() / cur.minutes.coerceAtLeast(1)).coerceIn(0f, 1f),
            trackColor = colors.neutral800,
            progressColor = kindColor(cur.block.kind),
            height = 6.dp
        )
        if (cur != null && next != null) Text(text = "Keyin: ${hhmm(next.start)} — ${next.block.title}", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        Text(text = "Bosing — nima qilishni ko'rsataman", color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
}

/** The day's English programme in one place. */
@Composable
private fun EnglishCard(e: EnglishDay) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = "🇬🇧 BUGUNGI INGLIZ DASTURI", color = colors.accent, style = OnIkkiType.kicker)
        listOf(
            "📘 Grammatika" to e.grammar,
            "📗 Lug'at" to e.vocab,
            "🎧 Listening" to e.listening,
            "📖 Reading" to e.reading,
            "🗣 Speaking" to e.speaking,
            "✍️ Writing" to e.writing
        ).filter { it.second.isNotBlank() }.forEach { (label, text) ->
            Column {
                Text(text = label, color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                Text(text = text, color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
            }
        }
    }
}

@Composable
private fun BlockRow(b: DayBlock, s: TodayPlanState, open: Boolean, onToggle: () -> Unit, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val tint = kindColor(b.block.kind)
    val past = s.isToday && !b.end.isAfter(s.now)
    val now = s.isToday && b.isNow(s.now)
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (now) tint.copy(alpha = 0.14f) else colors.surface)
            .border(BorderStroke(1.dp, if (now || open) tint else colors.cardBorder), RoundedCornerShape(16.dp))
    ) {
        Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(tint.copy(alpha = if (past) 0.35f else 1f)))
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(text = span(b) + if (now) "  · hozir" else "", color = if (now) tint else colors.text.muted(if (past) 0.35f else 0.55f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                Text(text = "${b.block.kind.icon} ${b.block.title}", color = colors.text.muted(if (past) 0.45f else 1f), fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
            }
            Text(text = if (open) "▲" else "▼", color = colors.text.muted(0.35f), fontSize = 11.sp)
        }
        if (open) GuideView(b, s, onAction)
    }
}

/** A block's explanation: today's topic, the steps, links and what the app can open. */
@Composable
private fun GuideView(b: DayBlock, s: TodayPlanState, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val guide = BlockGuide.explain(b, s.english, s.plan?.tips.orEmpty())
    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "⏱ ${duration(b.minutes)}", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        if (guide.headline != b.block.title) {
            Text(text = guide.headline, color = kindColor(b.block.kind), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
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
}

@Composable
private fun MorningRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).clickable { onChange(!on) }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "🔔 Ertalab 6:00 da bugungi reja", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
            Text(text = "Bugungi mavzular bitta bildirishnomada", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** The day's writing: the task, the text and the AI's feedback. */
@Composable
private fun WritingScreen(s: TodayPlanState, viewModel: TodayPlanViewModel, onBack: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SubScreenHeader(title = "✍️ Writing", onBack = onBack)
        Text(
            text = s.english?.writing?.ifBlank { null } ?: "Bugungi mavzu va so'zlar bilan 8–10 gap yozing",
            color = colors.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(14.dp)
        )
        OutlinedTextField(
            value = s.writing,
            onValueChange = viewModel::typeWriting,
            minLines = 8,
            placeholder = { Text("Shu yerga inglizcha yozing…") },
            modifier = Modifier.fillMaxWidth()
        )
        val words = s.writing.split(Regex("\\s+")).count { it.isNotBlank() }
        Text(text = "$words ta so'z · yozganingiz o'zi saqlanadi", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        OnIkkiButton(text = if (s.checking) "AI tekshiryapti…" else "AI bilan tekshirish", onClick = viewModel::checkWriting, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
        s.writingError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
        s.feedback?.let {
            Text(
                text = it,
                color = colors.text,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(14.dp)
            )
        }
    }
}
