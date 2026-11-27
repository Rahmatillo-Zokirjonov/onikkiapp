package com.onikki.app.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onikki.app.domain.plan.BLOCK_CATEGORIES
import com.onikki.app.domain.plan.DayPack
import com.onikki.app.domain.plan.RoutineBlock
import com.onikki.app.domain.plan.WeekEdit
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.components.SheetErrorText
import com.onikki.app.ui.components.SheetFieldLabel
import com.onikki.app.ui.components.SubScreenHeader
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import com.onikki.app.ui.util.weekdayAbbrUz
import com.onikki.app.ui.util.weekdayNameUz
import java.time.DayOfWeek

/** "🗓 Haftalik reja": the routine built by hand — each weekday's blocks, add / edit / copy a day. */
@Composable
internal fun WeekEditorScreen(s: TodayPlanState, viewModel: TodayPlanViewModel, onBack: () -> Unit) {
    val colors = LocalOnIkkiColors.current
    var day by rememberSaveable { mutableStateOf(s.date.dayOfWeek) }
    var editing by remember { mutableStateOf<RoutineBlock?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var copying by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var addAt by remember { mutableStateOf<java.time.LocalTime?>(null) }
    val plan = s.plan ?: WeekEdit.EMPTY
    val blocks = WeekEdit.blocksOf(plan, day)
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
    Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SubScreenHeader(title = "🗓 Haftalik reja", onBack = onBack)
        ViewSwitch(grid, onChange = { grid = it })
        s.message?.takeIf { it.startsWith("✓") }?.let { m ->
            Text(text = m, color = colors.accent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily, maxLines = 1, modifier = Modifier.clickable(onClick = viewModel::dismissMessage))
        }
        if (grid) Text(
            text = "Bosing — tahrirlash · bosib turib suring — boshqa kun / vaqtga · pastki chiziqni torting — cho'zish · bo'sh joyni bosing — qo'shish",
            color = colors.text.muted(0.5f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily
        )
    }
    if (grid) WeekGrid(
        plan = plan,
        onEdit = { b -> day = b.day; editing = b },
        onAdd = { d, t -> day = d; addAt = t; adding = true },
        onChange = viewModel::changeRoutineBlock,
        modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp, top = 8.dp)
    ) else LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "Har hafta takrorlanadigan kun tartibi. Kunni tanlang, ish qo'shing yoki tahrirlang; tayyor kunni boshqa kunlarga nusxalang. Excel'dan yuklangan reja ham shu yerda o'zgaradi.",
                color = colors.text.muted(0.6f),
                fontSize = 13.sp,
                fontFamily = OnIkkiFontFamily
            )
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayOfWeek.entries.forEach { d ->
                    val n = WeekEdit.blocksOf(plan, d).size
                    FilterChip(selected = d == day, onClick = { day = d }, label = { Text("${weekdayAbbrUz(d)} · $n") })
                }
            }
        }
        item {
            Text(text = "${weekdayNameUz(day).uppercase()} · ${blocks.size} TA ISH", color = colors.accent, style = OnIkkiType.kicker)
        }
        if (blocks.isEmpty()) item {
            Text(text = "Bu kunda hali ish yo'q — pastdan qo'shing yoki boshqa kunni nusxalang", color = colors.text.muted(0.5f), fontSize = 14.sp, fontFamily = OnIkkiFontFamily)
        }
        items(blocks, key = { "${it.start}|${it.title}" }) { b ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).clickable { editing = b }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(kindColor(b.kind)))
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(text = span(b.start, DayPack.endOf(b)) + " · " + b.category, color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                    Text(text = "${b.kind.icon} ${b.title}", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                }
                Text(text = "✎", color = colors.text.muted(0.5f), fontSize = 16.sp)
            }
        }
        item { OnIkkiButton(text = "＋ ${weekdayNameUz(day)}ga ish qo'shish", onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) }
        if (blocks.isNotEmpty()) {
            item { OnIkkiButton(text = "📋 Bu kunni boshqa kunlarga nusxalash", onClick = { copying = true }, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth()) }
            item {
                OnIkkiButton(
                    text = if (confirmClear) "Rostdan ${weekdayNameUz(day).lowercase()}ning hamma ishi o'chirilsinmi?" else "🧹 Kunni tozalash",
                    onClick = { if (confirmClear) { viewModel.clearDay(day); confirmClear = false } else confirmClear = true },
                    variant = OnIkkiButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    }
    if (adding || editing != null) RoutineBlockSheet(
        day = day,
        old = editing,
        startAt = addAt,
        onDismiss = { adding = false; editing = null; addAt = null },
        onSave = { t, st, en, cat -> viewModel.saveRoutineBlock(editing, day, t, st, en, cat).also { if (it == null) { adding = false; editing = null; addAt = null } } },
        onDelete = { editing?.let(viewModel::deleteRoutineBlock); editing = null }
    )
    if (copying) CopyDaySheet(day, onDismiss = { copying = false }) { to, replace -> viewModel.copyDay(day, to, replace); copying = false }
}

@Composable
private fun RoutineBlockSheet(day: DayOfWeek, old: RoutineBlock?, startAt: java.time.LocalTime? = null, onDismiss: () -> Unit, onSave: (String, String, String, String) -> String?, onDelete: () -> Unit) {
    val key = old?.let { "${it.start}|${it.title}" } ?: "new$startAt"
    var title by rememberSaveable(key) { mutableStateOf(old?.title.orEmpty()) }
    var start by rememberSaveable(key) { mutableStateOf(old?.let { hhmm(it.start) } ?: startAt?.let(::hhmm) ?: "09:00") }
    var end by rememberSaveable(key) { mutableStateOf(old?.let { hhmm(DayPack.endOf(it)) } ?: startAt?.plusMinutes(60)?.let(::hhmm) ?: "10:00") }
    var category by rememberSaveable(key) { mutableStateOf(old?.category ?: "O'qish") }
    var error by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable(key) { mutableStateOf(false) }
    OnIkkiSheet(title = if (old == null) "＋ ${weekdayNameUz(day)}: yangi ish" else "✎ ${weekdayNameUz(day)}: ishni tahrirlash", onDismiss = onDismiss) {
        SheetFieldLabel("Nomi")
        OutlinedTextField(value = title, onValueChange = { title = it.take(120) }, placeholder = { Text("masalan: INGLIZ: Grammatika") }, modifier = Modifier.fillMaxWidth())
        Text(
            text = "\"INGLIZ: Grammatika / Lug'at / Listening / Writing\" deb boshlansa — ilova uni ingliz bloki deb taniydi va shu kunning dasturini ko'rsatadi; \"DARS:\" — dars.",
            color = LocalOnIkkiColors.current.text.muted(0.5f),
            fontSize = 11.sp,
            fontFamily = OnIkkiFontFamily
        )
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
        SheetFieldLabel("Toifa")
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BLOCK_CATEGORIES.forEach { c -> FilterChip(selected = c == category, onClick = { category = c }, label = { Text(c) }) }
        }
        SheetErrorText(error)
        OnIkkiButton(text = "Saqlash", onClick = { error = onSave(title, start, end, category) }, modifier = Modifier.fillMaxWidth())
        if (old != null) OnIkkiButton(
            text = if (confirmDelete) "Rostdan o'chirilsinmi?" else "🗑 Har haftadan o'chirish",
            onClick = { if (confirmDelete) onDelete() else confirmDelete = true },
            variant = OnIkkiButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth()
        )
        Box(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CopyDaySheet(from: DayOfWeek, onDismiss: () -> Unit, onCopy: (Set<DayOfWeek>, Boolean) -> Unit) {
    var to by remember { mutableStateOf(emptySet<DayOfWeek>()) }
    var replace by rememberSaveable { mutableStateOf(true) }
    val colors = LocalOnIkkiColors.current
    OnIkkiSheet(title = "📋 ${weekdayNameUz(from)}ni nusxalash", onDismiss = onDismiss) {
        SheetFieldLabel("Qaysi kunlarga")
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.filter { it != from }.forEach { d ->
                FilterChip(selected = d in to, onClick = { to = if (d in to) to - d else to + d }, label = { Text(weekdayAbbrUz(d)) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = to.size == 4 && DayOfWeek.entries.filter { it.value in 1..5 && it != from }.toSet() == to, onClick = { to = DayOfWeek.entries.filter { it.value in 1..5 && it != from }.toSet() }, label = { Text("Ish kunlari") })
            FilterChip(selected = false, onClick = { to = DayOfWeek.entries.filter { it != from }.toSet() }, label = { Text("Hammasi") })
        }
        SheetFieldLabel("U kunlardagi ishlar")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = replace, onClick = { replace = true }, label = { Text("Almashtirilsin") })
            FilterChip(selected = !replace, onClick = { replace = false }, label = { Text("Qolsin, qo'shilsin") })
        }
        Text(
            text = if (replace) "Tanlangan kunlarning eski ishlari o'chadi, o'rniga ${weekdayNameUz(from).lowercase()}ning ishlari tushadi." else "Tanlangan kunlarning ishlari qoladi, ${weekdayNameUz(from).lowercase()}ning ishlari ustiga qo'shiladi.",
            color = colors.text.muted(0.55f),
            fontSize = 12.sp,
            fontFamily = OnIkkiFontFamily
        )
        OnIkkiButton(text = "Nusxalash (${to.size} kun)", onClick = { if (to.isNotEmpty()) onCopy(to, replace) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
        if (to.isEmpty()) Text(text = "Kamida bitta kunni tanlang", color = colors.text.muted(0.45f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, fontWeight = FontWeight.Normal)
    }
}

/** 🗓 Jadval (timetable) or 📋 Ro'yxat (the list as before). */
@Composable
private fun ViewSwitch(grid: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalOnIkkiColors.current
    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface).padding(3.dp)) {
        listOf(true to "🗓 Jadval", false to "📋 Ro'yxat").forEach { (g, label) ->
            val on = g == grid
            Text(
                text = label,
                color = if (on) colors.accent else colors.text.muted(0.65f),
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                fontFamily = OnIkkiFontFamily,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (on) colors.accent.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onChange(g) }.padding(vertical = 8.dp)
            )
        }
    }
}
