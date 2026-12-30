package com.cinematic.os

import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.os.SystemClock
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The widgets with a style of their own. Everything they show is real; where the tablet does not tell, they say so. */

private val locale get() = if (malay) Locale("ms", "MY") else Locale.ENGLISH
private fun LocalDateTime.say(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, locale))
private fun Color.orElse(c: Color) = if (alpha == 0f) c else this

/** The time, once a second while it is seen. */
@Composable
fun rememberSecond(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    WhileVisible(Unit) { while (true) { now = LocalDateTime.now(); delay(1000L - System.currentTimeMillis() % 1000 + 15) } }
    return now
}
fun skyIcon(code: Int, day: Boolean) = when { code >= 95 -> "storm"; code in 51..67 || code in 80..82 -> "wet"; code <= 1 -> if (day) "sun" else "moon"; code == 2 -> if (day) "part" else "partnight"; else -> "clouds" }
fun skyName(code: Int) = when { code >= 95 -> say("Thunderstorm", "Ribut petir"); code in 51..67 || code in 80..82 -> say("Rain", "Hujan"); code <= 1 -> say("Clear", "Cerah"); code == 2 -> say("Partly cloudy", "Separa berawan"); code in 45..48 -> say("Fog", "Kabus"); else -> say("Cloudy", "Mendung") }

fun DrawScope.clockHands(now: LocalDateTime, ink: Color, accent: Color, seconds: Boolean) {
    val u = size.minDimension / 100
    fun hand(turn: Float, tail: Float, tip: Float, w: Float, c: Color) = rotate(turn) { drawLine(c, center.copy(y = center.y + tail * u), center.copy(y = center.y - tip * u), w * u, StrokeCap.Round) }
    hand(now.hour % 12 * 30f + now.minute / 2f, 5f, 21f, 4.4f, ink); hand(now.minute * 6f + now.second / 10f, 6f, 33f, 2.9f, ink); if (seconds) hand(now.second * 6f, 12f, 36f, 1.2f, accent)
    drawCircle(accent, 3 * u)
}
@Composable
fun Dial(big: Boolean, ink: Color, accent: Color, modifier: Modifier = Modifier) {
    val now = rememberSecond()
    Box(modifier.semantics { contentDescription = now.say("HH:mm") }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val u = size.minDimension / 100
            repeat(if (big) 60 else 12) { k -> val m = if (big) k % 5 == 0 else k % 3 == 0
                rotate(k * if (big) 6f else 30f) { drawLine(ink.copy(alpha = if (m) 1f else .55f), center.copy(y = center.y - 45 * u), center.copy(y = center.y - (if (m) 39f else if (big) 42f else 40.5f) * u), (if (m) 2f else if (big) .7f else 1.3f) * u, StrokeCap.Round) } }
        }
        if (big) BoxWithConstraints(Modifier.fillMaxSize()) { val s = minOf(maxWidth, maxHeight); listOf(12 to Alignment.TopCenter, 3 to Alignment.CenterEnd, 6 to Alignment.BottomCenter, 9 to Alignment.CenterStart).forEach { (n, at) -> Big(s.value * .1f / LocalLetter.current.factor, "$n", Modifier.align(at).padding(s * .15f), ink) } }
        Canvas(Modifier.fillMaxSize()) { clockHands(now, ink, accent, true) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OwnWidget(w: HomeWidget, given: Own, city: String, selected: Boolean, change: (HomeWidget) -> Unit, hold: (() -> Unit)?, tap: (() -> Unit)?) {
    val c = LocalContext.current; val t = tintOf(LocalMods.current.widgets)
    val skin = LocalLook.current.skin; val o = if (skin == Skin.ORIGINAL) given else given.copy(ink = 0, accent = 0, back = 0, corner = when (skin) { Skin.ONEUI -> 30; Skin.NOTHING -> 26; else -> 32 }, border = if (skin == Skin.NOTHING) 1 else 0, clear = 90, fill = if (given.fill == Fill.PICTURE) Fill.PICTURE else if (skin == Skin.IOS) Fill.GLASS else Fill.SOLID, look = if (given.look == "paper" || given.look == "lcd") "glass" else given.look,
        font = when { skin == Skin.NOTHING && DESIGNS[given.design]?.type in setOf("clock", "calendar") -> "Doto"; else -> "Inter" }, weight = when (skin) { Skin.NOTHING -> 800; Skin.ONEUI -> 640; else -> 560 })
    val overPicture = o.fill == Fill.PICTURE || o.design == "photo" || o.design == "cover"
    val ink = Color(o.ink).orElse(if (t.light && !overPicture) Color(0xFF171B26) else Color.White)
    val accent = Color(o.accent).orElse(t.accent)
    val back = Color(o.back).orElse(when (skin) { Skin.ONEUI -> if (t.light) Color(0xFFFDFDFF) else Color(0xFF232326); Skin.NOTHING -> if (t.light) Color.White else Color(0xFF0E0E0E); Skin.IOS -> if (t.light) Color(0xFFF3F5FF) else Color(0xFF343C66); else -> if (t.light) Color(0xFFF6F1EA) else Color(0xFF2C2A35) }.let { CinematicThemeEngine.wash(it) })
    val a = o.clear / 100f; val shape = RoundedCornerShape(o.corner.dp)
    val clear = o.fill == Fill.GLASS && !LocalLook.current.classic && LocalLook.current.kind == GlassKind.CLEAR
    val face = Modifier.drawBehind { when (o.fill) {
        Fill.SOLID -> drawRect(back.copy(alpha = a)); Fill.BLEND -> drawRect(Brush.linearGradient(listOf(back.copy(alpha = a), Color(o.back2).copy(alpha = a))))
        Fill.GLASS -> if (clear) { drawRect(if (t.light) Color(0x59FFFFFF) else Color(0x33121016)); drawRect(Brush.linearGradient(if (t.light) listOf(Color(0x8AFFFFFF), Color(0x52FFFFFF), Color(0x73FFFFFF)) else listOf(Color(0x2BFFFFFF), Color(0x0DFFFFFF), Color(0x1CFFFFFF)))) } else drawRect(Brush.linearGradient(0f to lerp(back, Color.White, if (t.light) .9f else .45f).copy(alpha = a * .8f), .58f to back.copy(alpha = a), 1f to back.copy(alpha = a))); else -> {} } }.then(if (clear) Modifier.lens(o.corner.dp, 16.dp).drawWithContent { drawContent(); clearRim(o.corner.dp.toPx(), t.light) } else Modifier)
    val border = when { selected -> Modifier.border(3.dp, t.accent, shape); o.border > 0 -> Modifier.border(1.3.dp, if (o.border == 2) accent else ink.copy(alpha = .34f), shape); else -> Modifier }
    val spot = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
    val run: () -> Unit = tap ?: { when (o.design) {
        "timer" -> ToolClock.run { val now = SystemClock.elapsedRealtime(); if (timerEnd > 0) { timerLeft = timer(now); timerEnd = 0 } else { if (timerLeft <= 0) timerLeft = 25 * 60_000L; timerEnd = now + timerLeft } }
        "now", "hours", "five", "path" -> if (city.isBlank()) hold?.invoke() else if (hold != null) BigWidget.open(w, spot[0], city)
        "photo", "note" -> if (w.data.isEmpty()) hold?.invoke()
        else -> if (hold != null && w.type in BigWidget.kinds) BigWidget.open(w, spot[0], city)
    } }
    CompositionLocalProvider(LocalLetter provides Letter(rememberFont(o.font, o.weight), o.size / 100f * (FONT_SIZE[o.font] ?: 1f), ink, accent), androidx.compose.material3.LocalContentColor provides ink) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { spot[0] = it.boundsInRoot() }.clip(shape).then(face).combinedClickable(onLongClick = hold, onClick = run)) {
            if (o.fill == Fill.PICTURE) { Image(roomPicture(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(Color(0x70000000))) }
            if (o.look == "paper") Canvas(Modifier.fillMaxSize()) { var y = 27.dp.toPx(); while (y < size.height) { drawLine(Color(0x2E5B7FAE), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += 27.dp.toPx() } }
            if (o.look == "lcd") Canvas(Modifier.fillMaxSize()) { val e = 7.dp.toPx(); drawRoundRect(Color(0xFF2C2F28), Offset(-e, -e), Size(size.width + 2 * e, size.height + 2 * e), CornerRadius((o.corner.dp.toPx() + e)), Stroke(4 * e)) }
            Face(w, o, city, tap == null, change, hold)
            Box(Modifier.matchParentSize().then(border))
        }
    }
}

@Composable
private fun BoxScope.Face(w: HomeWidget, o: Own, city: String, live: Boolean, change: (HomeWidget) -> Unit, hold: (() -> Unit)?) {
    val c = LocalContext.current; val l = LocalLetter.current; val ink = l.ink; val accent = l.accent; val soft = ink.copy(alpha = .7f); val s = w.size
    val side = listOf(Alignment.Start, Alignment.CenterHorizontally, Alignment.End)[o.align]; val text = listOf(TextAlign.Start, TextAlign.Center, TextAlign.End)[o.align]
    val on = if (accent.luminance() > .4f) Color(0xFF14161D) else Color.White
    val body = Modifier.fillMaxSize().padding(16.dp)
    @Composable fun col(gap: Dp = 7.dp, inner: @Composable ColumnScope.() -> Unit) = Column(body, Arrangement.spacedBy(gap, Alignment.CenterVertically), side, inner)
    @Composable fun ringOf(part: Float, inner: @Composable ColumnScope.() -> Unit) = Box(body, Alignment.Center) {
        Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) { val k = size.minDimension * .07f; val r = Size(size.width - k, size.height - k); val at = Offset(k / 2, k / 2); drawArc(ink.copy(alpha = .16f), 0f, 360f, false, at, r, style = Stroke(k)); drawArc(accent, -90f, 360 * part.coerceIn(0f, 1f), false, at, r, style = Stroke(k, cap = StrokeCap.Round)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = inner)
    }
    @Composable fun line(part: Float, high: Dp = 4.dp, modifier: Modifier = Modifier) = Canvas(modifier.fillMaxWidth().height(high)) { val k = CornerRadius(size.height / 2); drawRoundRect(ink.copy(alpha = .2f), cornerRadius = k); drawRoundRect(accent, size = Size(size.width * part.coerceIn(0f, 1f), size.height), cornerRadius = k) }
    @Composable fun empty(note: String) = Column(body, Arrangement.Center, side) { Big(16, note, color = soft, lines = 4, align = text) }
    when (o.design) {
        "digital" -> { val n = rememberTime(); col { Big(listOf(46, 100, 104)[s.coerceAtMost(2)], n.say("HH:mm"), line = 1f); Big(listOf(15, 18, 22)[s.coerceAtMost(2)], n.say("EEE, d MMM"), color = soft) } }
        "stack" -> { val n = rememberTime(); val z = when (s) { 0 -> 62; 3 -> 98; else -> 138 }; col(0.dp) { Big(z, n.say("HH"), line = .96f); Big(z, n.say("mm"), color = accent, line = .96f); if (s != 0) Big(if (s == 3) 15 else 19, n.say("EEE, d MMM"), Modifier.padding(top = 8.dp), soft) } }
        "flip" -> { val n = rememberTime(); Row(body, Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { listOf(n.say("HH"), n.say("mm")).forEach { v -> Box(Modifier.weight(1f).height(118.dp).clip(RoundedCornerShape(16.dp)).background(ink.copy(alpha = .13f)), Alignment.Center) { Big(80, v, line = 1f); Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0x77000000))) } } } }
        "analog" -> Dial(s == 2, ink, accent, Modifier.fillMaxSize().padding(8.dp))
        "second" -> { val n = rememberSecond(); Box(Modifier.fillMaxSize().padding(14.dp), Alignment.Center) { Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) { val r = size.minDimension / 2 - 4.dp.toPx(); repeat(60) { k -> val a = k * Math.PI / 30; drawCircle(if (k <= n.second) accent else ink.copy(alpha = .28f), size.minDimension * if (k <= n.second) .017f else .013f, center + Offset((sin(a) * r).toFloat(), (-cos(a) * r).toFloat())) } }; Big(if (s == 2) 78 else 34, n.say("HH:mm"), line = 1f) } }
        "world" -> { val n = rememberTime(); val places = listOf("Kuala Lumpur" to "Asia/Kuala_Lumpur", "Tokyo" to "Asia/Tokyo", "London" to "Europe/London", "Dubai" to "Asia/Dubai", "New York" to "America/New_York")
            fun at(zone: String) = n.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(zone)).format(DateTimeFormatter.ofPattern("HH:mm"))
            if (s == 2) Column(body, Arrangement.SpaceEvenly) { places.forEachIndexed { i, (p, z) -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Big(18, p, color = soft); Big(27, at(z), color = if (i == 0) accent else ink) } } }
            else Row(body, Arrangement.SpaceBetween, Alignment.CenterVertically) { places.take(3).forEachIndexed { i, (p, z) -> Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { Big(30, at(z), color = if (i == 0) accent else ink); Big(13, p, color = soft) } } } }
        "words" -> { val n = rememberTime(); col { Big(if (s == 2) 18 else 15, n.say("EEEE"), color = accent); Big(if (s == 2) 52 else 31, spokenTime(n.hour, n.minute, malay), lines = 4, line = 1.1f, align = text) } }
        "now", "hours", "five", "path" -> { val d = currentWeather
            if (d == null) empty(if (city.isBlank()) say("Hold to choose your city", "Tekan lama untuk pilih bandar") else if (WeatherState.failed) say("The weather could not load", "Cuaca gagal dimuatkan") else say("Loading…", "Memuatkan…"))
            else if (o.design == "now") { val deg = "${Math.round(d.temperature)}°"
                if (s == 0) col(5.dp) { ModIcon(skyIcon(d.code, d.day), 40.dp, ink, 1.6f); Big(42, deg, line = 1f); Big(14, skyName(d.code), color = soft) }
                else Row(body, Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { ModIcon(skyIcon(d.code, d.day), 86.dp, ink, 1.2f); Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Big(58, deg, line = 1f); Big(16, skyName(d.code), color = soft); d.days.firstOrNull()?.let { Big(14, say("High ${Math.round(it.high)}°, low ${Math.round(it.low)}°", "Tinggi ${Math.round(it.high)}°, rendah ${Math.round(it.low)}°"), color = soft) } } } }
            else if (d.days.isEmpty() || d.hours.isEmpty()) empty(say("This weather service gives no forecast", "Servis cuaca ini tiada ramalan"))
            else when (o.design) {
                "hours" -> Column(body, Arrangement.SpaceBetween) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Big(16, d.place, Modifier.weight(1f)); Big(26, "${Math.round(d.temperature)}°", line = 1f) }
                    Row(Modifier.fillMaxWidth()) { d.hours.forEachIndexed { i, h -> Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Big(13, if (i == 0) say("Now", "Kini") else "%02d".format(h.hour), color = soft); ModIcon(skyIcon(h.code, h.day), 24.dp, ink, 1.7f); Big(14, "${Math.round(h.temperature)}°") } } } }
                "five" -> Column(body, Arrangement.SpaceBetween) { Big(17, d.place, color = soft); val lo = d.days.minOf { it.low }; val span = (d.days.maxOf { it.high } - lo).coerceAtLeast(1.0)
                    d.days.forEach { x -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Big(15, x.date.format(DateTimeFormatter.ofPattern("EEE", locale)), Modifier.width(44.dp)); ModIcon(skyIcon(x.code, true), 24.dp, ink, 1.7f)
                        Canvas(Modifier.weight(1f).height(5.dp)) { val k = CornerRadius(size.height); drawRoundRect(ink.copy(alpha = .18f), cornerRadius = k); drawRoundRect(accent, Offset(((x.low - lo) / span * size.width).toFloat(), 0f), Size(((x.high - x.low) / span * size.width).toFloat(), size.height), k) }
                        Big(14, "${Math.round(x.low)}° ${Math.round(x.high)}°") } } }
                else -> { val n = rememberTime(); val today = d.days[0]; val a = LocalTime.parse(today.rise).toSecondOfDay(); val b = LocalTime.parse(today.set).toSecondOfDay(); val part = ((n.toLocalTime().toSecondOfDay() - a).toFloat() / (b - a)).coerceIn(0f, 1f)
                    Column(body, Arrangement.SpaceBetween) {
                        Canvas(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp, vertical = 9.dp)) { fun at(k: Float): Offset { return Offset(size.width * k, size.height * (1 - 4 * k * (1 - k))) }
                            val whole = Path(); val done = Path(); for (i in 0..60) { val p = at(i / 60f); if (i == 0) whole.moveTo(p.x, p.y) else whole.lineTo(p.x, p.y); val q = at(i / 60f * part); if (i == 0) done.moveTo(q.x, q.y) else done.lineTo(q.x, q.y) }
                            drawPath(whole, ink.copy(alpha = .4f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 7.dp.toPx())))); if (part > 0f && part < 1f) { drawPath(done, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)); drawCircle(accent, 8.dp.toPx(), at(part)) } }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Big(15, say("Sunrise ", "Terbit ") + today.rise); Big(15, say("Sunset ", "Terbenam ") + today.set) } } }
            } }
        "tile" -> { val n = rememberTime(); col(2.dp) { Big(16, n.say("EEEE"), color = accent); Big(78, n.say("d"), line = 1f); Big(15, n.say("MMMM"), color = soft) } }
        "month" -> { val today = rememberTime().toLocalDate(); Column(body, Arrangement.SpaceBetween) { Big(19, today.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)), color = accent)
            val cells = List(today.withDayOfMonth(1).dayOfWeek.value - 1) { 0 } + (1..today.lengthOfMonth())
            Row { (1..7).forEach { Big(12, java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.NARROW, locale), Modifier.weight(1f), soft, align = TextAlign.Center) } }
            cells.chunked(7).forEach { week -> Row { repeat(7) { i -> val d = week.getOrNull(i) ?: 0; Box(Modifier.weight(1f).height(34.dp), Alignment.Center) { if (d == today.dayOfMonth) Box(Modifier.size(34.dp).clip(CircleShape).background(accent)); if (d > 0) Big(14, "$d", color = if (d == today.dayOfMonth) on else ink) } } } } } }
        "week" -> { val today = rememberTime().toLocalDate(); Column(body, Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) { Big(16, today.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)), color = soft); val first = today.minusDays(today.dayOfWeek.value - 1L)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(7) { i -> val d = first.plusDays(i.toLong()); val now = d == today; Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(if (live && hold != null) Modifier.clickable { PickedDay.pick(d) } else Modifier).background(if (now) accent else if (d == PickedDay.at) accent.copy(alpha = .3f) else Color.Transparent).padding(vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Big(12, d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, locale), color = if (now) on else soft); Big(18, "${d.dayOfMonth}", color = if (now) on else ink) } } } } }
        "plan" -> Agenda(if (s == 2) 6 else 3, body, live)
        "ring" -> { val b = rememberCharge(); ringOf((b.percent ?: 0) / 100f) { Big(34, b.percent?.toString() ?: "?", line = 1f); Big(13, say("percent", "peratus"), color = soft) } }
        "liquid" -> { val b = rememberCharge(); val v = b.percent ?: 0
            Liquid(v / 100f, accent, Modifier.fillMaxSize(), b.charging == true)
            col { Big(if (s == 3) 54 else 44, "$v%", line = 1f); Big(14, if (b.charging == true) say("Charging", "Mengecas") else say("Battery", "Bateri")) } }
        "cells" -> { val b = rememberCharge(); val v = b.percent ?: 0; val n = if (s == 0) 5 else 10; Column(body, Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Big(if (s == 0) 38 else 46, "$v%", line = 1f); if (s != 0) Big(16, if (b.charging == true) say("Charging", "Mengecas") else say("On battery", "Guna bateri"), color = soft) }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(n) { Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(7.dp)).background(if (it < Math.round(v * n / 100f)) accent else ink.copy(alpha = .16f))) } } } }
        "devs" -> Devices(s == 2, body)
        "player", "vinyl", "cover", "lyric" -> Tune(o.design, s, live, body)
        "todo" -> { val list = todos(w.data); if (list.isEmpty()) empty(say("Hold to add tasks", "Tekan lama untuk tambah tugasan")) else Column(body, Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) { list.take(if (s == 2) 8 else 3).forEachIndexed { i, (done, name) -> Row(Modifier.fillMaxWidth().then(if (live) Modifier.clickable { change(w.copy(data = saveTodos(list.mapIndexed { j, x -> if (i == j) !x.first to x.second else x }))) } else Modifier).heightIn(min = 30.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(21.dp).clip(RoundedCornerShape(7.dp)).background(if (done) accent else Color.Transparent).border(2.dp, accent, RoundedCornerShape(7.dp)), Alignment.Center) { if (done) LineIcon("check", on, 14.dp) }; Big(17, name, color = if (done) ink.copy(alpha = .5f) else ink) } } } }
        "timer" -> { var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }; val running = ToolClock.timerEnd > 0; WhileVisible(running) { while (running) { now = SystemClock.elapsedRealtime(); delay(500) } }; val left = ToolClock.timer(if (running) now else 0L); val show = "%02d:%02d".format(left / 60000, left / 1000 % 60)
            if (s == 0) ringOf(left / 1_500_000f) { Big(30, show, line = 1f); Big(12, if (running) say("Focus", "Fokus") else say("Press to start", "Tekan untuk mula"), color = soft) } else Row(body, Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { Big(60, show, line = 1.05f); Big(15, say("Focus", "Fokus"), color = soft) }; LineIcon(if (running) "pause" else "play", accent, 46.dp) } }
        "disk" -> { val space = remember { internalSpace(c) }; val part = 1f - space.free.toFloat() / space.total.coerceAtLeast(1)
            if (s == 0) ringOf(part) { Big(30, "${(part * 100).toInt()}%", line = 1f); Big(12, say("used", "diguna"), color = soft) } else Column(body, Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Big(17, say("Storage", "Storan")); Big(30, "${(part * 100).toInt()}%", line = 1f) }; line(part, 12.dp); Big(15, formatBytes(space.free) + say(" free", " kosong"), color = soft) } }
        "quick" -> { val q = rememberQuick(); val keys = listOf(q.wifi, q.bluetooth, q.focus, q.torch); @Composable fun key(k: Quick) = Box(Modifier.size(56.dp).clip(CircleShape).background(if (k.on) accent else ink.copy(alpha = .14f)).then(if (live) Modifier.clickable { k.click() } else Modifier).semantics { contentDescription = k.name }, Alignment.Center) { LineIcon(k.icon, if (k.on) on else ink, 25.dp) }
            if (s == 0) Column(body, Arrangement.SpaceEvenly, Alignment.CenterHorizontally) { keys.chunked(2).forEach { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { it.forEach { k -> key(k) } } } }
            else Row(body, Arrangement.SpaceBetween, Alignment.CenterVertically) { keys.forEachIndexed { i, k -> Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { key(k); Big(12.5, listOf("Wi-Fi", "Bluetooth", say("Quiet", "Senyap"), say("Torch", "Lampu"))[i], color = soft) } } } }
        "photo" -> { if (w.data.isEmpty()) Image(roomPicture(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else AsyncImage(w.data, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent, 1f to Color(0xB0000000)))); Column(body, Arrangement.Bottom, side) { Big(if (s == 0) 15 else 19, if (w.data.isEmpty()) say("Hold to choose a picture", "Tekan lama untuk pilih gambar") else rememberTime().say("EEE, d MMM"), lines = 2, align = text) } }
        "count" -> { val p = w.data.split("\n"); val goal = runCatching { LocalDate.parse(p[1]) }.getOrNull() ?: LocalDate.of(LocalDate.now().year + 1, 1, 1); val days = ChronoUnit.DAYS.between(rememberTime().toLocalDate(), goal)
            col(4.dp) { Big(if (s == 0) 14 else 17, p[0].ifEmpty { say("New Year", "Tahun Baharu") }, color = soft); Big(if (s == 0) 60 else 74, "${Math.abs(days)}", color = accent, line = 1f); Big(if (s == 0) 14 else 17, if (days >= 0) say("days to go", "hari lagi") else say("days ago", "hari lalu"), color = soft) } }
        "note" -> Column(body, Arrangement.Center, side) { Big(listOf(18, 22, 29)[s.coerceAtMost(2)], w.data.ifEmpty { say("Press to write", "Tekan untuk tulis") }, lines = if (s == 2) 8 else 5, line = 1.22f, align = text) }
        "air" -> { val st = Climate.state; val deg = if (st.on) "${st.degrees}°" else say("Off", "Tutup")
            if (s == 0) col(5.dp) { ModIcon(modeIcon(st.mode), 28.dp, accent); Big(42, deg, line = 1f); Big(13, "Demo", color = soft) }
            else Row(body, Arrangement.SpaceBetween, Alignment.CenterVertically) { @Composable fun key(i: String, n: String, by: Int) = Box(Modifier.size(48.dp).clip(CircleShape).background(ink.copy(alpha = .13f)).then(if (live) Modifier.clickable { Climate.step(c, by) } else Modifier).semantics { contentDescription = n }, Alignment.Center) { ModIcon(i, 24.dp, ink, 2.3f) }
                key("minus", say("Cooler", "Lebih sejuk"), -1); Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) { Big(58, deg, line = 1f); Big(14, "Demo", color = soft) }; key("plus", say("Warmer", "Lebih panas"), 1) } }
    }
}

@Composable
fun rememberCharge(): Battery { val c = LocalContext.current; var b by remember { mutableStateOf(battery(c)) }; val sign = CinematicPerformanceEngine.signs; LaunchedEffect(sign.battery, sign.charging) { b = battery(c) }; WhileVisible(Unit) { while (true) { b = battery(c); delay(30_000) } }; return b }

/** Only what the tablet itself reports: its own battery and that of keyboards and mice that share it. */
@Composable
private fun Devices(large: Boolean, body: Modifier) {
    val b = rememberCharge(); val soft = LocalLetter.current.ink.copy(alpha = .7f)
    var more by remember { mutableStateOf<List<Triple<String, String, Int>>>(emptyList()) }
    WhileVisible(Unit) { while (true) { more = if (android.os.Build.VERSION.SDK_INT < 31) emptyList() else runCatching { android.view.InputDevice.getDeviceIds().toList().mapNotNull(android.view.InputDevice::getDevice).mapNotNull { d -> val s = d.batteryState; if (s.isPresent && !s.capacity.isNaN() && d.isExternal) Triple(if (d.keyboardType == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC) "keys" else "touch", d.name, (s.capacity * 100).toInt()) else null } }.getOrDefault(emptyList()); delay(60_000) } }
    val all = listOf(Triple("tablet", "Tablet", b.percent ?: 0)) + more
    if (large) Column(body, Arrangement.SpaceEvenly) { all.take(4).forEach { (i, n, v) -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { ModIcon(i, 28.dp); Big(17, n, Modifier.weight(1f)); Big(18, "$v%") } }; if (more.isEmpty()) Big(13, say("Others appear here when they share their battery", "Yang lain keluar di sini jika berkongsi bateri"), color = soft, lines = 3) }
    else Row(body, Arrangement.SpaceEvenly, Alignment.CenterVertically) { all.take(3).forEach { (i, n, v) -> Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { ModIcon(i, 32.dp, line = 1.6f); Big(24, "$v%"); Big(13, n, color = soft) } }; if (more.isEmpty()) Big(13, say("Others appear here when they share their battery", "Yang lain keluar di sini jika berkongsi bateri"), Modifier.weight(1.5f), soft, 4) }
}

private class Event(val begin: Long, val whole: Boolean, val title: String)
@Composable
private fun Agenda(count: Int, body: Modifier, live: Boolean) {
    val c = LocalContext.current; val l = LocalLetter.current
    var may by remember { mutableStateOf(c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it }
    var list by remember { mutableStateOf<List<Event>?>(null) }
    val day = PickedDay.at; val now9 = day == LocalDate.now()
    WhileVisible(may to day) { while (may) { list = withContext(Dispatchers.IO) { runCatching { events(c, day) }.getOrDefault(emptyList()) }; delay(5 * 60_000L) } }
    Column(body, Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) {
        Big(16, if (now9) say("Today", "Hari ini") else day.format(DateTimeFormatter.ofPattern("EEE, d MMM", if (malay) java.util.Locale("ms") else java.util.Locale.ENGLISH)), color = l.accent)
        if (!may) Box(Modifier.clip(RoundedCornerShape(14.dp)).then(if (live) Modifier.clickable { ask.launch(Manifest.permission.READ_CALENDAR) } else Modifier).background(l.ink.copy(alpha = .13f)).padding(horizontal = 14.dp, vertical = 10.dp)) { Big(15, say("Allow the calendar", "Benarkan kalendar")) }
        else if (list.orEmpty().isEmpty()) Big(17, if (list == null) say("Loading…", "Memuatkan…") else if (now9) say("Nothing more today", "Tiada apa lagi hari ini") else say("Nothing on this day", "Tiada acara"), color = l.ink.copy(alpha = .7f), lines = 2)
        else list!!.take(count).forEach { e -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Big(16, if (e.whole) say("All day", "Sepanjang hari") else java.time.Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")), color = l.accent); Big(16, e.title) } }
    }
}
private fun events(c: Context, day: LocalDate): List<Event> {
    val now = if (day == LocalDate.now()) System.currentTimeMillis() else day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(); val end = day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath("$now").appendPath("$end").build(); val out = ArrayList<Event>()
    c.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.TITLE), null, null, CalendarContract.Instances.BEGIN)?.use { while (it.moveToNext() && out.size < 12) out += Event(it.getLong(0), it.getInt(1) == 1, it.getString(2) ?: say("(no title)", "(tiada tajuk)")) }
    return out
}

/** The song of the player that is on, as Android passes it on. */
class NowPlaying(val title: String, val artist: String, val playing: Boolean, val picture: ImageBitmap?, val app: String, val length: Long, private val player: Players.Told) {
    fun toggle(c: Context) { if (playing) MusicWake.pause(player.player) else MusicWake.play(c, player.player, null) }
    fun next() = player.player.transportControls.skipToNext()
    fun previous() = player.player.transportControls.skipToPrevious()
    fun at(): Long { val s = player.state ?: return 0; val p = s.position + if (playing) ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else 0L; return if (length > 0) p.coerceIn(0, length) else p }
}
@Composable
fun rememberNowPlaying(): NowPlaying? {
    val told = rememberPlayers()?.firstOrNull() ?: return null
    val title = told.data?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: return null
    val art = told.art?.picture; val picture = remember(art) { art?.asImageBitmap() }
    return NowPlaying(title, told.data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), told.playing, picture, told.player.packageName, told.data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L, told)
}
@Composable
fun CoverArt(p: NowPlaying?, modifier: Modifier, ink: Color) = Box(modifier.background(ink.copy(alpha = .14f)), Alignment.Center) { if (p?.picture != null) Image(p.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else LineIcon("music", ink, 26.dp) }

@Composable
private fun Tune(design: String, s: Int, live: Boolean, body: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val p = rememberNowPlaying(); val l = LocalLetter.current; val soft = l.ink.copy(alpha = .7f)
    val title = p?.title ?: say("Nothing playing", "Tiada lagu dimainkan"); val artist = p?.artist.orEmpty()
    @Composable fun words(n: Int) { Big(n, title); if (artist.isNotEmpty()) Big(n * .72f, artist, color = soft) }
    @Composable fun keys(n: Dp) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(Triple("prev", say("Previous", "Sebelumnya")) { p?.previous() }, Triple(if (p?.playing == true) "pause" else "play", if (p?.playing == true) say("Pause", "Jeda") else say("Play", "Main")) { if (p != null) p.toggle(context) else MusicWake.play(context, null, null) }, Triple("next", say("Next", "Seterusnya")) { p?.next() }).forEach { (i, name, go) ->
            Box(Modifier.size(n + 18.dp).clip(CircleShape).then(if (live && p != null) Modifier.clickable { go() } else Modifier).semantics { contentDescription = name }, Alignment.Center) { LineIcon(i, if (p == null) soft else l.ink, n) } }
    }
    @Composable fun progress() { var at by remember { mutableLongStateOf(0L) }; val song = p; WhileVisible(song?.title to song?.playing) { while (true) { at = song?.at() ?: 0L; if (song?.playing != true) break; delay(1000) } }
        if (song != null && song.length > 0) Canvas(Modifier.fillMaxWidth().height(4.dp)) { val k = CornerRadius(size.height / 2); drawRoundRect(l.ink.copy(alpha = .22f), cornerRadius = k); drawRoundRect(l.accent, size = Size(size.width * at / song.length, size.height), cornerRadius = k) } }
    @Composable fun disc(n: Dp) { val calm = !LocalPerf.current.moving; val turn = remember { Animatable(0f) }; val spin = p?.playing == true && !calm
        WhileVisible(spin) { while (spin) turn.animateTo(turn.value + 360f, tween(7000, easing = LinearEasing)) }
        Box(Modifier.size(n).graphicsLayer { rotationZ = turn.value }.clip(CircleShape).drawBehind { drawCircle(Color(0xFF18181D)); var r = size.minDimension / 2; while (r > size.minDimension * .2f) { drawCircle(Color(0xFF26262E), r, style = Stroke(1.dp.toPx())); r -= 4.dp.toPx() } }, Alignment.Center) { CoverArt(p, Modifier.size(n * .4f).clip(CircleShape), Color.White) } }
    when (design) {
        "player" -> Row(body, Arrangement.spacedBy(15.dp), Alignment.CenterVertically) { CoverArt(p, Modifier.size(112.dp).clip(RoundedCornerShape(18.dp)), l.ink); Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { words(20); progress(); keys(22.dp) } }
        "vinyl" -> if (s == 2) Column(body, Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { disc(188.dp); words(21); keys(22.dp) } else Row(body, Arrangement.spacedBy(15.dp), Alignment.CenterVertically) { disc(130.dp); Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { words(20); keys(20.dp) } }
        "cover" -> { CoverArt(p, Modifier.fillMaxSize(), Color.White); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.3f to Color.Transparent, 1f to Color(0xC0000000)))); Column(body, Arrangement.Bottom) { words(if (s == 0) 17 else 26); if (s == 2) keys(26.dp) } }
        else -> { val lines = SongNow.words?.lyrics; val at = SongNow.line
            if (p == null || lines == null || SongNow.title != p.title) Column(body, Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) { words(if (s == 2) 26 else 20); Big(13, say("The words come after the Music tab has found them", "Lirik keluar selepas tab Muzik menjumpainya"), color = soft, lines = 2) }
            else Column(body, Arrangement.spacedBy(if (s == 2) 16.dp else 8.dp, Alignment.CenterVertically)) { val n = if (s == 2) 2 else 1; (at - n..at + n).forEach { i -> val x = lines.lines.getOrNull(i)?.text.orEmpty(); Big(if (i == at) (if (s == 2) 25 else 20) else if (s == 2) 19 else 15, x, color = if (i == at) l.accent else soft, lines = if (s == 2) 2 else 1) } } }
    }
}
