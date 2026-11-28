package com.onikki.app.ui.reminders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.OnIkkiApplication
import com.onikki.app.ui.theme.LocalOnIkkiColors
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime

/** Bosh sahifa's floating 🔔: opens ⏰ Eslatmalar; the badge counts today's reminders still ahead. */
@Composable
fun FloatingRemindersButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val dao = remember { (context.applicationContext as OnIkkiApplication).database.noteDao() }
    val ahead by remember(dao) {
        dao.observeWithReminder().map { list ->
            val now = LocalDateTime.now()
            list.count { n -> n.remindAt?.let { it.isAfter(now) && it.toLocalDate() == LocalDate.now() } == true }
        }
    }.collectAsState(initial = 0)
    Box(modifier = modifier) {
        Box(
            modifier = Modifier.size(46.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(colors.surface)
                .border(androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder), CircleShape).clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { com.onikki.app.ui.components.LineIcon(com.onikki.app.ui.components.Glyph.BELL, colors.accent, size = 21.dp) }
        if (ahead > 0) {
            Box(
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).clip(CircleShape).background(colors.warmAccent).padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) { Text(text = "$ahead", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
