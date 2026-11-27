package com.onikki.app.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.domain.grammar.GrammarLessons
import com.onikki.app.domain.grammar.GrammarTopic
import com.onikki.app.domain.grammar.LessonStage
import com.onikki.app.domain.plan.EnglishDay
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted

/** The topic's three-step lesson: each step with its state (✓ passed, ▶ next, 🔒 not yet). */
@Composable
internal fun LessonStagesCard(passed: Int, onStart: (LessonStage) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "DARS · 3 BOSQICH", color = colors.accent, style = OnIkkiType.kicker)
        Text(
            text = "Osondan qiyinga: har bosqich ${GrammarLessons.STAGE_SIZE} ta mashq, keyingisi ${GrammarLessons.PASS}% to'plangach ochiladi.",
            color = colors.text.muted(0.6f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        LessonStage.entries.forEach { st ->
            val done = st.ordinal < passed
            val open = GrammarLessons.open(st, passed)
            val tint = when { done -> colors.accent; open -> colors.habitAccent; else -> colors.cardBorder }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.background)
                    .border(BorderStroke(if (open && !done) 1.5.dp else 1.dp, tint), RoundedCornerShape(14.dp))
                    .clickable(enabled = open) { onStart(st) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = st.label, color = if (open) colors.text else colors.text.muted(0.4f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                    Text(text = st.what, color = colors.text.muted(if (open) 0.6f else 0.35f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                }
                Text(text = when { done -> "✓"; open -> "▶"; else -> "🔒" }, color = tint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (passed >= LessonStage.entries.size) {
            Text(text = "🏅 Dars tugadi — endi aralash mashq bilan mustahkamlab boring", color = colors.accent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}

/**
 * "📅 Bugungi dastur" on the grammar list: the Excel day's topic and the app lessons it maps to, plus
 * the rest of the week with each day's state.
 */
@Composable
internal fun PlanGrammarCard(today: EnglishDay?, week: List<EnglishDay>, stages: Map<String, Int>, onOpen: (GrammarTopic) -> Unit) {
    if (today == null && week.isEmpty()) return
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, colors.heroBorder), RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "📅 DASTUR BO'YICHA", color = colors.accent, style = OnIkkiType.kicker)
        today?.let { e ->
            Text(text = "Bugun: ${e.grammar}", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            TopicLinks(e.grammar, stages, onOpen)
        }
        val rest = week.filter { it.date != today?.date }
        if (rest.isNotEmpty()) {
            Text(text = "BU HAFTA", color = colors.text.muted(0.5f), style = OnIkkiType.kicker, modifier = Modifier.padding(top = 4.dp))
            rest.forEach { e ->
                val topics = GrammarLessons.match(e.grammar)
                val done = topics.isNotEmpty() && topics.all { (stages[it.id] ?: 0) >= LessonStage.entries.size }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = topics.isNotEmpty()) { onOpen(topics.first()) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "${e.date.dayOfMonth}.${"%02d".format(e.date.monthValue)}", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(end = 8.dp))
                    Text(text = e.grammar, color = colors.text.muted(0.8f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(text = if (done) "✓" else if (topics.isEmpty()) "" else "›", color = if (done) colors.accent else colors.text.muted(0.4f), fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun TopicLinks(text: String, stages: Map<String, Int>, onOpen: (GrammarTopic) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val topics = GrammarLessons.match(text)
    if (topics.isEmpty()) {
        Text(
            text = "Bu mavzuga ilovada tayyor dars yo'q — \"📋 Bugun\" ekranidagi tayyorlangan izoh va misollar bilan ishlang.",
            color = colors.text.muted(0.55f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        return
    }
    topics.forEach { t ->
        val passed = stages[t.id] ?: 0
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.accent.copy(alpha = 0.12f)).clickable { onOpen(t) }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "📘 ${t.title}", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                Text(text = "${t.titleUz} · ${t.level} · dars $passed/${LessonStage.entries.size}", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            }
            Text(text = "Ochish ›", color = colors.accent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}
