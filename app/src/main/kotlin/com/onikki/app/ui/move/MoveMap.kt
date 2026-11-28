package com.onikki.app.ui.move

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.onikki.app.domain.move.MoveDay
import com.onikki.app.domain.move.Place
import com.onikki.app.domain.move.PlaceTotal
import com.onikki.app.domain.move.Places
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.components.OnIkkiSheet
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

private const val ASSET_HOST = "appassets.androidplatform.net"

/** One day's totals for the week chart. */
data class WeekDay(val date: LocalDate, val steps: Int, val meters: Double, val inactiveMinutes: Long)

/** The day's data as the map page wants it (coordinates are [lon, lat]). */
internal fun mapJson(day: MoveDay, track: List<com.onikki.app.domain.move.TrackPoint>, places: List<Place>): String {
    fun coords(list: List<com.onikki.app.domain.move.TrackPoint>) = JSONArray().apply { list.forEach { put(JSONArray().put(it.lon).put(it.lat)) } }
    val o = JSONObject()
    o.put("track", coords(track))
    // A move is cut where nothing was recorded for a while (the phone stopped us): that part is drawn dashed.
    val gaps = JSONArray()
    o.put("moves", JSONArray().apply {
        day.moves.forEachIndexed { i, m ->
            val (parts, holes) = splitGaps(m.path)
            parts.forEach { part -> put(JSONObject().put("mode", m.mode.name).put("idx", i).put("path", coords(part))) }
            holes.forEach { (a, b) -> gaps.put(JSONArray().put(JSONArray().put(a.lon).put(a.lat)).put(JSONArray().put(b.lon).put(b.lat))) }
        }
    })
    o.put("gaps", gaps)
    o.put("stays", JSONArray().apply {
        day.stays.forEach { s ->
            val p = Places.at(s.lat, s.lon, places)
            val time = "${hmText(s.start)}–${hmText(s.end)}"
            put(JSONObject()
                .put("lon", s.lon).put("lat", s.lat)
                .put("label", (p?.name?.let { "$it · " } ?: "") + durText(s.minutes))
                .put("info", (p?.name ?: "Joy") + " · " + time + " · " + durText(s.minutes) + if (s.steps > 0) " · ${s.steps} qadam" else "")
                .put("named", p != null))
        }
    })
    return o.toString()
}

/** Pieces of a path recorded without long breaks, and the breaks (from, to) — over 3 min and 300 m apart. */
internal fun splitGaps(path: List<com.onikki.app.domain.move.TrackPoint>): Pair<List<List<com.onikki.app.domain.move.TrackPoint>>, List<Pair<com.onikki.app.domain.move.TrackPoint, com.onikki.app.domain.move.TrackPoint>>> {
    val parts = ArrayList<List<com.onikki.app.domain.move.TrackPoint>>()
    val holes = ArrayList<Pair<com.onikki.app.domain.move.TrackPoint, com.onikki.app.domain.move.TrackPoint>>()
    var cur = ArrayList<com.onikki.app.domain.move.TrackPoint>()
    path.forEach { p ->
        val last = cur.lastOrNull()
        if (last != null && p.t - last.t > 3 * 60_000 && com.onikki.app.domain.move.MovementAnalysis.meters(last.lat, last.lon, p.lat, p.lon) > 300) {
            holes += last to p
            if (cur.size > 1) parts += cur
            cur = ArrayList()
        }
        cur += p
    }
    if (cur.size > 1) parts += cur
    return parts to holes
}

/** The OpenFreeMap map (same "liberty" style as the CRM) drawn in a WebView; a tap on a place opens [onStay]. */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun MoveMap(json: String, focus: Int?, onStay: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tap by rememberUpdatedState(onStay)
    var loaded by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                // With the default wrap_content height the page's own height is 0 (it grows to its content),
                // so the map had no room: the WebView fills the box Compose gives it.
                layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                addJavascriptInterface(object {
                    @JavascriptInterface fun stay(i: Int) { post { tap(i) } }
                }, "Android")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView?, url: String?) { loaded = true }

                    // The page and MapLibre come from the app's assets under an https origin (workers and CORS behave as on the web).
                    override fun shouldInterceptRequest(v: WebView?, request: WebResourceRequest): WebResourceResponse? {
                        val url = request.url
                        if (url.host != ASSET_HOST) return null
                        val path = url.path.orEmpty().removePrefix("/")
                        val mime = when {
                            path.endsWith(".html") -> "text/html"
                            path.endsWith(".js") -> "application/javascript"
                            path.endsWith(".css") -> "text/css"
                            else -> "application/octet-stream"
                        }
                        return runCatching { WebResourceResponse(mime, "utf-8", ctx.assets.open(path)) }.getOrNull()
                    }
                }
                // The map takes its own drags instead of the page scrolling.
                setOnTouchListener { v, e ->
                    if (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE) v.parent?.requestDisallowInterceptTouchEvent(true)
                    false
                }
                loadUrl("https://$ASSET_HOST/move_map.html")
                view = this
            }
        }
    )
    LaunchedEffect(json, loaded) {
        if (loaded) view?.evaluateJavascript("show($json)", null)
    }
    LaunchedEffect(focus, json, loaded) {
        if (loaded) view?.evaluateJavascript("focus(${focus ?: -1})", null)
    }
    DisposableEffect(Unit) { onDispose { view?.destroy() } }
}

@Composable
internal fun PlacesCard(totals: List<PlaceTotal>, onName: (PlaceTotal) -> Unit) {
    val colors = LocalOnIkkiColors.current
    MoveCard {
        Text(text = "🏠 JOYLAR", color = colors.accent, style = OnIkkiType.kicker)
        if (totals.isEmpty()) Text(text = "Bu kun bir joyda 10 daqiqadan ko'p turilmagan.", color = colors.text.muted(0.5f), fontSize = 13.sp, fontFamily = OnIkkiFontFamily)
        val max = totals.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
        totals.forEachIndexed { i, t ->
            Column(modifier = Modifier.fillMaxWidth().clickable { onName(t) }.padding(vertical = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = t.place?.name ?: "Joy ${i + 1} · nom bering ✏️",
                        color = if (t.place != null) colors.text else colors.text.muted(0.6f),
                        fontSize = 14.sp,
                        fontWeight = if (t.place != null) FontWeight.SemiBold else FontWeight.Normal,
                        fontFamily = OnIkkiFontFamily,
                        modifier = Modifier.weight(1f)
                    )
                    Text(text = durText(t.minutes) + if (t.visits > 1) " · ${t.visits} marta" else "", color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
                }
                Box(modifier = Modifier.fillMaxWidth().padding(top = 3.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(colors.background)) {
                    Box(modifier = Modifier.fillMaxWidth(t.minutes.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(colors.accent))
                }
            }
        }
    }
}

/** Naming a spot: suggestions or own text; an already named place can be renamed or forgotten. */
@Composable
internal fun NamePlaceSheet(current: Place?, onSave: (String) -> Unit, onForget: () -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.name.orEmpty()) }
    OnIkkiSheet(title = if (current == null) "Joyga nom bering" else "Joy: ${current.name}", onDismiss = onDismiss) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("🏠 Uy", "🎓 Universitet", "🛏 Yotoqxona", "💼 Ish", "🕌 Masjid", "🏋️ Sport zal", "🍽 Oshxona", "🛒 Do'kon").forEach { s ->
                FilterChip(selected = text == s, onClick = { text = s }, label = { Text(s) })
            }
        }
        OutlinedTextField(value = text, onValueChange = { text = it.take(40) }, singleLine = true, label = { Text("Nomi") }, modifier = Modifier.fillMaxWidth())
        OnIkkiButton(text = "Saqlash", onClick = { if (text.isNotBlank()) onSave(text.trim()) }, modifier = Modifier.fillMaxWidth())
        if (current != null) OnIkkiButton(text = "Bu joyni unutish", onClick = onForget, variant = OnIkkiButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        Text(text = "Shu joydan ${Places.RADIUS.toInt()} m ichidagi barcha kunlar shu nom bilan ko'rinadi.", color = LocalOnIkkiColors.current.text.muted(0.5f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily, modifier = Modifier.padding(bottom = 12.dp))
    }
}

/** The last 7 days: steps as bars, sitting hours under them; a tap opens that day. */
@Composable
internal fun WeekCard(week: List<WeekDay>, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    val colors = LocalOnIkkiColors.current
    MoveCard {
        Text(text = "📊 HAFTA", color = colors.accent, style = OnIkkiType.kicker)
        val max = week.maxOfOrNull { it.steps }?.coerceAtLeast(1) ?: 1
        Row(modifier = Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            week.forEach { w ->
                Column(modifier = Modifier.weight(1f).fillMaxHeight().clickable { onPick(w.date) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(text = if (w.steps >= 1000) "%.1fk".format(w.steps / 1000.0) else "${w.steps}", color = colors.text.muted(0.6f), fontSize = 10.sp, fontFamily = OnIkkiFontFamily)
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false).height((90 * w.steps.toFloat() / max).coerceAtLeast(2f).dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(if (w.date == selected) colors.accent else colors.accent.copy(alpha = 0.35f))
                    )
                    Text(text = weekdayShort(w.date), color = if (w.date == selected) colors.text else colors.text.muted(0.55f), fontSize = 11.sp, fontFamily = OnIkkiFontFamily)
                }
            }
        }
        val avg = if (week.isEmpty()) 0 else week.sumOf { it.steps } / week.size
        val sit = if (week.isEmpty()) 0L else week.sumOf { it.inactiveMinutes } / week.size
        Text(
            text = "O'rtacha: ${"%,d".format(avg).replace(',', ' ')} qadam · ${"%.1f".format(week.sumOf { it.meters } / 1000)} km jami · kuniga ~${durText(sit)} harakatsiz",
            color = colors.text.muted(0.6f), fontSize = 12.sp, fontFamily = OnIkkiFontFamily
        )
        if (avg in 1 until 6000) Text(text = "Sog'liq uchun kuniga kamida 7–8 ming qadam tavsiya qilinadi.", color = colors.warmAccent, fontSize = 12.sp, fontFamily = OnIkkiFontFamily)
    }
}

private fun weekdayShort(d: LocalDate): String = listOf("Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya")[d.dayOfWeek.value - 1]
