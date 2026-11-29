package com.onikki.app.ui.settings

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.OnIkkiApplication
import com.onikki.app.data.local.ApiKeyStore
import com.onikki.app.data.repository.AiOutcome
import com.onikki.app.data.repository.AiRepository
import com.onikki.app.domain.ai.AiModel
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.muted
import kotlinx.coroutines.launch

/** Sozlamalar → AI: which Claude model every AI feature uses, and a one-tap check that the key works. */
@Composable
fun AiModelCard() {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val store = remember { ApiKeyStore(context.applicationContext) }
    val ai = remember { AiRepository(context.applicationContext, (context.applicationContext as OnIkkiApplication).database) }
    val scope = rememberCoroutineScope()
    val model by store.model.collectAsState(initial = AiModel.DEFAULT)
    val key by store.activeKey.collectAsState(initial = null)
    val provider by store.provider.collectAsState(initial = com.onikki.app.domain.ai.AiProvider.ANTHROPIC)
    val routerModel by store.routerModel.collectAsState(initial = com.onikki.app.domain.ai.RouterModels.DEFAULT)
    val routerKey by store.routerKey.collectAsState(initial = null)
    val effort by store.effort.collectAsState(initial = com.onikki.app.domain.ai.AiEffort.DEFAULT)
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = "AI modeli", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily)
        Text(
            text = "Hamma AI funksiyalar (so'zlar, writing, test, hikoya, yordamchi) shu modelni ishlatadi.",
            color = colors.text.muted(0.55f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        // Where the requests go.
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.background).padding(3.dp)) {
            com.onikki.app.domain.ai.AiProvider.entries.forEach { p ->
                val on = p == provider
                Text(
                    text = p.label,
                    color = if (on) colors.onAccent else colors.text.muted(0.7f),
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = OnIkkiFontFamily,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) colors.accent else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { scope.launch { store.setProvider(p); result = null } }.padding(vertical = 9.dp)
                )
            }
        }
        if (provider == com.onikki.app.domain.ai.AiProvider.OPENROUTER) RouterSection(store, routerKey, routerModel, onChanged = { result = null })
        if (provider == com.onikki.app.domain.ai.AiProvider.ANTHROPIC) Text(text = "Narx — 1 mln token uchun: siz yuborgan / AI yozgan.", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        if (provider == com.onikki.app.domain.ai.AiProvider.ANTHROPIC) AiModel.entries.forEach { m ->
            val on = m == model
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (on) colors.accent.copy(alpha = 0.12f) else colors.background)
                    .border(BorderStroke(if (on) 1.5.dp else 1.dp, if (on) colors.accent else colors.cardBorder), RoundedCornerShape(14.dp))
                    .clickable { scope.launch { store.setModel(m); result = null } }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = if (on) "◉" else "○", color = if (on) colors.accent else colors.text.muted(0.4f), fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = m.label, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                        Text(text = m.price, color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                    }
                    Text(text = m.note + if (m == AiModel.DEFAULT) " · tavsiya" else "", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                }
            }
        }
        if (provider == com.onikki.app.domain.ai.AiProvider.ANTHROPIC) Text(text = "Fikrlash darajasi (effort)", color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 6.dp))
        if (provider == com.onikki.app.domain.ai.AiProvider.OPENROUTER) Unit
        else if (!model.effort) {
            Text(text = "${model.label} da bu sozlama yo'q — u doim tez va qisqa javob beradi.", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        } else {
            com.onikki.app.domain.ai.AiEffort.entries.forEach { e ->
                val on = e == effort
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) colors.accent.copy(alpha = 0.12f) else colors.background)
                        .border(BorderStroke(if (on) 1.5.dp else 1.dp, if (on) colors.accent else colors.cardBorder), RoundedCornerShape(14.dp))
                        .clickable { scope.launch { store.setEffort(e); result = null } }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = if (on) "◉" else "○", color = if (on) colors.accent else colors.text.muted(0.4f), fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = e.label, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                        Text(text = e.note, color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                    }
                }
            }
        }
        if (key.isNullOrBlank()) {
            Text(text = if (provider == com.onikki.app.domain.ai.AiProvider.OPENROUTER) "OpenRouter kalitini kiriting (sk-or-...)" else "Avval yuqorida Claude API kalitini kiriting", color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        } else {
            OnIkkiButton(
                text = if (testing) "Tekshirilmoqda…" else "🔌 Ulanishni tekshirish",
                onClick = {
                    if (!testing) scope.launch {
                        testing = true
                        result = null
                        val started = System.currentTimeMillis()
                        result = when (val r = ai.testConnection()) {
                            is AiOutcome.Ok -> true to "✓ Ishlayapti · " + (if (provider == com.onikki.app.domain.ai.AiProvider.OPENROUTER) "OpenRouter · ${com.onikki.app.domain.ai.RouterModels.labelOf(routerModel)}" else model.label + if (model.effort) " · ${effort.label}" else "") + " · ${(System.currentTimeMillis() - started) / 100 / 10.0} s da javob berdi: \"${r.value.take(120)}\""
                            is AiOutcome.Failed -> false to "✗ ${r.message}"
                            AiOutcome.NoKey -> false to "✗ Kalit kiritilmagan"
                            AiOutcome.Offline -> false to "✗ Internet yo'q"
                        }
                        testing = false
                    }
                },
                variant = OnIkkiButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth()
            )
        }
        result?.let { (ok, text) -> Text(text = text, color = if (ok) colors.accent else colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
    }
}

/** The same card in a sheet (opened with ⚙ in AI yordamchi). */
@Composable
fun AiModelSheet(onDismiss: () -> Unit) {
    OnIkkiSheet(title = "🤖 AI sozlamalari", onDismiss = onDismiss) {
        AiModelCard()
        Text(
            text = "Kalitni o'zgartirish yoki o'chirish: Profil → Sozlamalar → AI (Claude).",
            color = LocalOnIkkiColors.current.text.muted(0.5f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}

/** OpenRouter: its key (sk-or-...), a ready model or any model id from openrouter.ai/models. */
@Composable
private fun RouterSection(store: ApiKeyStore, routerKey: String?, routerModel: String, onChanged: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    val scope = rememberCoroutineScope()
    var keyText by remember { mutableStateOf("") }
    var custom by remember(routerModel) { mutableStateOf(if (com.onikki.app.domain.ai.RouterModels.PRESETS.none { it.id == routerModel }) routerModel else "") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (routerKey.isNullOrBlank()) "Kalit kiritilmagan" else "Kalit: ${routerKey.take(10)}…${routerKey.takeLast(4)}",
            color = if (routerKey.isNullOrBlank()) colors.warmAccent else colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily
        )
        androidx.compose.material3.OutlinedTextField(
            value = keyText,
            onValueChange = { keyText = it.trim() },
            singleLine = true,
            label = { Text(if (routerKey.isNullOrBlank()) "OpenRouter kaliti (sk-or-...)" else "Yangi kalit (almashtirish uchun)") },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (keyText.isNotBlank()) OnIkkiButton(
            text = "Kalitni saqlash",
            onClick = { scope.launch { store.setRouterKey(keyText); keyText = ""; onChanged() } },
            modifier = Modifier.fillMaxWidth()
        )
        Text(text = "Model", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(top = 4.dp))
        com.onikki.app.domain.ai.RouterModels.PRESETS.forEach { m ->
            val on = m.id == routerModel
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (on) colors.accent.copy(alpha = 0.12f) else colors.background)
                    .border(BorderStroke(if (on) 1.5.dp else 1.dp, if (on) colors.accent else colors.cardBorder), RoundedCornerShape(14.dp))
                    .clickable { scope.launch { store.setRouterModel(m.id); onChanged() } }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = if (on) "◉" else "○", color = if (on) colors.accent else colors.text.muted(0.4f), fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = m.label, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = OnIkkiFontFamily)
                    Text(text = m.note, color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                }
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = custom,
            onValueChange = { custom = it.trim() },
            singleLine = true,
            label = { Text("Boshqa model ID (masalan openai/gpt-5)") },
            modifier = Modifier.fillMaxWidth()
        )
        if (custom.isNotBlank() && custom != routerModel) OnIkkiButton(
            text = "Shu modelni tanlash",
            onClick = { scope.launch { store.setRouterModel(custom); onChanged() } },
            variant = OnIkkiButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth()
        )
        Text(text = "Hozirgi model: $routerModel", color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
    }
}
