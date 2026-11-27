package com.onikki.app.ui.move

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.onikki.app.data.local.MoveStore
import com.onikki.app.data.local.PlanStore
import com.onikki.app.domain.move.BlockCheck
import com.onikki.app.domain.move.PlanMoveCheck
import com.onikki.app.domain.plan.BlockKind
import com.onikki.app.domain.move.MoveDay
import com.onikki.app.domain.move.MoveMode
import com.onikki.app.domain.move.Place
import com.onikki.app.domain.move.PlaceTotal
import com.onikki.app.domain.move.Places
import com.onikki.app.domain.move.TrackPoint
import androidx.compose.foundation.layout.height
import androidx.compose.material3.IconButton
import com.onikki.app.domain.move.MovementAnalysis
import com.onikki.app.service.MoveTrackingService
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

internal fun hmText(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

internal fun durText(min: Long): String = when {
    min < 60 -> "$min daq"
    min % 60 == 0L -> "${min / 60} soat"
    else -> "${min / 60} soat ${min % 60} daq"
}

/** Reja → 📍 Harakat: the day's movement — steps, distance, places, sitting — recorded by itself. */
@Composable
fun MoveRoute() {
    val colors = LocalOnIkkiColors.current
    val context = LocalContext.current
    val store = remember { MoveStore(context) }
    var enabled by remember { mutableStateOf(store.enabled()) }
    var sit by remember { mutableIntStateOf(store.sitReminder()) }
    var refresh by remember { mutableIntStateOf(0) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var places by remember { mutableStateOf(store.places()) }
    var track by remember { mutableStateOf<List<TrackPoint>>(emptyList()) }
    var week by remember { mutableStateOf<List<WeekDay>>(emptyList()) }
    var naming by remember { mutableStateOf<PlaceTotal?>(null) }
    var day by remember { mutableStateOf<MoveDay?>(null) }
    var checks by remember { mutableStateOf<List<BlockCheck>>(emptyList()) }
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    var perms by remember { mutableIntStateOf(0) }
    val hasLocation = remember(perms) { granted(Manifest.permission.ACCESS_FINE_LOCATION) }
    val hasBackground = remember(perms) { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
    val hasSteps = remember(perms) { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || granted(Manifest.permission.ACTIVITY_RECOGNITION) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        perms++
        MoveTrackingService.stop(context)
        MoveTrackingService.ensureStarted(context)
    }
    val askBackground = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { perms++ }

    LaunchedEffect(refresh, date) {
        val (pts, steps) = store.day(date)
        val today = date
        val zone = ZoneId.systemDefault()
        // A past day is analysed to its end, today up to now.
        val now = if (date == LocalDate.now()) System.currentTimeMillis() else date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val d = MovementAnalysis.analyse(pts, steps, until = if (pts.isEmpty() && steps.isEmpty()) null else now)
        day = d
        track = MovementAnalysis.clean(pts)
        // Plan blocks meant for sitting and focusing (classes, study, English) — what really happened then.
        val items = runCatching { PlanStore(context).let { ps -> ps.load()?.let { ps.itemsOn(it, today) } } }.getOrNull().orEmpty()
        val focus = items.filter { it.kind == BlockKind.CLASS || it.kind == BlockKind.STUDY || it.kind?.english == true }
            .map { Triple(it.title, today.atTime(it.start).atZone(zone).toInstant().toEpochMilli(), minOf(now, today.atTime(it.end).atZone(zone).toInstant().toEpochMilli())) }
        checks = if (pts.isEmpty() && steps.isEmpty()) emptyList() else PlanMoveCheck.check(d, steps, focus)
    }
    LaunchedEffect(refresh / 10, date) {
        val end = if (date.isAfter(LocalDate.now().minusDays(6))) LocalDate.now() else date.plusDays(3)
        week = (6 downTo 0).map { end.minusDays(it.toLong()) }.map { dd ->
            val (p, st) = store.day(dd)
            val a = MovementAnalysis.analyse(p, st)
            WeekDay(dd, a.steps, a.meters, a.inactiveMinutes)
        }
    }
    // Fresh numbers while the screen is open.
    LaunchedEffect(Unit) { while (true) { delay(60_000); refresh++ } }

    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "📍 Harakat", color = colors.text, style = OnIkkiType.screenTitle)

        if (!hasLocation || !hasSteps || !hasBackground) MoveCard {
            Text(text = "RUXSATLAR", color = colors.warmAccent, style = OnIkkiType.kicker)
            Text(
                text = "Kun bo'yi yozish uchun joylashuv (\"doim\"), jismoniy faollik (qadamlar) ruxsati kerak. Ma'lumot faqat telefoningizda qoladi.",
                color = colors.text.muted(0.65f),
                fontSize = 13.sp,
                fontFamily = OnIkkiFontFamily
            )
            if (!hasLocation || !hasSteps) OnIkkiButton(
                text = "Joylashuv va qadamlarga ruxsat",
                onClick = {
                    ask.launch(buildList {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                    }.toTypedArray())
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (hasLocation && !hasBackground) OnIkkiButton(
                text = "Joylashuv: \"Har doim ruxsat\" ni tanlang",
                onClick = {
                    if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) askBackground.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        DayPicker(date, onChange = { date = it })
        MoveMap(
            json = day?.let { mapJson(it, track, places) } ?: "{\"track\":[],\"moves\":[],\"stays\":[]}",
            onStay = { i -> day?.stays?.getOrNull(i)?.let { st -> naming = Places.totals(listOf(st), places).firstOrNull() } },
            modifier = Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(18.dp))
        )
        MapLegend()
        day?.let { d -> Stats(d, isToday = date == LocalDate.now()) }

        if (checks.isNotEmpty()) PlanChecks(checks)
        day?.let { d -> PlacesCard(Places.totals(d.stays, places), onName = { naming = it }) }
        day?.let { d -> Timeline(d, places) }
        if (week.isNotEmpty()) WeekCard(week, date, onPick = { date = it })
        MoveCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Kunlik kuzatish", color = colors.text, fontSize = 15.sp, fontFamily = OnIkkiFontFamily)
                    Text(
                        text = if (enabled) "Yoqilgan · o'zi ishlaydi. Turganda kam, yurganda aniqroq yozadi — batareyani tejaydi" else "O'chiq",
                        color = colors.text.muted(0.55f),
                        fontSize = 12.sp,
                        fontFamily = OnIkkiFontFamily
                    )
                }
                Switch(checked = enabled, onCheckedChange = { on ->
                    enabled = on
                    store.setEnabled(on)
                    if (on) MoveTrackingService.ensureStarted(context) else MoveTrackingService.stop(context)
                })
            }
        }

        MoveCard {
            Text(text = "🪑 HARAKATSIZLIK ESLATMASI", color = colors.accent, style = OnIkkiType.kicker)
            Text(text = "Shuncha vaqt yurmasangiz, \"Turing, 5 daqiqa yuring\" deb eslatadi (07:00–23:00).", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 30, 45, 60, 90, 120).forEach { m ->
                    FilterChip(selected = sit == m, onClick = { sit = m; store.setSitReminder(m) }, label = { Text(if (m == 0) "O'chiq" else durText(m.toLong())) })
                }
            }
        }

        Text(
            text = "Ma'lumot faqat telefoningizda saqlanadi (oxirgi 120 kun). Xarita: OpenFreeMap.",
            color = colors.text.muted(0.45f),
            fontSize = 11.sp,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.padding(bottom = 16.dp).clickable { refresh++ }
        )
    }

    naming?.let { t ->
        NamePlaceSheet(
            current = t.place,
            onSave = { name ->
                val list = places.filter { it != t.place } + Place(name, t.place?.lat ?: t.lat, t.place?.lon ?: t.lon)
                places = list; store.setPlaces(list); naming = null
            },
            onForget = { val list = places.filter { it != t.place }; places = list; store.setPlaces(list); naming = null },
            onDismiss = { naming = null }
        )
    }
}

@Composable
private fun DayPicker(date: LocalDate, onChange: (LocalDate) -> Unit) {
    val colors = LocalOnIkkiColors.current
    val today = LocalDate.now()
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(date.minusDays(1)) }, enabled = date.isAfter(today.minusDays(120))) { Text("‹", color = colors.text, fontSize = 26.sp) }
        Text(
            text = when (date) {
                today -> "Bugun"
                today.minusDays(1) -> "Kecha"
                else -> "${date.dayOfMonth} ${com.onikki.app.ui.util.monthNameUz(date.monthValue)}, ${com.onikki.app.ui.util.weekdayNameUz(date.dayOfWeek)}"
            },
            color = colors.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = OnIkkiFontFamily,
            modifier = Modifier.weight(1f).clickable { onChange(today) },
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        IconButton(onClick = { onChange(date.plusDays(1)) }, enabled = date.isBefore(today)) { Text("›", color = if (date.isBefore(today)) colors.text else colors.text.muted(0.25f), fontSize = 26.sp) }
    }
}

@Composable
private fun MapLegend() {
    val colors = LocalOnIkkiColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("🟢 piyoda", "🟠 tez", "🔵 transport", "🏷 joy · vaqt").forEach {
            Text(text = it, color = colors.text.muted(0.6f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        }
    }
}

@Composable
internal fun MoveCard(content: @Composable () -> Unit) {
    val colors = LocalOnIkkiColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun Stats(d: MoveDay, isToday: Boolean) {
    val colors = LocalOnIkkiColors.current
    MoveCard {
        Text(text = if (isToday) "BUGUN" else "SHU KUNI", color = colors.accent, style = OnIkkiType.kicker)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("👣 Qadam", "%,d".format(d.steps).replace(',', ' '), Modifier.weight(1f))
            Tile("📏 Masofa", "%.1f km".format(d.meters / 1000), Modifier.weight(1f))
            Tile("🏃 Faol", durText(d.activeMinutes.toLong()), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("🪑 Harakatsiz", durText(d.inactiveMinutes), Modifier.weight(1f))
            Tile("⏳ Eng uzun", durText(d.longestInactive), Modifier.weight(1f))
            Tile("⚡ Maks tezlik", "%.0f km/s".format(d.maxKmh), Modifier.weight(1f))
        }
        if (d.longestInactive >= 120) Text(text = "${if (isToday) "Bugun" else "Shu kuni"} ${durText(d.longestInactive)} uzluksiz o'tirdingiz — har soatda bir oz yurish sog'liq uchun muhim.", color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    val colors = LocalOnIkkiColors.current
    Column(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(colors.background).padding(10.dp)) {
        Text(text = label, color = colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
        Text(text = value, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = OnIkkiFontFamily)
    }
}

/** Places and trips of the day in time order. */
@Composable
private fun Timeline(d: MoveDay, places: List<Place>) {
    val colors = LocalOnIkkiColors.current
    val rows = (d.stays.map { s -> Triple(s.start, s.end, "📍 ${Places.at(s.lat, s.lon, places)?.name ?: "Bir joyda"} · ${durText(s.minutes)}" + (if (s.steps > 0) " · ${s.steps} qadam" else "")) } +
        d.moves.map { m -> Triple(m.start, m.end, "${m.mode.icon} ${m.mode.label} · ${"%.1f".format(m.meters / 1000)} km · ${"%.0f".format(m.avgKmh)} km/s" + (if (m.steps > 0) " · ${m.steps} qadam" else "")) })
        .sortedBy { it.first }
    MoveCard {
        Text(text = "KUN VAQT CHIZIG'I", color = colors.text.muted(0.55f), style = OnIkkiType.kicker)
        if (rows.isEmpty()) Text(text = "Hali yetarli ma'lumot yo'q — kuzatish yoqilgach, bir necha soatda chiqadi.", color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        rows.forEach { (start, end, text) ->
            Row {
                Text(text = "${hmText(start)}–${hmText(end)}", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.width(92.dp))
                Text(text = text, color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
            }
        }
    }
}

/** Dars / o'qish vaqtida nima bo'lgan: "bu vaqtda harakatlanayotgan edingiz". */
@Composable
private fun PlanChecks(checks: List<BlockCheck>) {
    val colors = LocalOnIkkiColors.current
    MoveCard {
        Text(text = "📋 REJA BILAN SOLISHTIRISH", color = colors.accent, style = OnIkkiType.kicker)
        val off = checks.count { it.moving }
        Text(
            text = if (off == 0) "Dars va o'qish vaqtlarida joyingizda bo'ldingiz 👍" else "$off ta dars/o'qish vaqtida harakatda bo'lgansiz",
            color = if (off == 0) colors.text.muted(0.6f) else colors.warmAccent,
            fontSize = 13.sp,
            fontFamily = OnIkkiFontFamily
        )
        checks.forEach { c ->
            Row {
                Text(text = "${hmText(c.start)}–${hmText(c.end)}", color = colors.text.muted(0.55f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.width(92.dp))
                Column {
                    Text(text = (if (c.moving) "⚠️ " else "✅ ") + c.title, color = colors.text, fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
                    if (c.moving) {
                        val parts = buildList {
                            if (c.walkMinutes > 0) add("${c.walkMinutes} daq yurgansiz")
                            if (c.meters >= 50) add("%.1f km".format(c.meters / 1000))
                            if (c.steps > 0) add("${c.steps} qadam")
                            c.moves.firstOrNull { it.mode == MoveMode.VEHICLE }?.let { add("🚌 transportda") }
                        }
                        Text(text = "Bu vaqtda harakatlanayotgan edingiz: " + parts.joinToString(" · "), color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                    }
                }
            }
        }
    }
}
