package com.onikki.app.ui.math

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.onikki.app.domain.math.MathConfig
import com.onikki.app.domain.math.MathOps
import com.onikki.app.domain.math.MathProblem
import com.onikki.app.domain.math.MentalMath
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.LineIcon
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import java.time.LocalDate
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- the keypad

/** Big digits under the thumb: 1–9, −, 0, ⌫ and ✓. */
@Composable
internal fun NumberPad(value: String, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("−", "0", "⌫"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    Text(
                        text = k,
                        color = colors.text,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OnIkkiFontFamily,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(colors.surface)
                            .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(14.dp))
                            .clickable {
                                when (k) {
                                    "⌫" -> onChange(value.dropLast(1))
                                    "−" -> onChange(if (value.startsWith("−")) value.drop(1) else "−$value")
                                    else -> if (value.length < 12) onChange(value + k)
                                }
                            }
                            .padding(vertical = 14.dp)
                    )
                }
            }
        }
        Text(
            text = "✓  Javob",
            color = colors.onAccent,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = OnIkkiFontFamily,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (value.isBlank() || value == "−") colors.neutral700 else colors.accent)
                .clickable(enabled = value.isNotBlank() && value != "−", onClick = onSubmit).padding(vertical = 15.dp)
        )
    }
}

private fun grouped(n: Long): String = (if (n < 0) "−" else "") + "%,d".format(kotlin.math.abs(n)).replace(',', ' ')

// ---------------------------------------------------------------- the unlock challenge

/**
 * "Ilovani ochish uchun": [count] problems at [config], solved in the head. A miss shows the answer and
 * gives a new problem; leaving the screen (to a calculator) also gives a new one.
 */
@Composable
fun MathTask(config: MathConfig, count: Int, onPassed: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    var problem by remember { mutableStateOf(MentalMath.generate(config)) }
    var input by remember { mutableStateOf("") }
    var solved by remember { mutableIntStateOf(0) }
    var missed by remember { mutableStateOf<MathProblem?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { problem = MentalMath.generate(config); input = ""; missed = null }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "🧮 Xayolda hisoblang · ${solved + 1}/$count", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        val shown = missed
        if (shown != null) {
            Text(text = shown.text + " =", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            Text(text = "✗ To'g'ri javob: ${grouped(shown.answer)}", color = colors.warmAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            Text(
                text = "Keyingi masala",
                color = colors.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.accent).clickable { missed = null; input = ""; problem = MentalMath.generate(config) }.padding(vertical = 14.dp)
            )
        } else {
            Text(text = problem.text + " =", color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
            Text(
                text = input.ifEmpty { "?" },
                color = if (input.isEmpty()) colors.text.muted(0.3f) else colors.accent,
                fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.background).padding(vertical = 10.dp, horizontal = 14.dp)
            )
            NumberPad(input, onChange = { input = it }) {
                if (MentalMath.isRight(input, problem)) {
                    solved++
                    if (solved >= count) onPassed() else { input = ""; problem = MentalMath.generate(config) }
                } else missed = problem
            }
        }
    }
}

// ---------------------------------------------------------------- the trainer

enum class MathMode(val label: String, val note: String) {
    CLASSIC("Klassik", "Butun masala ko'rinadi"),
    FLASH("Flesh", "Sonlar birin-ketin chiqib yo'qoladi"),
    VOICE("Ovozli", "Sonlarni eshitasiz, ekranga qaramaysiz")
}

/** The trainer's settings and the days' results, on the phone. */
class MathStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mental_math", Context.MODE_PRIVATE)

    fun config(): MathConfig = MathConfig(
        prefs.getInt("digits", 2), prefs.getInt("terms", 3),
        runCatching { MathOps.valueOf(prefs.getString("ops", "PLUS_MINUS")!!) }.getOrDefault(MathOps.PLUS_MINUS),
        prefs.getBoolean("negative", true)
    )
    fun setConfig(c: MathConfig) = prefs.edit().putInt("digits", c.digits).putInt("terms", c.terms).putString("ops", c.ops.name).putBoolean("negative", c.negative).apply()

    fun mode(): MathMode = runCatching { MathMode.valueOf(prefs.getString("mode", "CLASSIC")!!) }.getOrDefault(MathMode.CLASSIC)
    fun setMode(m: MathMode) = prefs.edit().putString("mode", m.name).apply()
    /** Flash: how long each number stays (ms). */
    fun speed(): Int = prefs.getInt("speed", 1500)
    fun setSpeed(ms: Int) = prefs.edit().putInt("speed", ms).apply()
    fun auto(): Boolean = prefs.getBoolean("auto", true)
    fun setAuto(on: Boolean) = prefs.edit().putBoolean("auto", on).apply()

    /** (answered, right, total ms) of [date]. */
    fun day(date: LocalDate): Triple<Int, Int, Long> = prefs.getString("d_$date", null)?.split('|')?.takeIf { it.size == 3 }
        ?.let { Triple(it[0].toInt(), it[1].toInt(), it[2].toLong()) } ?: Triple(0, 0, 0L)

    fun record(right: Boolean, ms: Long) {
        val today = LocalDate.now()
        val (a, r, t) = day(today)
        prefs.edit().putString("d_$today", "${a + 1}|${r + if (right) 1 else 0}|${t + ms}").apply()
    }

    /** Days in a row with practice, up to today. */
    fun streak(): Int {
        var d = LocalDate.now()
        if (day(d).first == 0) d = d.minusDays(1)
        var n = 0
        while (day(d).first > 0) { n++; d = d.minusDays(1) }
        return n
    }
}

private const val SESSION = 10

/** "🧮 Xayolda hisoblash": settings, a 10-problem round, results by day. */
@Composable
fun MentalMathRoute(onBack: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val store = remember { MathStore(context) }
    var config by remember { mutableStateOf(store.config()) }
    var mode by remember { mutableStateOf(store.mode()) }
    var speed by remember { mutableIntStateOf(store.speed()) }
    var auto by remember { mutableStateOf(store.auto()) }
    var playing by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    if (playing) {
        BackHandler { playing = false; refresh++ }
        MathRound(config, mode, speed, auto, store, onConfig = { config = it; store.setConfig(it) }, onDone = { playing = false; refresh++ })
        return
    }
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) { LineIcon(Glyph.BACK, colors.text, size = 19.dp, strokeWidth = 2f) }
            Column {
                Text(text = "Xayolda hisoblash", color = colors.text, style = OnIkkiType.screenTitle)
                Text(text = "Qog'ozsiz, kalkulyatorsiz — tasavvurni kuchaytiradi", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        // Today and the week.
        val today = remember(refresh) { store.day(LocalDate.now()) }
        val week = remember(refresh) { (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }.map { it to store.day(it) } }
        val streak = remember(refresh) { store.streak() }
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(16.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Bugun: ${today.second}/${today.first} to'g'ri" + (if (today.first > 0) " · o'rtacha ${today.third / today.first / 100 / 10.0} s" else "") + " · 🔥 $streak kun",
                color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily
            )
            Row(modifier = Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                val max = week.maxOfOrNull { it.second.first }?.coerceAtLeast(1) ?: 1
                week.forEach { (d, s) ->
                    Column(modifier = Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        val acc = if (s.first > 0) s.second.toFloat() / s.first else 0f
                        Box(modifier = Modifier.fillMaxWidth().height((50f * s.first / max).coerceAtLeast(2f).dp).clip(RoundedCornerShape(3.dp))
                            .background(if (acc >= 0.8f) colors.habitAccent else if (s.first > 0) colors.accent else colors.neutral800))
                        Text(text = "${d.dayOfMonth}", color = colors.text.muted(0.5f), fontSize = 10.sp, fontFamily = OnIkkiFontFamily)
                    }
                }
            }
            Text(text = "Ustun — yechilganlar soni; yashil — 80% dan ko'p to'g'ri", color = colors.text.muted(0.45f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        }

        Label("Rejim")
        Chips(MathMode.entries.map { it to it.label }, mode) { mode = it; store.setMode(it) }
        Text(text = mode.note, color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        if (mode == MathMode.FLASH) {
            Label("Har bir son ekranda")
            Chips(listOf(3000, 2000, 1500, 1000, 700, 500).map { it to "${it / 1000.0} s" }, speed) { speed = it; store.setSpeed(it) }
        }
        Label("Necha xonali")
        Chips(MentalMath.DIGIT_OPTIONS.map { it to "$it" }, config.digits) { config = config.copy(digits = it); store.setConfig(config) }
        Label("Nechta son")
        Chips(MentalMath.TERM_OPTIONS.map { it to "$it ta" }, config.terms) { config = config.copy(terms = it); store.setConfig(config) }
        Label("Amallar")
        Chips(MathOps.entries.map { it to it.label }, config.ops) { config = config.copy(ops = it); store.setConfig(config) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { auto = !auto; store.setAuto(auto) }) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Avto daraja", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
                Text(text = "5 ta ketma-ket to'g'ri — qiyinroq, xato — biroz osonroq", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
            }
            androidx.compose.material3.Switch(checked = auto, onCheckedChange = { auto = it; store.setAuto(it) })
        }
        Text(
            text = "Boshlash · ${config.label}",
            color = colors.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 20.dp).clip(RoundedCornerShape(14.dp)).background(colors.accent).clickable { playing = true }.padding(vertical = 16.dp)
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text = text, color = LocalOnIkkiColors.current.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
}

@Composable
private fun <T> Chips(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            val on = v == selected
            Text(
                text = label,
                color = if (on) colors.onAccent else colors.text.muted(0.7f),
                fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontFamily = OnIkkiFontFamily,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) colors.accent else colors.surface)
                    .border(BorderStroke(1.dp, if (on) colors.accent else colors.cardBorder), RoundedCornerShape(20.dp))
                    .clickable { onPick(v) }.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

/** One round of [SESSION] problems in the chosen mode. */
@Composable
private fun MathRound(start: MathConfig, mode: MathMode, speed: Int, auto: Boolean, store: MathStore, onConfig: (MathConfig) -> Unit, onDone: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val speaker = com.onikki.app.ui.vocabulary.rememberSpeaker()
    var config by remember { mutableStateOf(start) }
    var index by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(MentalMath.generate(start)) }
    var input by remember { mutableStateOf("") }
    var verdict by remember { mutableStateOf<Boolean?>(null) }
    // Flash / voice: which number is showing (-1 = all shown, answer now).
    var step by remember { mutableIntStateOf(if (mode == MathMode.CLASSIC) -1 else 0) }
    var started by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(problem, mode) {
        if (mode == MathMode.CLASSIC) { step = -1; started = System.currentTimeMillis(); return@LaunchedEffect }
        step = 0
        delay(600)
        for (i in problem.terms.indices) {
            step = i
            if (mode == MathMode.VOICE) {
                val t = problem.terms[i]
                speaker.speak(if (i == 0) "${t.value}" else when (t.op) { '+' -> "plus ${t.value}"; '-' -> "minus ${t.value}"; else -> "times ${t.value}" })
                delay(900L + t.value.toString().length * 350L)
            } else delay(speed.toLong())
        }
        step = -1
        started = System.currentTimeMillis()
    }

    fun next() {
        index++
        if (index >= SESSION) { onDone(); return }
        input = ""
        verdict = null
        problem = MentalMath.generate(config)
    }

    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "${index + 1}/$SESSION · ✓ $right", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
            Text(text = config.label, color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp)).background(colors.surface).border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(18.dp)).padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                verdict != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = problem.text, color = colors.text.muted(0.7f), fontSize = 18.sp, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
                    Text(text = "= ${grouped(problem.answer)}", color = colors.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
                    Text(
                        text = if (verdict == true) "✓ To'g'ri" else "✗ Siz: ${input.ifBlank { "—" }}",
                        color = if (verdict == true) colors.habitAccent else colors.warmAccent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily
                    )
                }
                step >= 0 && mode == MathMode.FLASH -> Text(
                    text = problem.terms[step].let { if (step == 0) "${it.value}" else it.shown },
                    color = colors.accent, fontSize = 56.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily
                )
                step >= 0 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LineIcon(Glyph.WAVE, colors.accent, size = 48.dp)
                    Text(text = "Tinglang… (${step + 1}/${problem.terms.size})", color = colors.text.muted(0.6f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
                }
                mode == MathMode.CLASSIC -> Text(text = problem.text + " =", color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
                else -> Text(text = "Natija = ?", color = colors.text.muted(0.6f), fontSize = 24.sp, fontFamily = OnIkkiFontFamily)
            }
        }
        if (verdict != null) {
            Text(
                text = if (index + 1 >= SESSION) "Yakunlash" else "Keyingi",
                color = colors.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.accent).clickable { next() }.padding(vertical = 16.dp)
            )
        } else if (step < 0) {
            Text(
                text = input.ifEmpty { "?" },
                color = if (input.isEmpty()) colors.text.muted(0.3f) else colors.accent,
                fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(vertical = 8.dp, horizontal = 14.dp)
            )
            NumberPad(input, onChange = { input = it }) {
                val ok = MentalMath.isRight(input, problem)
                store.record(ok, System.currentTimeMillis() - started)
                verdict = ok
                if (ok) { right++; streak++ } else streak = 0
                if (auto) {
                    val adapted = MentalMath.adapt(config, ok, streak)
                    if (adapted != config) { config = adapted; onConfig(adapted); if (ok) streak = 0 }
                }
            }
        }
    }
}
