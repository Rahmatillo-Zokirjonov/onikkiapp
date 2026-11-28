package com.onikki.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.ui.dailyplan.DailyPlanRoute
import com.onikki.app.ui.goals.GoalDeepLink
import com.onikki.app.ui.goals.GoalsRoute
import com.onikki.app.ui.timetable.TimetableDeepLink
import com.onikki.app.ui.timetable.TimetableRoute
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.onikki.app.ui.habits.HabitsRoute
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiShapes

// NOTE: the mockup shows Odatlar (1c) sharing the tab bar's "plan" active
// state with Kunlik reja (1b), but doesn't show how you switch between
// them. This segmented switcher is our own addition to make that real —
// not something pulled directly from the mockup.
private enum class PlanSubTab(val label: String, val icon: String) {
    // The day plan (Excel or own) — what "Reja" means to the user; tasks have their own tab.
    DAILY_PLAN("Kun", "📋"),
    TASKS("Vazifa", "✅"),
    GOALS("Maqsad", "🎯"),
    TIMETABLE("Jadval", "🗓"),
    HABITS("Odat", "🔁"),
    MOVE("Harakat", "📍")
}

@Composable
fun PlanSectionRoute(initialTab: String? = null, onOpenChain: () -> Unit = {}) {
    var subTab by rememberSaveable { mutableStateOf(PlanSubTab.entries.firstOrNull { it.name == initialTab } ?: PlanSubTab.DAILY_PLAN) }
    val requestedGoal by GoalDeepLink.requested.collectAsState()
    LaunchedEffect(requestedGoal) { if (requestedGoal != null) subTab = PlanSubTab.GOALS }
    val requestedTimetable by TimetableDeepLink.requested.collectAsState()
    // The Jadval screen itself consumes the request (it may need to open Vazifalar).
    LaunchedEffect(requestedTimetable) { if (requestedTimetable != null) subTab = PlanSubTab.TIMETABLE }
    val colors = LocalOnIkkiColors.current
    var immersive by androidx.compose.runtime.remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        if (!immersive) PlanSubTabSwitcher(selected = subTab, onSelect = { subTab = it })
        Box(modifier = Modifier.weight(1f)) {
            when (subTab) {
                PlanSubTab.DAILY_PLAN -> com.onikki.app.ui.plan.TodayPlanRoute(onBack = null, onOpenChain = onOpenChain, onImmersive = { immersive = it })
                PlanSubTab.TASKS -> DailyPlanRoute()
                PlanSubTab.GOALS -> GoalsRoute()
                PlanSubTab.TIMETABLE -> TimetableRoute()
                PlanSubTab.HABITS -> HabitsRoute()
                PlanSubTab.MOVE -> com.onikki.app.ui.move.MoveRoute()
            }
        }
    }
}

/** Six sections side by side, each an equal share of the width (icon over a short name) — nothing cut off or scrolled. */
@Composable
private fun PlanSubTabSwitcher(selected: PlanSubTab, onSelect: (PlanSubTab) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(modifier = Modifier.fillMaxWidth().background(colors.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .background(colors.surface)
                .padding(4.dp)
        ) {
            PlanSubTab.entries.forEach { tab ->
                val isSelected = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(if (isSelected) colors.accent.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onSelect(tab) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = tab.icon, fontSize = 18.sp, maxLines = 1)
                    Text(
                        text = tab.label,
                        color = if (isSelected) colors.accent else colors.text.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        fontFamily = OnIkkiFontFamily
                    )
                }
            }
        }
    }
}
