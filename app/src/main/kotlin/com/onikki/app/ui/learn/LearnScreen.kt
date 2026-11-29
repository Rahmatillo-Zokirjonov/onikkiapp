package com.onikki.app.ui.learn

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.domain.vocab.Exercises
import com.onikki.app.domain.vocab.LessonState
import com.onikki.app.domain.vocab.PathLesson
import com.onikki.app.domain.vocab.PathUnit
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.vocabulary.rememberSpeaker

@Composable
fun LearnRoute(onBack: () -> Unit, onMath: () -> Unit = {}, onIelts: () -> Unit = {}) {
    val viewModel: LearnViewModel = viewModel()
    val home by viewModel.home.collectAsState()
    val session by viewModel.session.collectAsState()
    val hearts by viewModel.hearts.collectAsState()
    val settings by viewModel.settings.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshHearts() }
    val widgetWord by com.onikki.app.ui.widget.LearnDeepLink.requested.collectAsState()
    LaunchedEffect(widgetWord, home.isLoaded) {
        val id = widgetWord ?: return@LaunchedEffect
        if (home.isLoaded) {
            viewModel.startWordPractice(id)
            com.onikki.app.ui.widget.LearnDeepLink.consume()
        }
    }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var listeningOpen by rememberSaveable { mutableStateOf(false) }
    var verbsOpen by rememberSaveable { mutableStateOf(false) }
    var grammarOpen by rememberSaveable { mutableStateOf(false) }
    var podcastsOpen by rememberSaveable { mutableStateOf(false) }
    var speakingOpen by rememberSaveable { mutableStateOf(false) }
    var chainOpen by rememberSaveable { mutableStateOf(false) }
    var flashOpen by rememberSaveable { mutableStateOf(false) }
    var lessonOpen by rememberSaveable { mutableStateOf(false) }
    var programOpen by rememberSaveable { mutableStateOf(false) }
    var lessonDate by rememberSaveable { mutableStateOf<String?>(null) }
    // The level: the Excel programme's week when there is one, else what the words suggest.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val planNow by androidx.compose.runtime.produceState<com.onikki.app.domain.plan.StudyPlan?>(null) { value = com.onikki.app.data.local.PlanStore(ctx).load() }
    val level = planNow?.englishOn(java.time.LocalDate.now())?.week?.takeIf { it > 0 }?.let(com.onikki.app.domain.plan.DailyLesson::levelFor) ?: home.suggestedLevel
    var pairsOpen by rememberSaveable { mutableStateOf(false) }
    var familiesOpen by rememberSaveable { mutableStateOf(false) }
    val sort by viewModel.sort.collectAsState()
    val s = session
    val so = sort
    if (s == null && pairsOpen) {
        ConfusingPairsRoute(onBack = { pairsOpen = false })
    } else if (s == null && familiesOpen) {
        WordFamiliesRoute(onBack = { familiesOpen = false })
    } else if (s == null && lessonOpen) {
        DailyLessonRoute(onBack = { lessonOpen = false; lessonDate = null }, date = lessonDate?.let(java.time.LocalDate::parse))
    } else if (s == null && programOpen) {
        ProgramRoute(onBack = { programOpen = false }) { d -> lessonDate = d.toString(); lessonOpen = true }
    } else if (s == null && flashOpen) {
        FlashcardRoute(onBack = { flashOpen = false })
    } else if (s == null && chainOpen) {
        WordChainRoute(onBack = { chainOpen = false })
    } else if (s == null && speakingOpen) {
        SpeakingRoute(level, onBack = { speakingOpen = false })
    } else if (s == null && podcastsOpen) {
        PodcastRoute(level, onBack = { podcastsOpen = false })
    } else if (s == null && grammarOpen) {
        GrammarRoute(level, onBack = { grammarOpen = false })
    } else if (s == null && verbsOpen) {
        BackHandler { verbsOpen = false }
        IrregularVerbsScreen(
            home.verbs,
            onBack = { verbsOpen = false },
            onDrill = viewModel::startVerbDrill,
            onPast = { among, reverse -> viewModel.startVerbPast(reverse, among) },
            sprintBest = viewModel.sprintBest(),
            onSprintDone = viewModel::recordSprint
        )
    } else if (s == null && listeningOpen) {
        ListeningRoute(onBack = { listeningOpen = false })
    } else if (s == null && so != null) {
        BackHandler(onBack = viewModel::closeSort)
        SortScreen(so, onReveal = viewModel::revealSort, onAnswer = viewModel::sortAnswer, onRelearn = viewModel::relearnSorted, onClose = viewModel::closeSort)
    } else if (s == null && statsOpen) {
        BackHandler { statsOpen = false }
        val stats by viewModel.stats.collectAsState()
        val modes by viewModel.modeStats.collectAsState()
        LearnStatsScreen(stats, onBack = { statsOpen = false }, modes = modes)
    } else if (s == null) {
        BackHandler(onBack = onBack)
        LearnHome(home, hearts, settings, viewModel, onBack, onStats = { statsOpen = true }, onListening = { listeningOpen = true }, onVerbs = { verbsOpen = true }, onGrammar = { grammarOpen = true }, onPodcasts = { podcastsOpen = true }, onSpeaking = { speakingOpen = true }, onChain = { chainOpen = true }, onFlash = { flashOpen = true }, onLesson = { lessonOpen = true }, onProgram = { programOpen = true }, onPairs = { pairsOpen = true }, onFamilies = { familiesOpen = true }, onMath = onMath, onIelts = onIelts)
    } else {
        BackHandler(onBack = viewModel::close)
        when {
            s.outOfHearts -> OutOfHearts(hearts, canHeal = home.hardest.isNotEmpty() || home.due.isNotEmpty() || s.mistakes.isNotEmpty() || home.wordCount > 0, onHeal = viewModel::startHeal, onClose = viewModel::close)
            s.summary != null -> LessonResult(s, home.streak, onDone = viewModel::close, onPractise = viewModel::practiseMistakes)
            else -> LessonRunner(s, hearts.hearts, settings, viewModel)
        }
    }
}

// ---------------------------------------------------------------- home + path

@Composable
private fun LearnHome(
    state: LearnHomeState,
    hearts: com.onikki.app.domain.vocab.HeartState,
    settings: com.onikki.app.data.local.LearnSettings,
    viewModel: LearnViewModel,
    onBack: () -> Unit,
    onStats: () -> Unit,
    onListening: () -> Unit,
    onVerbs: () -> Unit,
    onGrammar: () -> Unit,
    onPodcasts: () -> Unit,
    onSpeaking: () -> Unit,
    onChain: () -> Unit,
    onFlash: () -> Unit,
    onLesson: () -> Unit,
    onProgram: () -> Unit,
    onPairs: () -> Unit,
    onFamilies: () -> Unit,
    onMath: () -> Unit = {},
    onIelts: () -> Unit = {}
) {
    val colors = LocalOnIkkiColors.current
    var settingsOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    val quick by com.onikki.app.ui.navigation.QuickAddLink.requested.collectAsState()
    androidx.compose.runtime.LaunchedEffect(quick) { if (com.onikki.app.ui.navigation.QuickAddLink.consume(com.onikki.app.ui.navigation.QuickAddLink.Kind.WORD)) addOpen = true }
    var unknownOpen by remember { mutableStateOf(false) }
    var overLimitFor by remember { mutableStateOf<Pair<PathLesson, String>?>(null) }
    var newOverLimit by remember { mutableStateOf(false) }
    var dictationOpen by remember { mutableStateOf(false) }
    val onStart: (PathLesson, String) -> Unit = { lesson, unit ->
        val introducesNew = lesson.words.any { it.status == com.onikki.app.data.db.entity.WordStatus.NEW }
        if (introducesNew && state.newToday >= settings.newPerDay) overLimitFor = lesson to unit else viewModel.startLesson(lesson, unit)
    }
    val onReview = viewModel::startReview
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            // A tab now: no back arrow; the title and the day at a glance, the tools on the right.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Ingliz tili", color = colors.text, style = com.onikki.app.ui.theme.OnIkkiType.screenTitle)
                    Text(
                        text = "${if (state.studiedToday) "🔥" else "🩶"} ${state.streak} kun · ⭐ ${state.todayXp} XP · ❤️ ${hearts.hearts}/${com.onikki.app.domain.vocab.Hearts.MAX}",
                        color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Box(modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onStats), contentAlignment = Alignment.Center) {
                    com.onikki.app.ui.components.LineIcon(Glyph.CHART, colors.text.muted(0.75f), size = 20.dp)
                }
                Box(modifier = Modifier.size(42.dp).clip(CircleShape).clickable { addOpen = true }, contentAlignment = Alignment.Center) {
                    com.onikki.app.ui.components.LineIcon(Glyph.PLUS, colors.accent, size = 22.dp, strokeWidth = 2.2f)
                }
                Box(modifier = Modifier.size(42.dp).clip(CircleShape).clickable { settingsOpen = true }, contentAlignment = Alignment.Center) {
                    com.onikki.app.ui.components.LineIcon(Glyph.GEAR, colors.text.muted(0.75f), size = 20.dp)
                }
            }
        }
        item {
            // "Bugungi so'zlar": today's new words against the daily limit, what waits for review.
            val shown = state.newToday.coerceAtMost(settings.newPerDay)
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface)
                    .border(androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(16.dp)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "Bugungi ${settings.newPerDay} so'z", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                    Text(text = if (state.studiedToday) "bugun mashq qilindi" else "streakni saqlang", color = colors.neutral600, fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                }
                Box(modifier = Modifier.padding(top = 12.dp).fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF21252E))) {
                    Box(modifier = Modifier.fillMaxWidth(if (settings.newPerDay > 0) shown.toFloat() / settings.newPerDay else 0f).fillMaxHeight().background(colors.accent))
                }
                Text(
                    text = "${state.newToday} / ${settings.newPerDay} o'rganildi · ${state.due.size} ta takror kutyapti",
                    color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        item {
            // 🇬🇧 Bugungi dars: the Excel programme's day — the first thing to do here.
            val context = androidx.compose.ui.platform.LocalContext.current
            val plan by androidx.compose.runtime.produceState<com.onikki.app.domain.plan.StudyPlan?>(null) { value = com.onikki.app.data.local.PlanStore(context).load() }
            val today = plan?.englishOn(java.time.LocalDate.now())
            BigAction(
                kicker = "🇬🇧 BUGUNGI DARS" + (today?.week?.takeIf { it > 0 }?.let { " · $it-HAFTA · ${com.onikki.app.domain.plan.DailyLesson.levelFor(it)}" } ?: ""),
                title = today?.grammar?.let { com.onikki.app.domain.plan.DailyLesson.topicPhrase(it) } ?: if (plan == null) "Dasturni yuklang" else "Bugun dasturda dars yo'q",
                subtitle = today?.let { "Grammatika · ${it.vocab.substringBefore(" / ")} · listening · speaking · writing · test" }
                    ?: "Excel'dagi 12 haftalik dastur bo'yicha har kunning darsi shu yerda",
                enabled = true,
                primary = true,
                onClick = onLesson
            )
        }
        item {
            val context = androidx.compose.ui.platform.LocalContext.current
            val prefs = remember { com.onikki.app.data.local.LearnPrefs(context) }
            val start = prefs.chainStart() ?: java.time.LocalDate.now()
            val today = java.time.LocalDate.now()
            val n = com.onikki.app.domain.vocab.WordChain.dayNumber(start, today)
            val chainRule = com.onikki.app.ui.learn.ChainWords.rule(prefs, start, today)
            ChainCard(
                day = n,
                newToday = if (n > 0) chainRule.newCount(n) else chainRule.perDay ?: 5,
                reached = if (n > 0) chainRule.reached(n) else 0,
                goal = prefs.chainGoal(),
                done = n in prefs.chainDone(),
                onClick = onChain
            )
        }

        item { GroupTitle("🔤 So'zlar") }
        item {
            val next = state.next
            val unitName = next?.let { n -> state.units.firstOrNull { it.deck.id == n.deckId }?.deck?.name }.orEmpty()
            BigAction(
                kicker = if (next != null) "▶ DARS YO'LI · " + unitName.uppercase() else "DARS YO'LI",
                title = next?.let { "Davom etish: ${it.title}" } ?: "Hamma lesson tugadi 🎉",
                subtitle = next?.let { l -> l.words.take(4).joinToString(", ") { it.english } + if (l.words.size > 4) "…" else "" }
                    ?: "So'z qo'shsangiz, yangi lessonlar paydo bo'ladi",
                enabled = next != null,
                primary = false
            ) { next?.let { onStart(it, unitName) } }
        }
        item {
            TileRow(
                { m -> Tile(Glyph.REPEAT, colors.accent, "Takrorlash", if (state.due.isEmpty()) "bugun yo'q" else state.due.take(3).joinToString(", ") { it.english }, state.due.size.takeIf { it > 0 }?.toString(), state.due.isNotEmpty(), m, onReview) },
                { m -> Tile(Glyph.CARD, colors.accent, "Flashcard", "Leitner qutilari", null, true, m, onFlash) }
            )
        }
        item {
            TileRow(
                { m ->
                    Tile(Glyph.SPARKLE, colors.planAccent, "Yangi so'zlar", if (state.newWords.isEmpty()) "hammasi boshlangan" else state.newWords.take(3).joinToString(", ") { it.english }, state.newWords.size.takeIf { it > 0 }?.toString(), state.newWords.isNotEmpty(), m) {
                        if (state.newToday >= settings.newPerDay) newOverLimit = true else viewModel.startNewWords()
                    }
                },
                { m -> Tile(Glyph.TARGET, colors.warmAccent, "Bilmaganlarim", if (state.unknown.isEmpty()) "xato yo'q 👏" else state.unknown.take(3).joinToString(", ") { it.english }, state.unknown.size.takeIf { it > 0 }?.toString(), state.unknown.isNotEmpty(), m, viewModel::startRelearn) }
            )
        }
        if (state.unknown.isNotEmpty() || state.unsorted.isNotEmpty()) item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.unknown.isNotEmpty()) SmallLink("📋 Bilmaganlar ro'yxati", Modifier.weight(1f)) { unknownOpen = true }
                if (state.unsorted.isNotEmpty()) SmallLink("🗂 Bilaman / Bilmayman (${state.unsorted.size})", Modifier.weight(1f), onClick = viewModel::startSort)
            }
        }
        item {
            val canSentences = state.due.isNotEmpty() || state.units.any { u -> u.lessons.any { l -> l.words.any { it.status != com.onikki.app.data.db.entity.WordStatus.NEW } } }
            TileRow(
                { m -> Tile(Glyph.PEN, colors.habitAccent, "Gap tuzish", if (canSentences) "tarjima va o'z gapingiz" else "avval so'z o'rganing", null, canSentences, m, viewModel::startSentences) },
                { m -> Tile(Glyph.BOOK, colors.planAccent, "Noto'g'ri fe'llar", if (state.verbs.isEmpty()) "fe'l yo'q" else "V1 · V2 · V3", state.verbs.size.takeIf { it > 0 }?.toString(), state.verbs.isNotEmpty(), m, onVerbs) }
            )
        }
        item {
            PracticeModes(
                hard = state.hardSpelling.size,
                hasVerbs = state.verbs.isNotEmpty(),
                onSpelling = viewModel::startSpelling,
                onHard = viewModel::startHardSpelling,
                onDictation = { dictationOpen = true },
                onVerbs = onVerbs,
                onPairs = onPairs,
                onFamilies = onFamilies
            )
        }

        item { GroupTitle("🧠 Ko'nikmalar") }
        item {
            TileRow(
                { m -> Tile(Glyph.BOOK, colors.habitAccent, "Grammatika", "48 mavzu · A1–B2", null, true, m, onGrammar) },
                { m -> Tile(Glyph.MIC, colors.noteAccent, "Speaking", "talaffuz bahosi", null, true, m, onSpeaking) }
            )
        }
        item {
            TileRow(
                { m -> Tile(Glyph.WAVE, colors.noteAccent, "Listening", "bo'sh joyni to'ldirish", null, true, m, onListening) },
                { m -> Tile(Glyph.WAVE, colors.accent, "Podkastlar", "1–3 daq · savollar", null, true, m, onPodcasts) }
            )
        }
        item {
            TileRow(
                { m -> Tile(Glyph.CALENDAR, colors.planAccent, "Dastur", "12 hafta, kunma-kun", null, true, m, onProgram) },
                { m -> Tile(Glyph.CHART, colors.noteAccent, "Statistika", "${state.totalXp} XP jami", null, true, m, onStats) }
            )
        }
        item {
            TileRow(
                { m -> Tile(Glyph.GRID, colors.habitAccent, "Xayolda hisoblash", "344 + 558 − 5547 = ?", null, true, m, onMath) },
                { m -> Tile(Glyph.WAVE, colors.planAccent, "IELTS Listening", "4 qism · aksentlar · band", null, true, m, onIelts) }
            )
        }
        if (state.units.isNotEmpty()) item { GroupTitle("📚 Dars yo'li: to'plamlar bo'yicha") }
        state.units.forEach { unit ->
            item(key = "u-${unit.deck.id}") { UnitHeader(unit) }
            items(unit.lessons, key = { "l-${it.deckId}-${it.index}" }) { lesson ->
                LessonNode(lesson, onClick = { onStart(lesson, unit.deck.name) })
            }
        }
        if (state.isLoaded && state.units.isEmpty()) {
            item { Text(text = "Hali so'z yo'q. So'z yodlash bo'limida so'z qo'shing.", color = colors.text.muted(0.6f), fontFamily = OnIkkiFontFamily) }
        }
    }

    if (settingsOpen) LearnSettingsSheet(settings, onChange = viewModel::updateSettings, onDismiss = { settingsOpen = false })
    if (unknownOpen) UnknownListSheet(state.unknown, onRemove = viewModel::removeUnknown, onStudy = viewModel::startRelearn, onDismiss = { unknownOpen = false })
    if (addOpen) AddWordsSheet(state.decks, onDismiss = { addOpen = false }, onSubmit = { target, items, level, done -> viewModel.addWords(target, items, level, done) })
    if (dictationOpen) {
        com.onikki.app.ui.components.OnIkkiSheet(title = "Diktant", onDismiss = { dictationOpen = false }) {
            Text(
                text = "So'z yoki gap o'qiladi, matn ko'rinmaydi. Eshitganingizni yozasiz — harfma-harf (gapda so'zma-so'z) tekshiriladi.",
                color = colors.text.muted(0.7f),
                fontSize = 13.sp,
                fontFamily = OnIkkiFontFamily
            )
            com.onikki.app.domain.vocab.DictationMode.entries.forEachIndexed { i, m ->
                BigButton("${'a' + i}) ${m.label}", primary = i == 0) { dictationOpen = false; viewModel.startDictation(m) }
            }
        }
    }
    if (newOverLimit) {
        com.onikki.app.ui.components.OnIkkiSheet(title = "Bugungi limit", onDismiss = { newOverLimit = false }) {
            Text(
                text = "Bugun ${state.newToday} ta yangi so'z o'rgandingiz (limit ${settings.newPerDay}). Limitni ⚙ sozlamalarda oshirish mumkin.",
                color = colors.text.muted(0.75f),
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily
            )
            if (state.due.isNotEmpty()) BigButton("Takrorlash (${state.due.size})", primary = true) { newOverLimit = false; viewModel.startReview() }
            BigButton("Baribir davom etish", primary = state.due.isEmpty()) { newOverLimit = false; viewModel.startNewWords() }
        }
    }
    overLimitFor?.let { (lesson, unit) ->
        com.onikki.app.ui.components.OnIkkiSheet(title = "Bugungi limit", onDismiss = { overLimitFor = null }) {
            Text(
                text = "Bugun ${state.newToday} ta yangi so'z o'rgandingiz (limit ${settings.newPerDay}). Ko'p yangi so'z birdan yaxshi esda qolmaydi — avval takrorlash qilish yaxshiroq.",
                color = colors.text.muted(0.75f),
                fontSize = 14.sp,
                fontFamily = OnIkkiFontFamily
            )
            if (state.due.isNotEmpty()) BigButton("Takrorlash (${state.due.size})", primary = true) { overLimitFor = null; viewModel.startReview() }
            BigButton("Baribir davom etish", primary = state.due.isEmpty()) { overLimitFor = null; viewModel.startLesson(lesson, unit) }
        }
    }
}

@Composable
private fun LearnSettingsSheet(settings: com.onikki.app.data.local.LearnSettings, onChange: ((com.onikki.app.data.local.LearnSettings) -> com.onikki.app.data.local.LearnSettings) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    com.onikki.app.ui.components.OnIkkiSheet(title = "O'rganish sozlamalari", onDismiss = onDismiss) {
        com.onikki.app.ui.components.SheetFieldLabel("Kuniga yangi so'zlar")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.onikki.app.data.local.LearnSettings.NEW_PER_DAY_OPTIONS.forEach { n ->
                androidx.compose.material3.FilterChip(selected = settings.newPerDay == n, onClick = { onChange { it.copy(newPerDay = n) } }, label = { Text("$n") })
            }
        }
        SwitchRow("Tovush", "To'g'ri / xato javobda qisqa signal", settings.sound) { on -> onChange { it.copy(sound = on) } }
        SwitchRow("Vibratsiya", "Javobdan keyin yengil titrash", settings.vibration) { on -> onChange { it.copy(vibration = on) } }
        Text(
            text = "Jon: darsda har xato bitta jon oladi. Jon tugasa — xatolarni takrorlab tiklang (har to'g'ri javob +1), yoki har 5 soatda bittadan o'zi qo'shiladi. Takrorlashda jon olinmaydi.",
            color = colors.text.muted(0.5f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
            Text(text = subtitle, color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun OutOfHearts(hearts: com.onikki.app.domain.vocab.HeartState, canHeal: Boolean, onHeal: () -> Unit, onClose: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val nextIn = com.onikki.app.domain.vocab.Hearts.nextIn(hearts, System.currentTimeMillis())
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        Text(text = "💔", fontSize = 72.sp)
        Text(text = "Jonlar tugadi", color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        Text(
            text = "Xatolarni takrorlab jonlarni tiklang — har to'g'ri javob +1 ❤️." +
                (nextIn?.let { " Yoki ${it / 3_600_000} soat ${(it / 60_000) % 60} daqiqadan keyin bitta jon o'zi qo'shiladi." } ?: ""),
            color = colors.text.muted(0.7f),
            fontSize = 15.sp,
            fontFamily = OnIkkiFontFamily,
            textAlign = TextAlign.Center
        )
        if (canHeal) BigButton("❤️ Xatolarni takrorlab tiklash", primary = true, onClick = onHeal)
        BigButton("Keyinroq", primary = !canHeal, onClick = onClose)
    }
}

/** Writes or edits a word's memory hook. */
@Composable
fun MnemonicSheet(word: com.onikki.app.data.db.entity.VocabWord, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val colors = LocalOnIkkiColors.current
    var text by remember(word.id) { mutableStateOf(word.mnemonic.orEmpty()) }
    com.onikki.app.ui.components.OnIkkiSheet(title = "Eslatma: ${word.english}", onDismiss = onDismiss) {
        Text(
            text = "O'zingizga eslab qolishga yordam beradigan narsa: so'zni bo'laklarga bo'ling, o'xshash so'z yoki rasm o'ylang. Keyingi safar xato qilsangiz, avtomatik ko'rsatiladi.",
            color = colors.text.muted(0.65f),
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily
        )
        androidx.compose.material3.OutlinedTextField(value = text, onValueChange = { text = it.take(160) }, label = { Text("Eslatma") }, modifier = Modifier.fillMaxWidth())
        BigButton("Saqlash", primary = true) { onSave(text.trim()) }
    }
}

/** The writing modes: spelling, hard words, dictation, irregular verbs. */
@Composable
private fun PracticeModes(hard: Int, hasVerbs: Boolean, onSpelling: () -> Unit, onHard: () -> Unit, onDictation: () -> Unit, onVerbs: () -> Unit, onPairs: () -> Unit, onFamilies: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "🎯 YOZISH VA ESHITISH MASHQLARI", color = colors.accent, style = OnIkkiType.kicker)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallLink("✍️ Yozilish", Modifier.weight(1f), onClick = onSpelling)
            SmallLink("🎧 Diktant", Modifier.weight(1f), onClick = onDictation)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallLink(if (hard > 0) "🧩 Qiyin so'zlar · $hard" else "🧩 Qiyin so'zlar yo'q", Modifier.weight(1f).alpha(if (hard > 0) 1f else 0.5f), onClick = { if (hard > 0) onHard() })
            if (hasVerbs) SmallLink("📘 Fe'llar: V1 → V2", Modifier.weight(1f), onClick = onVerbs)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallLink("⚖️ Chalkash juftlar", Modifier.weight(1f), onClick = onPairs)
            SmallLink("🌳 So'z oilalari", Modifier.weight(1f), onClick = onFamilies)
        }
        Text(
            text = "Qiyin so'zlar — oxirgi 7 kunda 2+ marta xato yozilganlar.",
            color = colors.text.muted(0.45f),
            fontSize = 11.sp,
            fontFamily = OnIkkiFontFamily
        )
    }
}

@Composable
private fun SmallLink(text: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 11.dp, horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatPill(icon: String, text: String, modifier: Modifier) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = icon, fontSize = 16.sp)
        Text(text = " $text", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
    }
}

/** A group heading in O'rganish. */
@Composable
private fun GroupTitle(text: String) {
    val colors = LocalOnIkkiColors.current
    Text(text = text.uppercase(), color = colors.text.muted(0.55f), style = OnIkkiType.kicker, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun BigAction(kicker: String, title: String, subtitle: String, enabled: Boolean, primary: Boolean, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val bg = if (primary && enabled) colors.accent else colors.surface
    val fg = if (primary && enabled) Color(0xFF0F1115) else colors.text
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(BorderStroke(1.dp, if (primary) Color.Transparent else colors.cardBorder), RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.6f)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = kicker, color = fg.copy(alpha = 0.7f), style = OnIkkiType.kicker)
        Text(text = title, color = fg, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        Text(text = subtitle, color = fg.copy(alpha = 0.7f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun UnitHeader(unit: PathUnit) {
    val colors = LocalOnIkkiColors.current
    Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = unit.deck.name, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
            Text(text = "${unit.done}/${unit.lessons.size}", color = colors.text.muted(0.55f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
        LinearProgressTrack(progress = unit.done / unit.lessons.size.toFloat(), trackColor = colors.neutral800, progressColor = colors.accent, height = 5.dp)
    }
}

/** A lesson on the path: zig-zag circles like a trail; locked ones are dimmed. */
@Composable
private fun LessonNode(lesson: PathLesson, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val enabled = lesson.state != LessonState.LOCKED
    val offset = when (lesson.index % 4) {
        1 -> 48.dp
        3 -> (-48).dp
        else -> 0.dp
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.padding(start = if (offset > 0.dp) offset * 2 else 0.dp, end = if (offset < 0.dp) -offset * 2 else 0.dp)
                .clip(RoundedCornerShape(40.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(6.dp)
                .alpha(if (enabled) 1f else 0.45f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(
                        when (lesson.state) {
                            LessonState.DONE -> colors.accent
                            LessonState.AVAILABLE -> colors.accent800
                            LessonState.LOCKED -> colors.neutral800
                        }
                    )
                    .border(BorderStroke(3.dp, if (lesson.state == LessonState.AVAILABLE) colors.accent else Color.Transparent), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (lesson.state) {
                        LessonState.DONE -> "✓"
                        LessonState.AVAILABLE -> "▶"
                        LessonState.LOCKED -> "🔒"
                    },
                    color = if (lesson.state == LessonState.DONE) Color(0xFF0F1115) else colors.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(modifier = Modifier.padding(start = 12.dp).width(150.dp)) {
                Text(text = lesson.title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                Text(
                    text = "${lesson.words.size} so'z" + (lesson.result?.let { " · ${it.accuracy}%" } ?: ""),
                    color = colors.text.muted(0.55f),
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
        }
    }
}

// ---------------------------------------------------------------- lesson

@Composable
private fun LessonRunner(s: LessonSession, hearts: Int, settings: com.onikki.app.data.local.LearnSettings, viewModel: LearnViewModel) {
    val colors = LocalOnIkkiColors.current
    val speaker = rememberSpeaker()
    val fx = rememberFeedbackFx()
    LaunchedEffect(s.feedback) { s.feedback?.let { fx.play(it.verdict, settings.sound, settings.vibration) } }
    val exercise = s.current ?: return
    Column(modifier = Modifier.fillMaxSize().background(colors.background).imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "✕",
                color = colors.text.muted(0.7f),
                fontSize = 22.sp,
                modifier = Modifier.clip(CircleShape).clickable(onClick = viewModel::close).padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Box(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                LinearProgressTrack(progress = s.progress, trackColor = colors.neutral800, progressColor = colors.habitAccent, height = 12.dp)
            }
            when (s.kind) {
                is SessionKind.Path -> Text(text = "❤️ $hearts", color = colors.warmAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
                SessionKind.Heal -> Text(text = "❤️ $hearts/${com.onikki.app.domain.vocab.Hearts.MAX}", color = colors.warmAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
                SessionKind.Review, SessionKind.Relearn, SessionKind.Verbs, SessionKind.Sentences, SessionKind.NewWords, is SessionKind.Practice -> Text(text = "⭐ ${s.xp}", color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            if (s.isRetry) {
                Text(
                    text = "🔁 Xato qilgan so'zingiz — yana bir bor",
                    color = colors.warmAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(10.dp)).background(colors.warmAccent.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            // Each exercise gets fresh state.
            key(s.index, exercise) {
                ExerciseView(exercise, speaker, viewModel.checkSentence) { answers -> viewModel.answer(answers) }
            }
        }
        s.feedback?.let { fb ->
            var noteOpen by remember(s.index) { mutableStateOf(false) }
            // After a miss on one word without a memory hook: offer to write one.
            val missedWord = if (fb.verdict == com.onikki.app.domain.vocab.Verdict.WRONG) viewModel.wordOf(exercise.wordIds.singleOrNull()) else null
            AnswerPanel(fb.verdict, fb.rightAnswer, onContinue = viewModel::advance, xp = fb.xp, combo = fb.combo) {
                if (missedWord != null && missedWord.mnemonic.isNullOrBlank()) {
                    Text(
                        text = "＋ Eslatma qo'shish (masalan: weather = w + eat + her)",
                        color = colors.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { noteOpen = true }.padding(vertical = 4.dp)
                    )
                }
            }
            if (noteOpen && missedWord != null) MnemonicSheet(missedWord, onDismiss = { noteOpen = false }, onSave = { viewModel.saveMnemonic(missedWord.id, it); noteOpen = false })
        }
    }
}

@Composable
private fun LessonResult(s: LessonSession, streak: Int, onDone: () -> Unit, onPractise: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val summary = s.summary ?: return
    val title = when (val k = s.kind) {
        is SessionKind.Path -> "${k.lesson.title} tugadi!"
        SessionKind.Review -> "Takrorlash tugadi!"
        SessionKind.Heal -> "Jonlar tiklandi!"
        SessionKind.Relearn -> "Bilmaganlar takrorlandi!"
        SessionKind.Verbs -> "Fe'llar mashqi tugadi!"
        SessionKind.Sentences -> "Gap tuzish tugadi!"
        SessionKind.NewWords -> "Yangi so'zlar o'rganildi!"
        is SessionKind.Practice -> "${k.title} tugadi!"
    }
    // A small celebration: the trophy pops in and the XP counts up.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (shown) 1f else 0.3f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 300f),
        label = "trophy"
    )
    val xpShown by androidx.compose.animation.core.animateIntAsState(if (shown) summary.xp else 0, androidx.compose.animation.core.tween(900), label = "xp")
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = when {
                s.kind == SessionKind.Heal -> "❤️"
                summary.accuracy == 100 -> "🌟"
                summary.accuracy >= 80 -> "🏆"
                else -> "💪"
            },
            fontSize = 72.sp,
            modifier = Modifier.padding(top = 30.dp).graphicsLayer(scaleX = scale, scaleY = scale)
        )
        Text(text = title, color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
        Text(
            text = when {
                summary.accuracy == 100 -> "Bironta ham xato yo'q — zo'r!"
                summary.accuracy >= 80 -> "Juda yaxshi natija"
                summary.accuracy >= 50 -> "Yaxshi, xatolarni takrorlab mustahkamlang"
                else -> "Qiyin bo'ldi — takrorlash yordam beradi"
            },
            color = colors.text.muted(0.65f),
            fontSize = 14.sp,
            fontFamily = OnIkkiFontFamily
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            ResultTile("Aniqlik", "${summary.accuracy}%", Modifier.weight(1f))
            ResultTile("Vaqt", "%d:%02d".format(summary.seconds / 60, summary.seconds % 60), Modifier.weight(1f))
            ResultTile("XP", "+$xpShown", Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.accent.copy(alpha = 0.12f)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "🔥", fontSize = 28.sp)
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(text = "$streak kun ketma-ket", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
                Text(
                    text = if (summary.streakExtended) "Streak bugun uzaytirildi!" else "Bugungi mashq hisobga olindi",
                    color = colors.accent,
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            if (summary.bestCombo >= 3) {
                Box(modifier = Modifier.weight(1f))
                Text(text = "eng uzun seriya: ${summary.bestCombo}", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        if (summary.relearned.isNotEmpty()) {
            Text(
                text = "🔁 ${summary.relearned.size} ta so'zni xatodan keyin to'g'ri topdingiz: " + summary.relearned.joinToString(", ") { it.english },
                color = colors.accent,
                fontSize = 13.sp,
                fontFamily = OnIkkiFontFamily,
                textAlign = TextAlign.Center
            )
        }
        if (summary.mistakes.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(text = "Xato qilingan so'zlar — Bilmaganlarimga qo'shildi", color = colors.warmAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                summary.mistakes.forEach { w ->
                    Text(text = "${w.english} — ${Exercises.primary(w.uzbek)}", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                }
            }
        }
        BigButton("Davom etish", primary = true, onClick = onDone)
        if (summary.mistakes.isNotEmpty()) BigButton("Xatolarni takrorlash", primary = false, onClick = onPractise)
    }
}

@Composable
private fun ResultTile(label: String, value: String, modifier: Modifier) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, color = colors.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        Text(text = label, color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
}

@Composable
private fun BigButton(text: String, primary: Boolean, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (primary) colors.accent else colors.surface)
            .border(BorderStroke(1.dp, if (primary) Color.Transparent else colors.cardBorder), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = if (primary) Color(0xFF0F1115) else colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
    }
}

/** Two tiles side by side, the same height. */
@Composable
private fun TileRow(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        left(Modifier.weight(1f).fillMaxHeight())
        right(Modifier.weight(1f).fillMaxHeight())
    }
}

/** A compact square-ish entry: icon, name, one line of state and an optional count. */
@Composable
private fun Tile(glyph: com.onikki.app.ui.components.Glyph, tint: androidx.compose.ui.graphics.Color, title: String, sub: String, badge: String?, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(18.dp)).background(colors.surface)
            .border(androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                com.onikki.app.ui.components.LineIcon(glyph, tint, size = 20.dp, strokeWidth = 1.8f)
            }
            Box(modifier = Modifier.weight(1f))
            badge?.let {
                Text(
                    text = it, color = colors.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accent).padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
        Text(text = title, color = if (enabled) colors.text else colors.text.muted(0.5f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, maxLines = 1)
        Text(text = sub, color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** 🔗 the chain at a glance: today's new words, the chain's length against the goal. */
@Composable
private fun ChainCard(day: Int, newToday: Int, reached: Int, goal: Int, done: Boolean, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
            .border(androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        com.onikki.app.ui.components.CircularProgressRing(
            progress = if (goal <= 0) 0f else (reached.toFloat() / goal).coerceIn(0f, 1f),
            trackColor = colors.neutral800,
            progressColor = colors.accent,
            size = 56.dp,
            strokeWidth = 6.dp
        ) { Text(text = "🔗", fontSize = 18.sp) }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = "SO'Z ZANJIRI" + if (day > 0) " · $day-KUN" else "", color = colors.accent, style = OnIkkiType.kicker)
            Text(
                text = if (day > 0) "Bugun +$newToday ta so'z" + if (done) " ✓" else "" else "Zanjirni boshlash",
                color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily
            )
            Text(text = "$reached / $goal ta so'z · tartib bilan ayting", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        Text(text = "›", color = colors.text.muted(0.5f), fontSize = 22.sp)
    }
}
