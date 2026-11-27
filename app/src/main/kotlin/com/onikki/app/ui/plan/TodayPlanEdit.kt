package com.onikki.app.ui.plan

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.domain.plan.BlockGuide
import com.onikki.app.domain.plan.DayBlock
import com.onikki.app.domain.plan.DayPack
import com.onikki.app.domain.plan.EnglishField
import com.onikki.app.domain.plan.GuideAction
import com.onikki.app.domain.plan.ItemSource
import com.onikki.app.domain.plan.PackSection
import com.onikki.app.domain.plan.PlanItem
import com.onikki.app.domain.vocab.ImportedWord
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.components.SheetErrorText
import com.onikki.app.ui.components.SheetFieldLabel
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted

/**
 * A block opened: first exactly what the plan (Excel) says for this day, then the material prepared
 * for it, then — folded away — how to go about it. Everything the user sees here can be edited.
 */
@Composable
internal fun BlockContent(blk: DayBlock, item: PlanItem, s: TodayPlanState, viewModel: TodayPlanViewModel, onAction: (GuideAction) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val kind = blk.block.kind
    val guide = BlockGuide.explain(blk, s.english, s.plan?.tips.orEmpty())
    var editField by rememberSaveable(item.key) { mutableStateOf<EnglishField?>(null) }
    var editSection by rememberSaveable(item.key) { mutableStateOf<PackSection?>(null) }
    var editWords by rememberSaveable(item.key) { mutableStateOf(false) }
    var howTo by rememberSaveable(item.key) { mutableStateOf(false) }

    if (item.source == ItemSource.MOVED) {
        Text(text = "Rejada: ${span(blk.start, blk.end)} edi", color = colors.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }

    // 1. The plan's own words for this day.
    Section("📋 REJADA (EXCEL)") {
        DayPack.planText(kind, blk.block.title, s.english).forEach { (field, text) ->
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    field?.let { Text(text = it.label, color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily) }
                    Text(text = text, color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                }
                if (field != null) EditMark { editField = field }
            }
        }
    }

    // 2. What was prepared for it.
    val section = DayPack.sectionFor(kind)
    val isVocab = kind == com.onikki.app.domain.plan.BlockKind.VOCAB && !blk.block.title.lowercase().contains("takrorlash")
    if (isVocab) {
        Section("📦 BUGUNGI SO'ZLAR") {
            if (s.words.isEmpty()) {
                Text(text = "Hali tayyorlanmagan", color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Text(text = s.words.mapIndexed { i, w -> "${i + 1}. ${w.english} — ${w.uzbek}" }.joinToString("\n"), color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                    EditMark { editWords = true }
                }
            }
            s.wordsError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
        }
    }
    if (section != null && s.english != null) {
        Section("📦 ${section.label.uppercase()}") {
            val text = s.pack[section]
            if (text == null) {
                Text(text = "Hali tayyorlanmagan — AI bir marta tayyorlaydi, keyin internetsiz ochiladi va o'zgartirsa bo'ladi.", color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                OnIkkiButton(
                    text = if (s.preparing != null) "Tayyorlanmoqda…" else "✨ Shu kunni tayyorlash",
                    onClick = viewModel::prepareShownDay,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Text(text = text, color = colors.text, fontSize = 14.sp, lineHeight = 21.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.weight(1f))
                    EditMark { editSection = section }
                }
            }
        }
    }
    s.prepareError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }

    guide.links.forEach { (label, url) ->
        Text(
            text = "🔗 $label",
            color = colors.accent,
            fontSize = 14.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.padding(vertical = 4.dp)
        )
    }
    guide.actions.forEach { action ->
        when {
            action == GuideAction.VOCAB_AI && s.words.isNotEmpty() -> Unit
            action == GuideAction.VOCAB_AI -> OnIkkiButton(text = if (s.wordsLoading) "AI so'zlarni tuzyapti…" else action.label, onClick = { onAction(action) }, modifier = Modifier.fillMaxWidth())
            else -> OnIkkiButton(text = action.label, onClick = { onAction(action) }, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        }
    }

    // 3. How to go about it — folded, so the plan itself stays in front.
    if (guide.steps.isNotEmpty()) {
        Text(
            text = (if (howTo) "▲" else "▼") + " 💡 Qanday bajarish (maslahat)",
            color = colors.text.muted(0.6f),
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { howTo = !howTo }.padding(vertical = 6.dp)
        )
        if (howTo) guide.steps.forEachIndexed { i, step ->
            Text(text = "${i + 1}. $step", color = colors.text.muted(0.8f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        }
    }

    editField?.let { f ->
        val current = DayPack.planText(kind, blk.block.title, s.english).firstOrNull { it.first == f }?.second.orEmpty()
        TextEditSheet(title = "✎ ${f.label}", initial = current, hint = "O'zgarish Excel'ni qayta yuklaguningizcha saqlanadi", onDismiss = { editField = null }) {
            viewModel.editEnglish(f, it); editField = null
        }
    }
    editSection?.let { sec ->
        TextEditSheet(title = "✎ ${sec.label}", initial = s.pack[sec].orEmpty(), hint = "Bo'sh qoldirsangiz o'chadi va qayta tayyorlash mumkin", onDismiss = { editSection = null }) {
            viewModel.savePackSection(sec, it); editSection = null
        }
    }
    if (editWords) WordsSheet(s.words, onDismiss = { editWords = false }) { viewModel.saveWords(it); editWords = false }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.background)
            .border(BorderStroke(1.dp, colors.cardBorder), RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = title, color = colors.accent, style = OnIkkiType.kicker)
        content()
    }
}

@Composable
private fun EditMark(onClick: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Text(text = "✎", color = colors.text.muted(0.6f), fontSize = 17.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp))
}

@Composable
internal fun TextEditSheet(title: String, initial: String, hint: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable(title) { mutableStateOf(initial) }
    OnIkkiSheet(title = title, onDismiss = onDismiss) {
        OutlinedTextField(value = text, onValueChange = { text = it.take(4000) }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Text(text = hint, color = LocalOnIkkiColors.current.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        OnIkkiButton(text = "Saqlash", onClick = { onSave(text) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

/** The day's words, one per line "english | o'zbekcha | misol", edited as text. */
@Composable
private fun WordsSheet(words: List<ImportedWord>, onDismiss: () -> Unit, onSave: (List<ImportedWord>) -> Unit) {
    val initial = remember(words) { words.joinToString("\n") { listOfNotNull(it.english, it.uzbek, it.example).joinToString(" | ") } }
    var text by rememberSaveable { mutableStateOf(initial) }
    OnIkkiSheet(title = "✎ Bugungi so'zlar", onDismiss = onDismiss) {
        Text(
            text = "Har qatorda bitta so'z: english | o'zbekcha | misol (ixtiyoriy). Qatorni o'chirsangiz — so'z ham o'chadi, yangi qator — yangi so'z.",
            color = LocalOnIkkiColors.current.text.muted(0.55f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        OutlinedTextField(value = text, onValueChange = { text = it.take(6000) }, minLines = 8, modifier = Modifier.fillMaxWidth())
        val parsed = com.onikki.app.domain.vocab.VocabImport.parse(text)
        Text(text = "${parsed.size} ta so'z", color = LocalOnIkkiColors.current.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
        OnIkkiButton(text = "Saqlash", onClick = { onSave(parsed) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}

/** Editing a plan block: name and time, for this day only or every week; or removing it from the week. */
@Composable
internal fun BlockEditSheet(item: PlanItem, onDismiss: () -> Unit, onSave: (String, String, String, Boolean) -> String?, onDeleteWeekly: () -> Unit) {
    val b = item.block ?: return
    var title by rememberSaveable(item.key) { mutableStateOf(item.title) }
    var start by rememberSaveable(item.key) { mutableStateOf(hhmm(item.start)) }
    var end by rememberSaveable(item.key) { mutableStateOf(hhmm(if (item.end == java.time.LocalTime.MAX) DayPack.endOf(b.block) else item.end)) }
    var weekly by rememberSaveable(item.key) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(item.key) { mutableStateOf(false) }
    var error by rememberSaveable(item.key) { mutableStateOf<String?>(null) }
    OnIkkiSheet(title = "✎ Blokni tahrirlash", onDismiss = onDismiss) {
        SheetFieldLabel("Nomi")
        OutlinedTextField(value = title, onValueChange = { title = it.take(120) }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                SheetFieldLabel("Boshlanishi")
                OutlinedTextField(value = start, onValueChange = { start = it.take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Column(modifier = Modifier.weight(1f)) {
                SheetFieldLabel("Tugashi")
                OutlinedTextField(value = end, onValueChange = { end = it.take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        SheetFieldLabel("Qachon uchun")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !weekly, onClick = { weekly = false }, label = { Text("Faqat shu kun") })
            FilterChip(selected = weekly, onClick = { weekly = true }, label = { Text("Har hafta") })
        }
        SheetErrorText(error)
        OnIkkiButton(text = "Saqlash", onClick = { error = onSave(title, start, end, weekly) }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp))
        OnIkkiButton(
            text = if (confirmDelete) "Rostdan har haftadan o'chirilsinmi?" else "🗑 Har haftadan o'chirish",
            onClick = { if (confirmDelete) onDeleteWeekly() else confirmDelete = true },
            variant = OnIkkiButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        )
    }
}

/** "📦 Haftani tayyorlash": how many days of the week are ready, and one button for the rest. */
@Composable
internal fun WeekPrepareCard(s: TodayPlanState, viewModel: TodayPlanViewModel) {
    if (s.weekDays == 0) return
    val colors = LocalOnIkkiColors.current
    val left = s.weekDays - s.weekReady
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = "📦 BU HAFTA: ${s.weekReady}/${s.weekDays} KUN TAYYOR", color = if (left == 0) colors.accent else colors.text.muted(0.6f), style = OnIkkiType.kicker)
        val p = s.preparing
        when {
            p != null -> Text(text = "Tayyorlanmoqda: ${p.first + 1}/${p.second}-kun… (ilovani yopmang)", color = colors.text, fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
            left == 0 -> Text(text = "Har kunning 20 so'zi, grammatika izohi, speaking va writing namunasi tayyor — internetsiz ochiladi.", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            else -> {
                Text(
                    text = "AI qolgan $left kunga 20 so'z, grammatika izohi, speaking va writing namunasini bir marta tayyorlab qo'yadi. Keyin hammasi internetsiz ochiladi va o'zgartirsa bo'ladi.",
                    color = colors.text.muted(0.6f),
                    fontSize = 13.sp,
                    fontFamily = OnIkkiFontFamily
                )
                OnIkkiButton(text = "✨ Haftani tayyorlash (~\$${"%.2f".format(left * 0.05)})", onClick = viewModel::prepareWeek, modifier = Modifier.fillMaxWidth())
            }
        }
        s.prepareError?.let { Text(text = it, color = colors.warmAccent, fontSize = 13.sp, fontFamily = OnIkkiFontFamily) }
    }
}

/** "⏱ Uzaytirish": the item took longer — how much, and whether what comes after moves on too. */
@Composable
internal fun ExtendSheet(item: PlanItem, onDismiss: () -> Unit, onExtend: (Long, Boolean) -> Unit) {
    var minutes by rememberSaveable(item.key) { mutableStateOf(15L) }
    var shift by rememberSaveable(item.key) { mutableStateOf(true) }
    val colors = LocalOnIkkiColors.current
    OnIkkiSheet(title = "⏱ \"${item.title}\" cho'zildi", onDismiss = onDismiss) {
        Text(text = "Rejada: ${span(item.start, item.end)}. Qancha uzaytiramiz?", color = colors.text.muted(0.6f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15L, 30L, 45L, 60L).forEach { m -> FilterChip(selected = m == minutes, onClick = { minutes = m }, label = { Text("+$m daq") }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = shift, onClick = { shift = true }, label = { Text("Keyingi ishlar ham surilsin") })
            FilterChip(selected = !shift, onClick = { shift = false }, label = { Text("Faqat shu ish") })
        }
        Text(
            text = if (shift) "Ortidan keladigan ishlar ${minutes} daqiqagacha suriladi — birinchi bo'sh vaqt kechikishni yutadi."
            else "Faqat shu ish uzayadi; ustiga tushgan ish ⚠ to'qnashuv bilan ko'rsatiladi.",
            color = colors.text.muted(0.5f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = "Uzaytirish", onClick = { onExtend(minutes, shift) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}
