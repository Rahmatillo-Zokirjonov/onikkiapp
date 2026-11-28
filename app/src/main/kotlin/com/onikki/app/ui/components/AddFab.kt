package com.onikki.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.ui.theme.LocalOnIkkiColors

/** The round "+" in the corner of a list screen. */
@Composable
fun AddFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalOnIkkiColors.current
    Box(
        modifier = modifier.size(56.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(colors.accent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = "+", color = colors.onAccent, fontSize = 28.sp)
    }
}
