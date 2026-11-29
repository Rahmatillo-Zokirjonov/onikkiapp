package com.onikki.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.onikki.app.ui.assistant.AssistantRoute
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.OnIkkiBottomNavBar
import com.onikki.app.ui.components.OnIkkiTab
import com.onikki.app.ui.dayreview.DayReviewRoute
import com.onikki.app.ui.finance.FinanceSectionRoute
import com.onikki.app.ui.home.HomeRoute
import com.onikki.app.ui.notes.NoteDeepLink
import com.onikki.app.ui.notes.NotesRoute
import com.onikki.app.ui.screentime.ScreenTimeRoute
import com.onikki.app.ui.settings.SettingsRoute
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.timetable.TimetableDeepLink
import com.onikki.app.ui.vocabulary.VocabularyRoute

private const val ROUTE_PLAN = "plan"
private const val ROUTE_NOTES = "notes"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_REMINDERS = "reminders"
private const val ROUTE_VOCABULARY = "vocabulary"
private const val ROUTE_DAY_REVIEW = "day_review"
private const val ROUTE_ASSISTANT = "assistant"
private const val ROUTE_WORD_CHAIN = "word_chain"
private const val ROUTE_TODAY_PLAN = "today_plan"
private const val ROUTE_MATH = "math"
private const val ROUTE_IELTS = "ielts_listening"

private fun OnIkkiTab.route(): String = name.lowercase()

/** Sections reached from a tab that keep the bottom bar (and which tab they belong to). */
private val SECTION_TAB = mapOf(
    ROUTE_PLAN to OnIkkiTab.HOME,
    ROUTE_NOTES to OnIkkiTab.MORE,
    ROUTE_SETTINGS to OnIkkiTab.MORE,
    ROUTE_REMINDERS to OnIkkiTab.MORE,
    ROUTE_VOCABULARY to OnIkkiTab.MORE
)

@Composable
fun OnIkkiNavHost(navController: NavHostController = rememberNavController()) {
    val colors = LocalOnIkkiColors.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route?.substringBefore('?')
    val tabRoute = OnIkkiTab.entries.firstOrNull { it.route() == currentRoute }
    val activeTab = tabRoute ?: SECTION_TAB[currentRoute] ?: OnIkkiTab.HOME
    val showBar = currentRoute == null || tabRoute != null || currentRoute in SECTION_TAB
    var adding by remember { mutableStateOf(false) }

    val navigateToTab: (OnIkkiTab) -> Unit = { tab ->
        if (tab.route() != currentRoute) {
            navController.navigate(tab.route()) {
                popUpTo(OnIkkiTab.HOME.route()) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    val open: (String) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }
    val openPlan: (String?) -> Unit = { tab -> open(if (tab == null) ROUTE_PLAN else "$ROUTE_PLAN?tab=$tab") }
    val back: () -> Unit = { if (!navController.popBackStack()) navigateToTab(OnIkkiTab.HOME) }

    // A reminder asked to open a note → Qaydlar; NotesRoute then opens the note itself.
    val requestedNote by NoteDeepLink.requested.collectAsState()
    LaunchedEffect(requestedNote) { if (requestedNote != null && currentRoute != ROUTE_NOTES) open(ROUTE_NOTES) }

    // The word widget asked to practise a word → So'z (it starts the practice and consumes it).
    val requestedPractice by com.onikki.app.ui.widget.LearnDeepLink.requested.collectAsState()
    LaunchedEffect(requestedPractice) { if (requestedPractice != null) navigateToTab(OnIkkiTab.WORDS) }

    // The block screen / Home card asked for Jadval or the homework list → Reja (it picks the sub-tab).
    val requestedTimetable by TimetableDeepLink.requested.collectAsState()
    LaunchedEffect(requestedTimetable) { if (requestedTimetable != null && currentRoute != ROUTE_PLAN) open(ROUTE_PLAN) }

    val moreItems = listOf(
        MoreItem("Reja", Glyph.CHECK, colors.accent) { openPlan(null) },
        MoreItem("Odatlar", Glyph.REPEAT, colors.habitAccent) { openPlan("HABITS") },
        MoreItem("Qaydlar", Glyph.NOTE, colors.accent) { open(ROUTE_NOTES) },
        MoreItem("Xarita", Glyph.PIN, colors.planAccent) { openPlan("MOVE") },
        MoreItem("Maqsadlar", Glyph.TARGET, colors.warmAccent) { openPlan("GOALS") },
        MoreItem("Dars jadvali", Glyph.CALENDAR, colors.planAccent) { openPlan("TIMETABLE") },
        MoreItem("Eslatmalar", Glyph.BELL, colors.noteAccent) { open(ROUTE_REMINDERS) },
        MoreItem("So'z yodlash", Glyph.KEY, colors.habitAccent) { open(ROUTE_VOCABULARY) },
        MoreItem("Xayolda hisoblash", Glyph.GRID, colors.habitAccent) { open(ROUTE_MATH) },
        MoreItem("Kun tahlili", Glyph.MOON, colors.noteAccent) { open(ROUTE_DAY_REVIEW) },
        MoreItem("AI yordamchi", Glyph.SPARKLE, colors.accent) { open(ROUTE_ASSISTANT) },
        MoreItem("Sozlamalar", Glyph.GEAR, colors.neutral300) { open(ROUTE_SETTINGS) }
    )

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        Box(modifier = Modifier.weight(1f)) {
            NavHost(navController = navController, startDestination = OnIkkiTab.HOME.route()) {
                composable(OnIkkiTab.HOME.route()) {
                    HomeRoute(
                        onNavigateToDayReview = { open(ROUTE_DAY_REVIEW) },
                        onNavigateToAssistant = { open(ROUTE_ASSISTANT) },
                        onNavigateToLearn = { navigateToTab(OnIkkiTab.WORDS) },
                        onNavigateToWordChain = { open(ROUTE_WORD_CHAIN) },
                        onNavigateToTodayPlan = { open(ROUTE_TODAY_PLAN) },
                        onNavigateToReminders = { open(ROUTE_REMINDERS) },
                        onNavigateToPlan = { openPlan(null) },
                        onNavigateToTab = navigateToTab
                    )
                }
                composable(OnIkkiTab.MONEY.route()) { FinanceSectionRoute() }
                composable(OnIkkiTab.WORDS.route()) { com.onikki.app.ui.learn.LearnRoute(onBack = { navigateToTab(OnIkkiTab.HOME) }, onMath = { open(ROUTE_MATH) }, onIelts = { open(ROUTE_IELTS) }) }
                composable(ROUTE_IELTS) { com.onikki.app.ui.ielts.IeltsListeningRoute(onBack = back) }
                composable(ROUTE_MATH) { com.onikki.app.ui.math.MentalMathRoute(onBack = back) }
                composable(OnIkkiTab.BLOCK.route()) {
                    ScreenTimeRoute(onBack = { navigateToTab(OnIkkiTab.HOME) }, onOpenVocabulary = { open(ROUTE_VOCABULARY) })
                }
                composable(OnIkkiTab.MORE.route()) { MoreRoute(moreItems) }

                composable(
                    "$ROUTE_PLAN?tab={tab}",
                    arguments = listOf(navArgument("tab") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    PlanSectionRoute(initialTab = entry.arguments?.getString("tab"), onOpenChain = { open(ROUTE_WORD_CHAIN) })
                }
                composable(ROUTE_NOTES) { NotesRoute() }
                composable(ROUTE_SETTINGS) {
                    SettingsRoute(onBack = back, onOpenAppControl = { navigateToTab(OnIkkiTab.BLOCK) }, onOpenVocabulary = { open(ROUTE_VOCABULARY) })
                }
                composable(ROUTE_REMINDERS) { com.onikki.app.ui.reminders.RemindersRoute(onBack = back) }
                composable(ROUTE_VOCABULARY) { VocabularyRoute(onBack = back) }
                composable(ROUTE_DAY_REVIEW) { DayReviewRoute(onBack = back) }
                composable(ROUTE_ASSISTANT) { AssistantRoute(onBack = back) }
                composable(ROUTE_WORD_CHAIN) { com.onikki.app.ui.learn.WordChainRoute(onBack = back) }
                composable(ROUTE_TODAY_PLAN) {
                    com.onikki.app.ui.plan.TodayPlanRoute(onBack = back, onOpenChain = { open(ROUTE_WORD_CHAIN) })
                }
            }
            // The main action in the thumb's corner (Bugun).
            if (currentRoute == OnIkkiTab.HOME.route() || currentRoute == null) {
                AddButton(onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp))
            }
        }
        if (showBar) OnIkkiBottomNavBar(active = activeTab, onSelect = navigateToTab)
    }

    if (adding) QuickAddSheet(onDismiss = { adding = false }) { kind ->
        adding = false
        QuickAddLink.request(kind)
        when (kind) {
            QuickAddLink.Kind.TASK -> openPlan("TASKS")
            QuickAddLink.Kind.NOTE -> open(ROUTE_NOTES)
            QuickAddLink.Kind.MONEY -> navigateToTab(OnIkkiTab.MONEY)
            QuickAddLink.Kind.WORD -> navigateToTab(OnIkkiTab.WORDS)
            QuickAddLink.Kind.REMINDER -> open(ROUTE_REMINDERS)
        }
    }
}
