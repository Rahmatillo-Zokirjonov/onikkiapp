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
import com.onikki.app.ui.components.dragSwap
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
fun TodayPlanRoute(onBack: (() -> Unit)?, onOpenChain: () -> Unit, onImmersive: (Boolean) -> Unit = {}) {
    val viewModel: TodayPlanViewModel = viewModel()
    val flashVm: FlashcardViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val flash by flashVm.session.collectAsState()
    val speaker = rememberSpeaker()
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    // An opened item, a lesson or a flashcard run take the whole screen (the Reja tabs step aside).
    androidx.compose.runtime.LaunchedEffect(sub, flash != null) { onImmersive(sub != null || flash != null) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onImmersive(false) } }
    val guide: (GuideAction) -> Unit = { action ->
        when (action) {
            GuideAction.GRAMMAR -> sub = "grammar"
            GuideAction.SPEAKING -> sub = "speaking"
            GuideAction.PODCAST -> sub = "podcast"
            GuideAction.WRITING_AI -> sub = "writing"
            GuideAction.CHAIN -> onOpenChain()
            GuideAction.VOCAB_AI -> viewModel.makeWords()
            GuideAction.FLASHCARDS -> viewModel.weekWords { flashVm.startWords(it) }
            GuideAction.TIMETABLE -> { TimetableDeepLink.request(); onBack?.invoke() }
        }
    }
    val f = flash
    when {
        f != null -> {
            BackHandler(onBack = flashVm::close)
            FlashcardScreen(f, speaker, flashVm)
        }
        sub == "grammar" -> GrammarRoute(
            LEVEL,
            onBack = { sub = null },
            openTopic = state.english?.grammar?.let { com.onikki.app.domain.grammar.GrammarLessons.match(it).firstOrNull()?.id }
        )
        sub == "speaking" -> SpeakingRoute(LEVEL, onBack = { sub = null })
        sub == "podcast" -> PodcastRoute(LEVEL, onBack = { sub = null })
        sub == "dayend" -> DayEndRoute(state.date, onBack = { sub = null })
        sub == "week" -> {
            BackHandler { sub = null }
            WeekEditorScreen(state, viewModel, onBack = { sub = null })
        }
        sub?.startsWith("item:") == true -> {
            val item = state.items.firstOrNull { it.key == sub!!.removePrefix("item:") }
            if (item == null) sub = null
            else {
                BackHandler { sub = null }
                ItemDetailScreen(item, state, viewModel, onBack = { sub = null }, onAction = guide)
            }
        }
        sub == "writing" -> {
            BackHandler { sub = null }
            WritingScreen(state, viewModel, onBack = { sub = null })
        }
        else -> {
            if (onBack != null) BackHandler(onBack = onBack)
            TodayPlanScreen(state, viewModel, onBack, onDayEnd = { sub = "dayend" }, onWeek = { sub = "week" }, onOpenItem = { sub = "item:$it" }, onAction = guide)
        }
    }
}

/** Excel-like colours per kind, readable on both themes. */
internal fun kindColor(kind: BlockKind): Color = when (kind) {
    // The design's palette: green English, blue classes, purple study, gold meals, red personal, grey rest.
    BlockKind.GRAMMAR, BlockKind.VOCAB, BlockKind.CHAIN, BlockKind.LISTEN_READ, BlockKind.WRITING, BlockKind.ENGLISH -> Color(0xFF4ADE80)
    BlockKind.CLASS -> Color(0xFF60A5FA)
    BlockKind.STUDY -> Color(0xFFA78BFA)
    BlockKind.FOOD -> Color(0xFFE3B341)
    BlockKind.PERSONAL -> Color(0xFFF87171)
    BlockKind.REST, BlockKind.SLEEP -> Color(0xFF6E7682)
}

internal fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)

internal fun span(start: LocalTime, end: LocalTime) = if (end == LocalTime.MAX) hhmm(start) else "${hhmm(start)}–${hhmm(end)}"

internal fun duration(minutes: Long): String = when {
    minutes < 60 -> "$minutes daq"
    minutes % 60 == 0L -> "${minutes / 60} soat"
    else -> "${minutes / 60} soat ${minutes % 60} daq"
}

@Composable
private fun TodayPlanScreen(s: TodayPlanState, viewModel: TodayPlanViewModel, onBack: (() -> Unit)?, onDayEnd: () -> Unit, onWeek: () -> Unit, onOpenItem: (String) -> Unit, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }
    val pick = { picker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*")) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val swapState = com.onikki.app.ui.components.rememberDragSwapState(listState)
    // Plan blocks and own tasks can change places; habits keep their own time.
    swapState.canDrop = { k -> s.items.any { it.key == k && it.habitId == null } }
    Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            // Opened from Bosh sahifa it has a back arrow; as the Reja tab's first screen it doesn't.
            val importButton: @Composable () -> Unit = {
                if (s.plan != null) PlanMenu(onWeek = onWeek, onRepeat = viewModel::repeatLastWeek, onImport = pick, onPrepare = viewModel::prepareWeek, onSettings = { settings = true })
            }
            // As the Reja tab's first screen the date row is the header (the tab bar already says "Kun").
            if (onBack != null) SubScreenHeader(title = "📋 Bugun", onBack = onBack, action = importButton)
            else if (s.loaded && s.plan != null) DateRow(s, viewModel, menu = importButton)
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
            item { ImportCard(s.importing, pick, onOwn = { viewModel.startOwnPlan(); onWeek() }) }
            return@LazyColumn
        }
        if (onBack != null) item { DateRow(s, viewModel) }
        com.onikki.app.domain.plan.WorkTimer.running(s.logs)?.let { run ->
            s.items.firstOrNull { it.key == run.key }?.let { runItem -> item { RunningStrip(runItem, run, viewModel) { onOpenItem(runItem.key) } } }
        }
        item { WeekPrepareCard(s, viewModel) }
        if (s.pending.isNotEmpty()) item { ConflictCard(s.pending, viewModel) }
        s.english?.let { e -> item { EnglishCard(e) } }
        if (s.items.isEmpty() && s.plan != null) {
            item { Text(text = "Bu kunga reja yo'q", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily) }
        }
        if (s.items.isNotEmpty()) item {
            val countable = s.items.filter { !it.free }
            val doneCount = countable.count { s.marks[it.key] == com.onikki.app.domain.plan.Mark.DONE || (it.habitId != null && it.done) }
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(text = "Vazifalar · $doneCount/${countable.size} bajarildi", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                if (s.items.size > 1) Text(text = "Bosib turib suring — vaqtlari almashadi · bosing — ochiladi", color = colors.text.muted(0.4f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        items(s.items, key = { it.key }) { item ->
            Box(
                modifier = Modifier.dragSwap(swapState, item.key, enabled = item.habitId == null) { a, b ->
                    val x = s.items.firstOrNull { it.key == a }
                    val y = s.items.firstOrNull { it.key == b }
                    if (x != null && y != null) viewModel.swap(x, y)
                }
            ) {
                ItemRow(
                    item = item,
                    s = s,
                    onOpen = { onOpenItem(item.key) },
                    onCheck = {
                        val log = s.logs[item.key]
                        when {
                            item.habitId != null -> if (!item.done) viewModel.markHabitDone(item)
                            log?.running == true -> viewModel.finishWork(item)
                            s.marks[item.key] == com.onikki.app.domain.plan.Mark.DONE -> viewModel.mark(item, null)
                            else -> viewModel.mark(item, com.onikki.app.domain.plan.Mark.DONE)
                        }
                    }
                )
            }
        }
        if (s.skippedBlocks.isNotEmpty()) item { SkippedRow(s, viewModel) }
        item { DayEndRow(evening = s.isToday && s.now.hour >= 20, onClick = onDayEnd) }
    }
    if (s.loaded && s.plan != null) com.onikki.app.ui.navigation.AddButton(
        onClick = { adding = true },
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp)
    )
    }
    if (settings) com.onikki.app.ui.components.OnIkkiSheet(title = "🔔 Reja bildirishnomalari", onDismiss = { settings = false }) {
        BlockNotifyRow(s.blockNotify, viewModel::setBlockNotify)
        MorningRow(s.morning, viewModel::setMorning)
        androidx.compose.foundation.layout.Spacer(Modifier.heightIn(min = 16.dp))
    }
    if (adding) ExtraSheet(s, onDismiss = { adding = false }, onSave = { title, start, end, level, weekly ->
        (if (weekly) viewModel.addWeeklyBlock(title, start, end, "Shaxsiy") else viewModel.addExtra(title, start, end, level))
            .also { if (it == null) adding = false }
    })
}

/** The plan's tools in one place: week editor, repeat last week, Excel, prepare the week. */
@Composable
private fun PlanMenu(onWeek: () -> Unit, onRepeat: () -> Unit, onImport: () -> Unit, onPrepare: () -> Unit, onSettings: () -> Unit) {
    var open by androidx.compose.runtime.remember { mutableStateOf(false) }
    val colors = LocalOnIkkiColors.current
    Box {
        Text(text = "⋮", color = colors.text.muted(0.75f), fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable { open = true }.padding(horizontal = 12.dp, vertical = 2.dp))
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            androidx.compose.material3.DropdownMenuItem(text = { Text("🗓 Haftalik reja (tahrirlash)") }, onClick = { open = false; onWeek() })
            androidx.compose.material3.DropdownMenuItem(text = { Text("↻ O'tgan haftani takrorlash") }, onClick = { open = false; onRepeat() })
            androidx.compose.material3.DropdownMenuItem(text = { Text("✨ Haftani tayyorlash (AI)") }, onClick = { open = false; onPrepare() })
            androidx.compose.material3.DropdownMenuItem(text = { Text("📥 Excel'dan qayta yuklash") }, onClick = { open = false; onImport() })
            androidx.compose.material3.DropdownMenuItem(text = { Text("🔔 Bildirishnomalar") }, onClick = { open = false; onSettings() })
        }
    }
}

@Composable
private fun ImportCard(importing: Boolean, onPick: () -> Unit, onOwn: () -> Unit) {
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
        OnIkkiButton(text = "✍️ Rejani o'zim tuzaman", onClick = onOwn, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
    }
}

@Composable
private fun DateRow(s: TodayPlanState, viewModel: TodayPlanViewModel, menu: (@Composable () -> Unit)? = null) {
    val colors = LocalOnIkkiColors.current
    val today = java.time.LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-1L to "Kecha", 0L to "Bugun", 1L to "Ertaga").forEach { (d, label) ->
                val on = s.date == today.plusDays(d)
                Text(
                    text = label,
                    color = if (on) colors.onAccent else colors.text.muted(0.65f),
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                        .background(if (on) colors.accent else colors.surface)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, if (on) colors.accent else colors.cardBorder), RoundedCornerShape(20.dp))
                        .clickable { viewModel.shiftDay(java.time.temporal.ChronoUnit.DAYS.between(s.date, today.plusDays(d))) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            Box(modifier = Modifier.weight(1f))
            menu?.invoke()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "‹", color = colors.text.muted(0.6f), fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.shiftDay(-1) }.padding(horizontal = 8.dp))
            Text(
                text = listOfNotNull(
                    "${weekdayNameUz(s.date.dayOfWeek)}, ${s.date.dayOfMonth}-${monthNameUz(s.date.monthValue)}",
                    s.english?.week?.takeIf { it > 0 }?.let { "ingliz: $it-hafta" }
                ).joinToString(" · "),
                color = colors.text.muted(0.6f),
                fontSize = 12.sp,
                fontFamily = OnIkkiFontFamily,
                modifier = Modifier.weight(1f)
            )
            Text(text = "›", color = colors.text.muted(0.6f), fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.shiftDay(1) }.padding(horizontal = 8.dp))
        }
    }
}

/** "Kun yakuni" as in the design: a quiet row, gold in the evening. */
@Composable
private fun DayEndRow(evening: Boolean, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(colors.surface)
            .border(androidx.compose.foundation.BorderStroke(1.dp, if (evening) colors.accent else colors.cardBorder), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        com.onikki.app.ui.components.LineIcon(com.onikki.app.ui.components.Glyph.MOON, colors.noteAccent, size = 20.dp, strokeWidth = 1.8f)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Kun yakuni", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            Text(text = "Belgilash, ingliz testi va natijalar", color = colors.text.muted(0.6f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        }
        com.onikki.app.ui.components.LineIcon(com.onikki.app.ui.components.Glyph.CHEVRON, colors.text.muted(0.6f), size = 18.dp, strokeWidth = 2f)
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
internal fun WritingScreen(s: TodayPlanState, viewModel: TodayPlanViewModel, onBack: () -> Unit) {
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
