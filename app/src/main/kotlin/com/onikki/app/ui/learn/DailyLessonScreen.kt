package com.onikki.app.ui.learn

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.data.local.PlanStore
import com.onikki.app.domain.grammar.GrammarLessons
import com.onikki.app.domain.plan.BlockGuide
import com.onikki.app.domain.plan.DailyLesson
import com.onikki.app.domain.plan.LessonStep
import com.onikki.app.domain.plan.PackSection
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.plan.DayEndRoute
import com.onikki.app.ui.plan.TodayPlanState
import com.onikki.app.ui.plan.TodayPlanViewModel
import com.onikki.app.ui.plan.WritingScreen
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.monthNameUz
import com.onikki.app.ui.util.weekdayNameUz
import com.onikki.app.ui.vocabulary.rememberSpeaker

/**
 * O'rganish → "🇬🇧 Bugungi dars": the Excel programme's day as one path — grammar, words, listening,
 * reading, speaking, writing, test — each step with exactly that day's task and what helps with it.
 */
@Composable
fun DailyLessonRoute(onBack: () -> Unit, date: java.time.LocalDate? = null) {
    val viewModel: TodayPlanViewModel = viewModel()
    val flashVm: FlashcardViewModel = viewModel()
    val s by viewModel.state.collectAsState()
    val flash by flashVm.session.collectAsState()
    val context = LocalContext.current
    val store = remember { PlanStore(context) }
    var done by remember(s.date) { mutableStateOf(store.lessonDone(s.date)) }
    var step by rememberSaveable { mutableStateOf<LessonStep?>(null) }
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val speaker = rememberSpeaker()
    val level = DailyLesson.levelFor(s.english?.week ?: 0)
    val words = s.words.map { it.english }
    LaunchedEffect(date) { viewModel.reload(date ?: java.time.LocalDate.now()) }
    // The evening test counts once it was taken.
    val testTaken = store.result(s.date).test != null
    val finished = done + if (testTaken) setOf(LessonStep.TEST) else emptySet()
    val setDone = { st: LessonStep, on: Boolean ->
        done = if (on) done + st else done - st
        store.setLessonDone(s.date, done)
    }
    val f = flash
    when {
        f != null -> {
            BackHandler(onBack = flashVm::close)
            FlashcardScreen(f, speaker, flashVm)
        }
        sub == "grammar" -> GrammarRoute(level, onBack = { sub = null }, openTopic = s.english?.grammar?.let { GrammarLessons.match(it).firstOrNull()?.id })
        sub == "podcast" -> PodcastRoute(level, onBack = { sub = null }, lessonWords = words)
        sub == "podcasts" -> PodcastRoute(level, onBack = { sub = null })
        sub == "reading" -> ListeningRoute(onBack = { sub = null }, lessonWords = words)
        sub == "speaking" -> SpeakingRoute(level, onBack = { sub = null }, question = s.english?.speaking)
        sub == "writing" -> { BackHandler { sub = null }; WritingScreen(s, viewModel, onBack = { sub = null }) }
        sub == "test" -> DayEndRoute(s.date, onBack = { sub = null })
        step != null -> {
            BackHandler { step = null }
            StepScreen(step!!, s, level, finished, viewModel, store, onBack = { step = null }, onOpen = { sub = it }, onFlash = { flashVm.startWords(s.words) }, onDone = { setDone(step!!, it) })
        }
        else -> {
            BackHandler(onBack = onBack)
            LessonHome(s, level, finished, viewModel, onBack) { step = it }
        }
    }
}

@Composable
private fun LessonHome(s: TodayPlanState, level: String, done: Set<LessonStep>, viewModel: TodayPlanViewModel, onBack: () -> Unit, onStep: (LessonStep) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val e = s.english
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SubScreenHeader(title = "🇬🇧 Bugungi dars", onBack = onBack) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "‹", color = colors.accent, fontSize = 26.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.shiftDay(-1) }.padding(horizontal = 12.dp))
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "${weekdayNameUz(s.date.dayOfWeek)}, ${s.date.dayOfMonth}-${monthNameUz(s.date.monthValue)}", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                    Text(text = listOfNotNull(e?.week?.takeIf { it > 0 }?.let { "$it-hafta" }, "daraja $level", if (s.isToday) null else "bugunga qaytish").joinToString(" · "), color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.clickable(enabled = !s.isToday, onClick = viewModel::today))
                }
                Text(text = "›", color = colors.accent, fontSize = 26.sp, modifier = Modifier.clip(CircleShape).clickable { viewModel.shiftDay(1) }.padding(horizontal = 12.dp))
            }
        }
        if (s.loaded && e == null) {
            item {
                Text(
                    text = if (s.plan == null) "Dastur yuklanmagan — Reja → Kun tartibi → ⋮ → \"Excel'dan yuklash\". Shunda har kunning darsi shu yerda chiqadi."
                    else "Bu kunga Excel dasturida ingliz darsi yo'q. ‹ › bilan boshqa kunni oching.",
                    color = colors.text.muted(0.6f),
                    fontSize = 14.sp,
                    fontFamily = OnIkkiFontFamily
                )
            }
            return@LazyColumn
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressTrack(progress = done.size / LessonStep.entries.size.toFloat(), trackColor = colors.neutral800, progressColor = colors.accent, height = 8.dp)
                Text(text = "${done.size}/${LessonStep.entries.size} qadam bajarildi", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        items(LessonStep.entries.toList(), key = { it.name }) { st ->
            val ok = st in done
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface)
                    .border(BorderStroke(1.dp, if (ok) colors.accent else colors.cardBorder), RoundedCornerShape(18.dp))
                    .clickable { onStep(st) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = st.icon, fontSize = 22.sp, modifier = Modifier.padding(end = 12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "${st.ordinal + 1}. ${st.label}", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                    val task = DailyLesson.task(st, e)
                    if (task.isNotBlank()) Text(text = task, color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, maxLines = 2)
                }
                Text(text = if (ok) "✓" else "›", color = if (ok) colors.accent else colors.text.muted(0.4f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StepScreen(
    step: LessonStep, s: TodayPlanState, level: String, done: Set<LessonStep>, viewModel: TodayPlanViewModel, store: PlanStore,
    onBack: () -> Unit, onOpen: (String) -> Unit, onFlash: () -> Unit, onDone: (Boolean) -> Unit
) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val e = s.english
    val open: (String) -> Unit = { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SubScreenHeader(title = "${step.icon} ${step.label}", onBack = onBack)
        Box("📋 BUGUNGI TOPSHIRIQ (EXCEL)") {
            Text(text = DailyLesson.task(step, e).ifBlank { "—" }, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            Text(text = "Daraja: $level", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        when (step) {
            LessonStep.GRAMMAR -> {
                Material(s, PackSection.GRAMMAR, viewModel)
                val topic = e?.grammar?.let { GrammarLessons.match(it).firstOrNull() }
                if (topic != null) OnIkkiButton(text = "📘 Dars: ${topic.title} (3 bosqich)", onClick = { onOpen("grammar") }, modifier = Modifier.fillMaxWidth())
                else Text(text = "Bu mavzuga ilovada tayyor dars yo'q — yuqoridagi izoh va YouTube darslaridan foydalaning.", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                var channel by rememberSaveable { mutableStateOf(store.youtubeChannel()) }
                OnIkkiButton(text = "▶ YouTube'da o'zbekcha darslar", onClick = { store.setYoutubeChannel(channel); open(DailyLesson.youtubeUrl(e?.grammar.orEmpty(), channel)) }, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = channel, onValueChange = { channel = it.take(60) }, singleLine = true, label = { Text("Sevimli YouTube kanal (ixtiyoriy)") }, modifier = Modifier.fillMaxWidth())
            }
            LessonStep.VOCAB -> {
                if (s.words.isEmpty()) {
                    OnIkkiButton(text = if (s.wordsLoading) "AI so'zlarni tuzyapti…" else "✨ AI bilan bugungi 20 so'zni tuzish", onClick = viewModel::makeWords, modifier = Modifier.fillMaxWidth())
                    s.wordsError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
                } else {
                    OnIkkiButton(text = "🃏 Flashcard bilan yodlash (${s.words.size})", onClick = onFlash, modifier = Modifier.fillMaxWidth())
                    s.words.forEach { w ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = w.english, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                                Text(text = w.uzbek, color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                                w.example?.let { Text(text = it, color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily) }
                            }
                            Text(text = "🖼", fontSize = 18.sp, modifier = Modifier.clip(CircleShape).clickable { open(DailyLesson.imageUrl(w.english)) }.padding(8.dp))
                        }
                    }
                }
            }
            LessonStep.LISTENING -> {
                Links(e, open)
                OnIkkiButton(text = "🎧 Bugungi so'zlar bilan podkast (AI, $level)", onClick = { onOpen("podcast") }, modifier = Modifier.fillMaxWidth())
                OnIkkiButton(text = "🎙 Ilovadagi barcha podkastlar", onClick = { onOpen("podcasts") }, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            }
            LessonStep.READING -> {
                Links(e, open)
                OnIkkiButton(text = "📖 Bugungi so'zlar bilan matn va savollar (AI)", onClick = { onOpen("reading") }, modifier = Modifier.fillMaxWidth())
            }
            LessonStep.SPEAKING -> {
                Material(s, PackSection.SPEAKING, viewModel)
                OnIkkiButton(text = "🗣 Ovoz yozib javob berish — AI baholaydi", onClick = { onOpen("speaking") }, modifier = Modifier.fillMaxWidth())
            }
            LessonStep.WRITING -> {
                Material(s, PackSection.WRITING, viewModel)
                OnIkkiButton(text = "✍️ Yozish va AI tekshiruvi", onClick = { onOpen("writing") }, modifier = Modifier.fillMaxWidth())
            }
            LessonStep.TEST -> {
                Text(text = "Bugungi 20 so'z, zanjirning yangi so'zlari va bugungi grammatika mavzusidan savollar — natija foizda.", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                OnIkkiButton(text = "🌙 Testni ishlash", onClick = { onOpen("test") }, modifier = Modifier.fillMaxWidth())
            }
        }
        val ok = step in done
        OnIkkiButton(
            text = if (ok) "✓ Bajarilgan · bekor qilish" else "✓ Shu qadamni tugatdim",
            onClick = { onDone(!ok); if (!ok) onBack() },
            variant = if (ok) OnIkkiButtonVariant.SECONDARY else OnIkkiButtonVariant.PRIMARY,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(bottom = 12.dp)
        )
    }
}

@Composable
private fun Box(title: String, content: @Composable () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = title, color = colors.accent, style = OnIkkiType.kicker)
        content()
    }
}

/** The day's prepared material for a part (AI once, kept, editable on the Kun tartibi screen). */
@Composable
private fun Material(s: TodayPlanState, section: PackSection, viewModel: TodayPlanViewModel) {
    val colors = LocalOnIkkiColors.current
    Box("📦 ${section.label.uppercase()}") {
        val text = s.pack[section]
        if (text == null) {
            Text(text = "Hali tayyorlanmagan — AI bir marta tayyorlaydi, keyin internetsiz ochiladi.", color = colors.text.muted(0.55f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            OnIkkiButton(text = if (s.preparing != null) "Tayyorlanmoqda…" else "✨ Shu kunni tayyorlash", onClick = viewModel::prepareShownDay, modifier = Modifier.fillMaxWidth())
            s.prepareError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
        } else {
            Text(text = text, color = colors.text, fontSize = 14.sp, lineHeight = 21.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}

@Composable
private fun Links(e: com.onikki.app.domain.plan.EnglishDay?, open: (String) -> Unit) {
    val colors = LocalOnIkkiColors.current
    BlockGuide.links(e).forEach { (label, url) ->
        Text(text = "🔗 $label", color = colors.accent, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { open(url) }.padding(vertical = 4.dp))
    }
}
