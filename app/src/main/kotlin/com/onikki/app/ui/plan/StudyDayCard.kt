package com.onikki.app.ui.plan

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.data.local.PlanStore
import com.onikki.app.domain.plan.StudyPlan
import com.onikki.app.domain.plan.StudyPlanParser
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Bosh sahifa: what the plan says now — the current block and the next — one tap to the full day. */
@Composable
fun StudyDayCard(onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val plan by produceState<StudyPlan?>(null) { value = PlanStore(context).load() }
    val now by produceState(LocalTime.now()) {
        while (true) { delay(30_000); value = LocalTime.now() }
    }
    val day = plan?.let { StudyPlanParser.layout(it.blocksOn(LocalDate.now())) }.orEmpty()
    val (cur, next) = StudyPlanParser.nowAndNext(day, now)
    val b = cur ?: next
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
            .border(BorderStroke(1.dp, b?.let { kindColor(it.block.kind) } ?: colors.cardBorder), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "📋 BUGUN NIMA QILAMAN", color = colors.accent, style = OnIkkiType.kicker, modifier = Modifier.weight(1f))
            Text(text = "Ochish ›", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
        when {
            plan == null -> Text(text = "Excel rejangizni yuklang — kun tartibi va ingliz dasturi shu yerda chiqadi", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            b == null -> Text(text = if (day.isEmpty()) "Bugunga reja yo'q" else "Bugungi reja tugadi 🌙", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
            else -> {
                Text(
                    text = if (cur != null) "Hozir: ${cur.block.kind.icon} ${cur.block.title}" else "Keyingi ${hhmm(b.start)}: ${b.block.kind.icon} ${b.block.title}",
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (cur != null) "${duration(ChronoUnit.MINUTES.between(now, cur.end).coerceAtLeast(0))} qoldi" + (next?.let { " · keyin ${hhmm(it.start)} ${it.block.title}" } ?: "")
                    else "${duration(ChronoUnit.MINUTES.between(now, b.start).coerceAtLeast(0))}dan keyin",
                    color = colors.text.muted(0.55f),
                    fontSize = 12.sp,
                    fontFamily = OnIkkiFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
