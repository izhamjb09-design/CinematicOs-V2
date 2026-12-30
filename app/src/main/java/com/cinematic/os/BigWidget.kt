package com.cinematic.os

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A widget that was pressed grows from its place into a large one with more to do. */
object BigWidget { var now by mutableStateOf<HomeWidget?>(null); var from = Rect.Zero; var city = ""
    val kinds = setOf("clock", "weather", "calendar", "battery", "music")
    fun open(w: HomeWidget, at: Rect, place: String) { from = at; city = place; now = w } }
/** The day that was chosen in one calendar widget; the agenda beside it shows the same day. Today again after the night. */
object PickedDay { private var day by mutableStateOf<LocalDate?>(null); private var on = LocalDate.MIN
    val at: LocalDate get() = day?.takeIf { on == LocalDate.now() } ?: LocalDate.now()
    fun pick(d: LocalDate) { on = LocalDate.now(); day = d } }

@Composable
fun BigWidgetLayer() { var shown by remember { mutableStateOf<HomeWidget?>(null) }; val now = BigWidget.now; val k = remember { Animatable(0f) }; val calm = LocalMoves.current.let { it.still || !it.travels }
    LaunchedEffect(now) { if (now != null) { shown = now; if (calm) k.snapTo(1f) else k.animateTo(1f, spring(.86f, 300f)) } else { if (calm) k.snapTo(0f) else k.animateTo(0f, spring(1f, 520f)); shown = null } }
    val w = shown ?: return; val t = tintOf(LocalMods.current.widgets); BackHandler { BigWidget.now = null }
    BoxWithConstraints(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.value.coerceIn(0f, 1f) }.background(Color(0x8C000000)).clickable(remember { MutableInteractionSource() }, null) { BigWidget.now = null })
        val wide = maxWidth > maxHeight; var place by remember { mutableStateOf(Rect.Zero) }; val skin = CinematicThemeEngine.now; val shape = RoundedCornerShape(if (skin == Skin.NOTHING) 28.dp else 40.dp)
        Box(Modifier.align(Alignment.Center).padding(20.dp).then(if (wide) Modifier.size(minOf(maxWidth - 40.dp, 860.dp), minOf(maxHeight - 60.dp, 500.dp)) else Modifier.fillMaxWidth().heightIn(max = minOf(maxHeight - 120.dp, 760.dp)).fillMaxHeight()).onGloballyPositioned { if (k.value > .99f || place == Rect.Zero) place = it.boundsInRoot() }
            .graphicsLayer { val v = k.value; val f = BigWidget.from; if (f.width > 0f && size.width > 0f && place.width > 0f) { scaleX = f.width / size.width + (1f - f.width / size.width) * v; scaleY = f.height / size.height + (1f - f.height / size.height) * v; translationX = (f.center.x - place.center.x) * (1f - v); translationY = (f.center.y - place.center.y) * (1f - v) }; alpha = (v * 3f).coerceIn(0f, 1f) }
            .clip(shape).background(CinematicThemeEngine.menu(t.light).copy(alpha = 1f)).then(if (skin == Skin.NOTHING) Modifier.border(1.dp, t.ink.copy(alpha = .3f), shape) else Modifier).clickable(remember { MutableInteractionSource() }, null) {}) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((k.value - .35f) * 1.6f).coerceIn(0f, 1f) }) { when (w.type) { "battery" -> BigBattery(t); "calendar" -> BigCalendar(t, wide); "clock" -> BigClock9(t, wide); "weather" -> BigPair(listOf("hours", "five"), wide); else -> BigPair(listOf("vinyl", "lyric"), wide) } }
            Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(44.dp).clip(CircleShape).background(t.ink.copy(alpha = .10f)).clickable { BigWidget.now = null }.semantics { contentDescription = say("Close", "Tutup") }, Alignment.Center) { LineIcon("close", t.ink, 18.dp) } } } }

@Composable
private fun BigBattery(t: Tint) { val b = rememberCharge(); val v = b.percent ?: 0; val c = LocalContext.current; val heat = CinematicPerformanceEngine.heat
    Box(Modifier.fillMaxSize()) { Liquid(v / 100f, t.strong, Modifier.fillMaxSize(), b.charging == true); val ink = if (CinematicThemeEngine.now == Skin.NOTHING) t.ink else if (t.light) Color(0xFF151C44) else Color.White
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 48.dp), Arrangement.spacedBy(6.dp)) { Say(if (b.percent == null) "?" else "$v%", 104, ink, weight = FontWeight.SemiBold); Say(if (b.charging == true) say("Charging", "Mengecas") else say("On battery", "Guna bateri"), 24, ink); val from = remember(b.charging) { chargeFrom(c) }
            Say(listOfNotNull(from.ifEmpty { null }, heat?.let { "%.1f°C".format(it) }).joinToString("  ·  "), 18, ink) } } }
/** Two of the designs that are there already, large. */
@Composable
private fun BigPair(designs: List<String>, wide: Boolean) { @Composable fun one(d: String, m: Modifier) = Box(m) { val w = designed(d).let { x -> x.copy(own = x.own!!.copy(fill = Fill.NONE, border = 0)) }; WidgetView(w, BigWidget.city) }
    if (wide) Row(Modifier.fillMaxSize().padding(start = 26.dp, end = 26.dp, top = 60.dp, bottom = 26.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) { designs.forEach { one(it, Modifier.weight(1f)) } } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 64.dp, bottom = 22.dp), Arrangement.spacedBy(20.dp)) { designs.forEach { one(it, Modifier.fillMaxWidth()) } } }
@Composable
private fun BigClock9(t: Tint, wide: Boolean) { val n = rememberSecond(); val c = LocalContext.current; val font = if (CinematicThemeEngine.now == Skin.NOTHING) rememberFont("Doto", 900) else null; val locale = if (malay) java.util.Locale("ms") else java.util.Locale.ENGLISH
    Column(Modifier.fillMaxSize().padding(34.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { androidx.compose.material3.Text("%02d:%02d".format(n.hour, n.minute), color = t.ink, fontFamily = font, maxLines = 1, softWrap = false, style = MaterialTheme.typography.displayLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(if (wide) 170f else 104f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(if (wide) 176f else 110f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = FontWeight.SemiBold))
        Say(n.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)) + "  ·  %02d".format(n.second), 20, t.ink.copy(alpha = .75f))
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { GlassChip(say("Alarms", "Penggera"), icon = "bell") { runCatching { c.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }; BigWidget.now = null }
            listOf(5, 10, 25).forEach { m -> GlassChip(say("Timer $m min", "Pemasa $m min"), icon = "timer") { ToolClock.timerLeft = m * 60_000L; ToolClock.timerEnd = android.os.SystemClock.elapsedRealtime() + m * 60_000L; BigWidget.now = null } } } } }
@Composable
private fun BigCalendar(t: Tint, wide: Boolean) { val c = LocalContext.current; val today = rememberTime().toLocalDate(); var month by remember { mutableStateOf(PickedDay.at.withDayOfMonth(1)) }; val day = PickedDay.at; val locale = if (malay) java.util.Locale("ms") else java.util.Locale.ENGLISH; val onDay = if (t.strong.luminance() > .5f) Color(0xFF14161D) else Color.White
    var may by remember { mutableStateOf(c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) }; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it }
    val all by produceState<List<DayEvent>>(emptyList(), month, may) { value = if (may) withContext(Dispatchers.IO) { runCatching { eventsOf(c, month, month.plusMonths(1)) }.getOrDefault(emptyList()) } else emptyList() }; val busy = remember(all) { all.map { it.day }.toSet() }
    @Composable fun grid(m: Modifier) = Column(m, Arrangement.spacedBy(6.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Say(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)), 22, t.ink, Modifier.weight(1f), FontWeight.SemiBold)
            listOf("back" to -1L, "forward" to 1L).forEach { (i, by) -> Box(Modifier.size(44.dp).clip(CircleShape).clickable { month = month.plusMonths(by) }.semantics { contentDescription = if (by < 0) say("Month before", "Bulan sebelum") else say("Next month", "Bulan depan") }, Alignment.Center) { androidx.compose.material3.Text(if (by < 0) "‹" else "›", color = t.ink, style = MaterialTheme.typography.headlineMedium) } } }
        Row(Modifier.fillMaxWidth()) { (1..7).forEach { Box(Modifier.weight(1f), Alignment.Center) { Say(java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.NARROW, locale), 13, t.ink.copy(alpha = .6f)) } } }
        val cells = List(month.dayOfWeek.value - 1) { 0 } + (1..month.lengthOfMonth()); cells.chunked(7).forEach { week -> Row(Modifier.fillMaxWidth()) { repeat(7) { i -> val d = week.getOrNull(i) ?: 0; val date = if (d > 0) month.withDayOfMonth(d) else null; val on = date == day
            Box(Modifier.weight(1f).height(48.dp), Alignment.Center) { if (date != null) Column(Modifier.size(46.dp).clip(CircleShape).background(if (on) t.strong else Color.Transparent).then(if (date == today && !on) Modifier.border(1.5.dp, t.accent, CircleShape) else Modifier).clickable { PickedDay.pick(date) }.semantics { contentDescription = date.toString() }, Arrangement.Center, Alignment.CenterHorizontally) { Say("$d", 16, if (on) onDay else t.ink); Box(Modifier.size(5.dp).clip(CircleShape).background(if (date in busy) (if (on) onDay else t.accent) else Color.Transparent)) } } } } } }
    @Composable fun list(m: Modifier) = Column(m, Arrangement.spacedBy(10.dp)) { Say(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)), 20, t.accent, weight = FontWeight.SemiBold); val mine = all.filter { it.day == day }
        if (!may) GlassChip(say("Allow the calendar", "Benarkan kalendar")) { ask.launch(Manifest.permission.READ_CALENDAR) } else if (mine.isEmpty()) Say(say("Nothing on this day", "Tiada acara"), 17, t.ink.copy(alpha = .7f)) else mine.take(8).forEach { e -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Say(e.time ?: say("All day", "Sepanjang hari"), 16, t.accent); Say(e.title, 16, t.ink, lines = 2) } }
        GlassChip(say("New event", "Acara baru"), icon = "plus") { val at = day.atTime(LocalTime.of(9, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); runCatching { c.startActivity(Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI).putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, at)) } } }
    if (wide) Row(Modifier.fillMaxSize().padding(34.dp), Arrangement.spacedBy(34.dp)) { grid(Modifier.weight(1.3f)); list(Modifier.weight(1f).padding(top = 46.dp).verticalScroll(rememberScrollState())) } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 60.dp, bottom = 22.dp), Arrangement.spacedBy(22.dp)) { grid(Modifier.fillMaxWidth()); list(Modifier.fillMaxWidth()) } }

class DayEvent(val day: LocalDate, val time: String?, val title: String)
/** What the tablet's calendar has from [a] to before [b]. */
fun eventsOf(c: android.content.Context, a: LocalDate, b: LocalDate): List<DayEvent> { val z = ZoneId.systemDefault(); val i = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath("${a.atStartOfDay(z).toInstant().toEpochMilli()}").appendPath("${b.atStartOfDay(z).toInstant().toEpochMilli() - 1}").build(); val out = ArrayList<DayEvent>()
    c.contentResolver.query(i, arrayOf("begin", "allDay", "title"), null, null, "begin")?.use { while (it.moveToNext() && out.size < 300) { val whole = it.getInt(1) == 1; val at = java.time.Instant.ofEpochMilli(it.getLong(0)).atZone(if (whole) ZoneId.of("UTC") else z); out += DayEvent(at.toLocalDate(), if (whole) null else "%02d:%02d".format(at.hour, at.minute), it.getString(2) ?: say("(no title)", "(tiada tajuk)")) } }; return out }
