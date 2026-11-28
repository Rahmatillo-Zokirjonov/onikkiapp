package com.onikki.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.ui.components.Glyph
import com.onikki.app.ui.components.LineIcon
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted

/** One square on "Yana": where it leads. */
data class MoreItem(val title: String, val glyph: Glyph, val tint: Color, val open: () -> Unit)

/** "Yana" — every other section, three to a row. */
@Composable
fun MoreRoute(items: List<MoreItem>) {
    val colors = LocalOnIkkiColors.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(3) }) {
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text(text = "Yana", color = colors.text, style = OnIkkiType.screenTitle)
                Text(text = "Barcha bo'limlar", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 2.dp))
            }
        }
        items(items, key = { it.title }) { item ->
            Column(
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(colors.surface)
                    .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(16.dp))
                    .clickable(onClick = item.open).padding(horizontal = 8.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(item.tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    LineIcon(item.glyph, item.tint, size = 22.dp, strokeWidth = 1.8f)
                }
                Text(text = item.title, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
}
