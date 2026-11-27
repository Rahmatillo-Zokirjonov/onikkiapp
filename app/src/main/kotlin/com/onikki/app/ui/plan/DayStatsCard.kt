package com.onikki.app.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onikki.app.domain.plan.BlockKind
import com.onikki.app.domain.plan.Mark
import com.onikki.app.ui.components.LinearProgressTrack
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted

/** Bosh sahifa "📊 Bugun": how far the day has got — plan items done, tasks, habits — in one glance. */
@Composable
fun DayStatsCard(tasksDone: Int, tasksTotal: Int, habitsDone: Int, habitsDue: Int, onOpen: () -> Unit) {
    val viewModel: TodayPlanViewModel = viewModel()
    val s by viewModel.state.collectAsState()
    val colors = LocalOnIkkiColors.current
    val plan = s.items.filter { !it.free && it.kind != BlockKind.SLEEP && it.habitId == null }
    val planDone = plan.count { s.marks[it.key] == Mark.DONE }
    val planPassed = plan.count { !it.end.isAfter(s.now) }
    if (plan.isEmpty() && tasksTotal == 0 && habitsDue == 0) return
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).clickable(onClick = onOpen).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "📊 BUGUNGI STATISTIKA", color = colors.accent, style = OnIkkiType.kicker)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (plan.isNotEmpty()) Stat("Reja", planDone, plan.size, "o'tgan: $planPassed", Modifier.weight(1f))
            if (tasksTotal > 0) Stat("Vazifalar", tasksDone, tasksTotal, null, Modifier.weight(1f))
            if (habitsDue > 0) Stat("Odatlar", habitsDone, habitsDue, null, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, done: Int, total: Int, note: String?, modifier: Modifier) {
    val colors = LocalOnIkkiColors.current
    val f = if (total == 0) 0f else done / total.toFloat()
    Column(modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.background).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.Start) {
        Text(text = label, color = colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        Text(text = "$done/$total", color = if (f >= 1f) colors.accent else colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
        LinearProgressTrack(progress = f, trackColor = colors.neutral800, progressColor = colors.accent, height = 4.dp)
        note?.let { Text(text = it, color = colors.text.muted(0.45f), fontSize = 10.sp, fontFamily = OnIkkiFontFamily) }
    }
}
