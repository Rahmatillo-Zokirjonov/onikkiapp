package com.onikki.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.LineIcon
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.muted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** "＋" → what to add; the screen it belongs to opens its own add form (it takes the request). */
object QuickAddLink {
    enum class Kind { TASK, NOTE, MONEY, WORD, REMINDER }

    private val _requested = MutableStateFlow<Kind?>(null)
    val requested: StateFlow<Kind?> = _requested

    fun request(kind: Kind) { _requested.value = kind }

    /** The screen for [kind] takes it (true) — or leaves it for another screen. */
    fun consume(kind: Kind): Boolean {
        if (_requested.value != kind) return false
        _requested.value = null
        return true
    }
}

/** The gold ＋ in the thumb's corner. */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = modifier.size(56.dp).shadow(10.dp, CircleShape, spotColor = colors.accent).clip(CircleShape).background(colors.accent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { LineIcon(Glyph.PLUS, colors.onAccent, size = 26.dp, strokeWidth = 2.4f) }
}

/** "Nima qo'shamiz?" — from the bottom, big rows. */
@Composable
fun QuickAddSheet(onDismiss: () -> Unit, onPick: (QuickAddLink.Kind) -> Unit) {
    val colors = LocalOnIkkiColors.current
    OnIkkiSheet(title = "Nima qo'shamiz?", onDismiss = onDismiss) {
        Text(text = "Tez qo'shish uchun tanlang", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AddRow(Glyph.CHECK, colors.accent, "Reja / vazifa", "Bugungi ishlar ro'yxatiga") { onPick(QuickAddLink.Kind.TASK) }
            AddRow(Glyph.NOTE, colors.planAccent, "Qayd", "Tez eslatma yozish") { onPick(QuickAddLink.Kind.NOTE) }
            AddRow(Glyph.MONEY_IN, colors.warmAccent, "Xarajat / kirim", "Qo'lda to'lov qo'shish") { onPick(QuickAddLink.Kind.MONEY) }
            AddRow(Glyph.BOOK, colors.habitAccent, "Yangi so'z", "Lug'atga qo'shish") { onPick(QuickAddLink.Kind.WORD) }
            AddRow(Glyph.BELL, colors.noteAccent, "Eslatma", "Vaqtida eslatib turadi") { onPick(QuickAddLink.Kind.REMINDER) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AddRow(glyph: Glyph, tint: Color, title: String, sub: String, onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.background)
            .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            LineIcon(glyph, tint, size = 21.dp, strokeWidth = 1.8f)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
            Text(text = sub, color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}
