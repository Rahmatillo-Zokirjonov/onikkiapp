package com.onikki.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily

/** "Bir qo'lli dizayn": the five sections at the bottom, under the thumb. */
enum class OnIkkiTab(val label: String, val glyph: Glyph) {
    HOME("Bugun", Glyph.HOME),
    MONEY("Moliya", Glyph.WALLET),
    WORDS("So'z", Glyph.BOOK),
    BLOCK("Bloklash", Glyph.SHIELD),
    MORE("Yana", Glyph.GRID)
}

@Composable
fun OnIkkiBottomNavBar(
    active: OnIkkiTab,
    onSelect: (OnIkkiTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalOnIkkiColors.current
    Column(modifier = modifier.fillMaxWidth().background(colors.navBackground)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
        Row(modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 14.dp)) {
            OnIkkiTab.entries.forEach { tab ->
                val on = tab == active
                val tint = if (on) colors.accent else colors.neutral500
                Column(
                    modifier = Modifier.weight(1f).clickable { onSelect(tab) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LineIcon(tab.glyph, tint, size = 23.dp)
                    Text(
                        text = tab.label,
                        color = tint,
                        fontSize = 11.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
