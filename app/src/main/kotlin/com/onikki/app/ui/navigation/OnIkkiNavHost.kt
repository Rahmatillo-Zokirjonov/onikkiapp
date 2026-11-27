package com.onikki.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.onikki.app.ui.components.OnIkkiBottomNavBar
import com.onikki.app.ui.components.OnIkkiTab
import com.onikki.app.ui.assistant.AssistantRoute
import com.onikki.app.ui.dayreview.DayReviewRoute
import com.onikki.app.ui.finance.FinanceSectionRoute
import com.onikki.app.ui.home.HomeRoute
import com.onikki.app.ui.notes.NoteDeepLink
import com.onikki.app.ui.notes.NotesRoute
import com.onikki.app.ui.timetable.TimetableDeepLink
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily

private const val ROUTE_DAY_REVIEW = "day_review"
private const val ROUTE_ASSISTANT = "assistant"
private const val ROUTE_LEARN = "learn"
private const val ROUTE_WORD_CHAIN = "word_chain"
private const val ROUTE_TODAY_PLAN = "today_plan"
private const val ROUTE_REMINDERS = "reminders"

private fun OnIkkiTab.route(): String = name.lowercase()

@Composable
fun OnIkkiNavHost(navController: NavHostController = rememberNavController()) {
    val colors = LocalOnIkkiColors.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val activeTab = OnIkkiTab.entries.firstOrNull { it.route() == currentRoute } ?: OnIkkiTab.HOME
    val isTabRoute = currentRoute == null || OnIkkiTab.entries.any { it.route() == currentRoute }

    val navigateToTab: (OnIkkiTab) -> Unit = { tab ->
        if (tab.route() != currentRoute) {
            navController.navigate(tab.route()) {
                popUpTo(OnIkkiTab.HOME.route()) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // A reminder asked to open a note → go to the Qaydlar tab; NotesRoute then opens the note itself.
    val requestedNote by NoteDeepLink.requested.collectAsState()
    LaunchedEffect(requestedNote) {
        if (requestedNote != null && currentRoute != OnIkkiTab.NOTES.route()) {
            navController.navigate(OnIkkiTab.NOTES.route()) {
                popUpTo(OnIkkiTab.HOME.route()) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // The word widget asked to practise a word → open O'rganish (it starts the practice and consumes it).
    val requestedPractice by com.onikki.app.ui.widget.LearnDeepLink.requested.collectAsState()
    LaunchedEffect(requestedPractice) {
        if (requestedPractice != null && currentRoute != ROUTE_LEARN) navController.navigate(ROUTE_LEARN) { launchSingleTop = true }
    }

    // The block screen / Home card asked for Jadval or the homework list → go to the Reja tab.
    val requestedTimetable by TimetableDeepLink.requested.collectAsState()
    LaunchedEffect(requestedTimetable) {
        if (requestedTimetable != null && currentRoute != OnIkkiTab.PLAN.route()) {
            navController.navigate(OnIkkiTab.PLAN.route()) {
                popUpTo(OnIkkiTab.HOME.route()) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            NavHost(navController = navController, startDestination = OnIkkiTab.HOME.route()) {
                composable(OnIkkiTab.HOME.route()) {
                    HomeRoute(
                        onNavigateToDayReview = { navController.navigate(ROUTE_DAY_REVIEW) },
                        onNavigateToAssistant = { navController.navigate(ROUTE_ASSISTANT) },
                        onNavigateToLearn = { navController.navigate(ROUTE_LEARN) },
                        onNavigateToWordChain = { navController.navigate(ROUTE_WORD_CHAIN) },
                        onNavigateToTodayPlan = { navController.navigate(ROUTE_TODAY_PLAN) },
                        onNavigateToReminders = { navController.navigate(ROUTE_REMINDERS) },
                        onNavigateToTab = navigateToTab
                    )
                }
                composable(OnIkkiTab.PLAN.route()) { PlanSectionRoute(onOpenChain = { navController.navigate(ROUTE_WORD_CHAIN) }) }
                composable(OnIkkiTab.MONEY.route()) { FinanceSectionRoute() }
                composable(OnIkkiTab.NOTES.route()) { NotesRoute() }
                composable(OnIkkiTab.PROFILE.route()) { ProfileSectionRoute() }
                composable(ROUTE_DAY_REVIEW) { DayReviewRoute(onBack = { navController.popBackStack() }) }
                composable(ROUTE_ASSISTANT) { AssistantRoute(onBack = { navController.popBackStack() }) }
                composable(ROUTE_WORD_CHAIN) { com.onikki.app.ui.learn.WordChainRoute(onBack = { navController.popBackStack() }) }
                composable(ROUTE_REMINDERS) { com.onikki.app.ui.reminders.RemindersRoute(onBack = { navController.popBackStack() }) }
                composable(ROUTE_TODAY_PLAN) {
                    com.onikki.app.ui.plan.TodayPlanRoute(
                        onBack = { navController.popBackStack() },
                        onOpenChain = { navController.navigate(ROUTE_WORD_CHAIN) }
                    )
                }
                composable(ROUTE_LEARN) { com.onikki.app.ui.learn.LearnRoute(onBack = { navController.popBackStack() }) }
            }
        }
        if (isTabRoute) {
            OnIkkiBottomNavBar(
                active = activeTab,
                onSelect = navigateToTab
            )
        }
    }
}

@Composable
private fun ComingSoonScreen(title: String) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center
    ) {
        Text(text = "$title — tez kunda", color = colors.text, fontFamily = OnIkkiFontFamily)
    }
}
