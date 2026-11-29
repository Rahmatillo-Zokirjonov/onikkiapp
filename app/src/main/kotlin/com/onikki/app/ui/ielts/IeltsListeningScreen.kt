package com.onikki.app.ui.ielts

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.repository.AiOutcome
import com.onikki.app.data.repository.AiRepository
import com.onikki.app.domain.ielts.Accent
import com.onikki.app.domain.ielts.IeltsBank
import com.onikki.app.domain.ielts.IeltsListening
import com.onikki.app.domain.ielts.ListeningQuestion
import com.onikki.app.domain.ielts.ListeningTest
import com.onikki.app.domain.ielts.QuestionType
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.LineIcon
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- voices

/**
 * Speaks a test line by line, each speaker in their own accent (the phone's offline voices for en-GB,
 * en-US, en-AU, en-IN). Speakers sharing an accent get different voices where the phone has them.
 */
class AccentPlayer(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    var ready by mutableStateOf(false)
        private set
    /** Accents with a voice on this phone. */
    var available by mutableStateOf<Set<Accent>>(emptySet())
        private set
    /** The line being spoken (-1 = silent). */
    var speaking by mutableIntStateOf(-1)
        private set
    private var onFinished: (() -> Unit)? = null
    private var lastId: String? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            available = Accent.entries.filter { voicesOf(it).isNotEmpty() }.toSet()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { main.post { speaking = id?.removePrefix("L")?.toIntOrNull() ?: -1 } }
                override fun onDone(id: String?) { main.post { if (id == lastId) { speaking = -1; onFinished?.invoke(); onFinished = null } } }
                @Deprecated("old API") override fun onError(id: String?) { main.post { speaking = -1 } }
            })
            ready = true
        }
    }

    private fun voicesOf(accent: Accent): List<android.speech.tts.Voice> = runCatching {
        tts?.voices.orEmpty().filter { v ->
            v.locale.toLanguageTag().equals(accent.locale, true) && !v.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
        }.sortedByDescending { it.quality }
    }.getOrDefault(emptyList())

    private fun useVoice(speaker: Int, accent: Accent) {
        val t = tts ?: return
        val list = voicesOf(accent).ifEmpty { voicesOf(Accent.GB) }.ifEmpty { voicesOf(Accent.US) }
        if (list.isNotEmpty()) t.voice = list[speaker % list.size] else t.language = Locale.forLanguageTag(accent.locale)
    }

    /** All lines from [from], in order; [done] when the last one ends. */
    fun play(test: ListeningTest, rate: Float, from: Int = 0, done: () -> Unit = {}) {
        val t = tts ?: return
        t.stop()
        t.setSpeechRate(rate)
        onFinished = done
        test.lines.forEachIndexed { i, line ->
            if (i < from) return@forEachIndexed
            val v = test.voices.getOrNull(line.speaker) ?: test.voices.first()
            useVoice(line.speaker, v.accent)
            lastId = "L$i"
            t.speak(line.text, TextToSpeech.QUEUE_ADD, null, "L$i")
            t.playSilentUtterance(350, TextToSpeech.QUEUE_ADD, "gap$i")
        }
    }

    /** Just one line (after checking: "hear where the answer was"). */
    fun playLine(test: ListeningTest, i: Int, rate: Float) {
        val t = tts ?: return
        val line = test.lines.getOrNull(i) ?: return
        t.stop()
        t.setSpeechRate(rate)
        onFinished = null
        useVoice(line.speaker, (test.voices.getOrNull(line.speaker) ?: test.voices.first()).accent)
        lastId = "L$i"
        t.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, "L$i")
    }

    fun stop() { tts?.stop(); speaking = -1 }
    fun shutdown() { tts?.stop(); tts?.shutdown(); tts = null }
}

// ---------------------------------------------------------------- results kept on the phone

class IeltsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ielts", Context.MODE_PRIVATE)
    fun level(): String = prefs.getString("level", "B1") ?: "B1"
    fun setLevel(l: String) = prefs.edit().putString("level", l).apply()
    /** "date|part|right|total|band" newest first. */
    fun history(): List<String> = prefs.getString("history", "").orEmpty().lines().filter { it.isNotBlank() }
    fun record(part: Int, right: Int, total: Int, band: Double) {
        val line = "${LocalDate.now()}|$part|$right|$total|$band"
        prefs.edit().putString("history", (listOf(line) + history()).take(60).joinToString("\n")).apply()
    }
}

// ---------------------------------------------------------------- screens

@Composable
fun IeltsListeningRoute(onBack: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val store = remember { IeltsStore(context) }
    val ai = remember { AiRepository(context.applicationContext, (context.applicationContext as OnIkkiApplication).database) }
    val player = remember { AccentPlayer(context) }
    DisposableEffect(Unit) { onDispose { player.shutdown() } }
    val scope = rememberCoroutineScope()
    var level by remember { mutableStateOf(store.level()) }
    var test by remember { mutableStateOf<ListeningTest?>(null) }
    var loading by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(store.history()) }

    test?.let { t ->
        BackHandler { player.stop(); test = null }
        TestScreen(t, player, onClose = { player.stop(); test = null; history = store.history(); level = store.level() }, store = store)
        return
    }
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Header("IELTS Listening", "Turli aksentlar · darajangizga mos · band bali", onBack)
        Label("Daraja")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IeltsListening.LEVELS.forEach { l -> Pill(l, l == level) { level = l; store.setLevel(l) } }
        }
        Text(text = "Natijangizga qarab o'zi o'zgaradi: band 7+ — yuqoriga, 5 dan past — pastga.", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        if (player.ready) {
            val missing = Accent.entries.filter { it !in player.available }
            Text(
                text = "Telefondagi ovozlar: " + Accent.entries.joinToString(" · ") { (if (it in player.available) "✓ " else "✗ ") + it.label },
                color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily
            )
            if (missing.isNotEmpty()) Text(
                text = "${missing.joinToString { it.label }} aksenti o'rnatilmagan — bosing va ingliz ovozlarini yuklang (Google TTS → English → India / Australia).",
                color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                    runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }.padding(vertical = 4.dp)
            )
        }
        error?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
        (1..4).forEach { part ->
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(16.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = IeltsListening.PART_INFO[part].orEmpty(), color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(if (loading == part) "Tayyorlanmoqda…" else "✨ AI: yangi test ($level)", primary = true, modifier = Modifier.weight(1f)) {
                        if (loading == null) scope.launch {
                            loading = part; error = null
                            when (val r = ai.ieltsListening(part, level, null)) {
                                is AiOutcome.Ok -> test = r.value
                                is AiOutcome.Failed -> error = "AI: ${r.message} — tayyor testni oching."
                                AiOutcome.NoKey -> error = "AI kaliti yo'q (Sozlamalar → AI) — tayyor testni oching."
                                AiOutcome.Offline -> error = "Internet yo'q — tayyor testni oching."
                            }
                            loading = null
                        }
                    }
                    Action("Tayyor test", primary = false) { test = IeltsBank.forPart(part) }
                }
            }
        }
        if (history.isNotEmpty()) {
            Label("Natijalar")
            history.take(10).forEach { h ->
                val f = h.split('|')
                if (f.size == 5) Text(text = "${f[0]} · Part ${f[1]} · ${f[2]}/${f[3]} · band ${f[4]}", color = colors.text.muted(0.7f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        Box(modifier = Modifier.padding(bottom = 20.dp))
    }
}

@Composable
private fun TestScreen(test: ListeningTest, player: AccentPlayer, onClose: () -> Unit, store: IeltsStore) {
    val colors = LocalOnIkkiColors.current
    val answers = remember(test) { mutableStateListOf(*Array(test.questions.size) { "" }) }
    var checked by remember(test) { mutableStateOf(false) }
    var exam by remember { mutableStateOf(true) }
    var plays by remember(test) { mutableIntStateOf(0) }
    var rate by remember { mutableStateOf(0.95f) }
    var bandShown by remember(test) { mutableStateOf<Double?>(null) }
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Header("Part ${test.part} · ${test.level}", test.title, onClose)
        Text(text = test.voices.joinToString(" · ") { "${it.name} (${it.accent.label})" }, color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        if (!checked) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Imtihon: 1 marta", exam) { exam = true }
                Pill("Mashq: qayta", !exam) { exam = false }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.8f to "Sekin", 0.95f to "Oddiy", 1.1f to "Tez").forEach { (r, label) -> Pill(label, rate == r) { rate = r } }
            }
            Text(text = "Avval savollarni o'qib chiqing (IELTS'da ham shunday vaqt beriladi), keyin tinglang.", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            val canPlay = !exam || plays == 0
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (canPlay || player.speaking >= 0) colors.accent else colors.neutral700)
                    .clickable(enabled = canPlay || player.speaking >= 0) {
                        if (player.speaking >= 0) player.stop() else { plays++; player.play(test, rate) }
                    }.padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        player.speaking >= 0 -> "⏸ To'xtatish · ${player.speaking + 1}/${test.lines.size}"
                        !canPlay -> "Imtihonda faqat bir marta tinglanadi"
                        plays == 0 -> "▶ Tinglash"
                        else -> "▶ Qayta tinglash"
                    },
                    color = colors.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily
                )
            }
        } else bandShown?.let { band ->
            val right = test.questions.indices.count { IeltsListening.isRight(test.questions[it], answers[it]) }
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.accent), RoundedCornerShape(16.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "Band $band", color = colors.accent, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
                Text(text = "$right / ${test.questions.size} to'g'ri · keyingi daraja: ${store.level()}", color = colors.text.muted(0.7f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            }
        }

        test.questions.forEachIndexed { i, q ->
            QuestionCard(i, q, answers[i], { answers[i] = it }, checked, test, player, rate)
        }

        if (!checked) Text(
            text = "Tekshirish",
            color = colors.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(RoundedCornerShape(14.dp)).background(colors.habitAccent).clickable {
                player.stop()
                val right = test.questions.indices.count { IeltsListening.isRight(test.questions[it], answers[it]) }
                val band = IeltsListening.band(right, test.questions.size)
                store.record(test.part, right, test.questions.size, band)
                store.setLevel(IeltsListening.nextLevel(store.level(), band))
                bandShown = band
                checked = true
            }.padding(vertical = 16.dp)
        ) else {
            Label("Matn (transkript)")
            test.lines.forEachIndexed { i, line ->
                Text(
                    text = "${test.voices.getOrNull(line.speaker)?.name ?: "?"}: ${line.text}",
                    color = if (player.speaking == i) colors.accent else colors.text.muted(0.8f),
                    fontSize = 13.sp, fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.clickable { player.playLine(test, i, rate) }.padding(vertical = 2.dp)
                )
            }
            Text(
                text = "Yopish", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).clip(RoundedCornerShape(14.dp)).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(14.dp)).clickable(onClick = onClose).padding(vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun QuestionCard(i: Int, q: ListeningQuestion, value: String, onValue: (String) -> Unit, checked: Boolean, test: ListeningTest, player: AccentPlayer, rate: Float) {
    val colors = LocalOnIkkiColors.current
    val right = checked && IeltsListening.isRight(q, value)
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, if (!checked) colors.cardBorder else if (right) colors.habitAccent else colors.warmAccent), RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "${i + 1}. " + q.prompt + when (q.type) {
                QuestionType.GAP -> "   (${if (q.wordLimit == 1) "ONE WORD AND/OR A NUMBER" else "NO MORE THAN ${q.wordLimit} WORDS"})"
                QuestionType.MEANING -> "   (ma'noga mos so'z)"
                QuestionType.CHOICE -> ""
            },
            color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily
        )
        if (q.type == QuestionType.CHOICE) {
            q.options.forEach { opt ->
                val on = value == opt
                Text(
                    text = (if (on) "◉ " else "○ ") + opt,
                    color = if (on) colors.accent else colors.text.muted(0.8f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !checked) { onValue(opt) }.padding(vertical = 6.dp, horizontal = 4.dp)
                )
            }
        } else {
            OutlinedTextField(value = value, onValueChange = { if (!checked) onValue(it.take(40)) }, singleLine = true, enabled = !checked, modifier = Modifier.fillMaxWidth())
        }
        if (checked) {
            Text(
                text = if (right) "✓ To'g'ri" else "✗ To'g'ri javob: ${q.answers.first()}" + if (q.type == QuestionType.GAP && IeltsListening.wordCount(value) > q.wordLimit) " (so'z chegarasidan oshdi)" else "",
                color = if (right) colors.habitAccent else colors.warmAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily
            )
            if (q.line >= 0) Row(
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { player.playLine(test, q.line, rate) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LineIcon(Glyph.WAVE, colors.accent, size = 16.dp)
                Text(text = "Javob aytilgan joyni tinglash: \"${test.lines.getOrNull(q.line)?.text?.take(70)}…\"", color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
        }
    }
}

@Composable
private fun Header(title: String, sub: String, onBack: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), CircleShape).clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) { LineIcon(Glyph.BACK, colors.text, size = 19.dp, strokeWidth = 2f) }
        Column {
            Text(text = title, color = colors.text, style = OnIkkiType.screenTitle)
            Text(text = sub, color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text = text, color = LocalOnIkkiColors.current.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Text(
        text = text,
        color = if (on) colors.onAccent else colors.text.muted(0.7f),
        fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontFamily = OnIkkiFontFamily,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) colors.accent else colors.surface)
            .border(BorderStroke(1.dp, if (on) colors.accent else colors.cardBorder), RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
private fun Action(text: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Text(
        text = text,
        color = if (primary) colors.onAccent else colors.text,
        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(if (primary) colors.accent else Color.Transparent)
            .border(BorderStroke(1.dp, if (primary) colors.accent else colors.cardBorder), RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp)
    )
}
