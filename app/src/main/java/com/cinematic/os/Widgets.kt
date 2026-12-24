package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One widget on Home. [data] holds what the person typed or picked for it. */
data class HomeWidget(val type: String, val style: String, val size: Int, val data: String = "") {
    val columns get() = if (size == 0) 1 else 2
    val rows get() = if (size == 2) 2 else 1
}
val WIDGET_TYPES = listOf("clock", "weather", "calendar", "battery", "music", "todo", "timer", "storage", "toggles", "photo", "count", "note")
val WIDGET_STYLES = listOf("ios" to "iOS", "pixel" to "Pixel", "sam" to "Samsung", "noth" to "Nothing")
private val WIDE = setOf("music", "todo", "storage", "toggles", "note")
const val DEFAULT_WIDGETS = "clock|pixel|0|,weather|ios|0|,calendar|noth|0|,music|sam|1|,battery|noth|0|"

fun widgetName(type: String) = when (type) {
    "clock" -> say("Clock", "Jam"); "weather" -> say("Weather", "Cuaca"); "calendar" -> say("Calendar", "Kalendar"); "battery" -> say("Battery", "Bateri")
    "music" -> say("Music", "Muzik"); "todo" -> say("To-do", "Tugasan"); "timer" -> say("Focus timer", "Pemasa fokus"); "storage" -> say("Storage", "Storan")
    "toggles" -> say("Quick switches", "Suis pantas"); "photo" -> say("Photo", "Gambar"); "count" -> say("Countdown", "Kira detik"); else -> say("Note", "Nota")
}
fun newWidget(type: String, style: String) = HomeWidget(type, style, if (type in WIDE) 1 else 0)
fun encodeWidgets(list: List<HomeWidget>) = list.joinToString(",") { "${it.type}|${it.style}|${it.size}|${Uri.encode(it.data)}" }.ifEmpty { "-" }
fun decodeWidgets(text: String): List<HomeWidget> = text.ifEmpty { DEFAULT_WIDGETS }.split(",").mapNotNull { row ->
    val p = row.split("|")
    if (p.size < 4 || p[0] !in WIDGET_TYPES || WIDGET_STYLES.none { it.first == p[1] }) null
    else HomeWidget(p[0], p[1], p[2].toIntOrNull()?.coerceIn(0, 2) ?: 0, Uri.decode(p[3]))
}

/** Places 1x1, 2x1 and 2x2 widgets in the first free space. */
@Composable
fun WidgetGrid(list: List<HomeWidget>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = 12.dp.roundToPx()
        val columns = (constraints.maxWidth / 172.dp.roundToPx()).coerceAtLeast(2)
        val cell = (constraints.maxWidth - gap * (columns - 1)) / columns
        val tall = 168.dp.roundToPx()
        val used = HashSet<Pair<Int, Int>>()
        var rows = 0
        val spots = list.map { w ->
            var y = 0; var x = 0
            search@ while (true) {
                for (c in 0..columns - w.columns) if ((0 until w.rows).all { r -> (0 until w.columns).all { (c + it to y + r) !in used } }) { x = c; break@search }
                y++
            }
            for (r in 0 until w.rows) for (c in 0 until w.columns) used += x + c to y + r
            rows = maxOf(rows, y + w.rows)
            x to y
        }
        val placed = measurables.take(list.size).mapIndexed { i, m ->
            m.measure(Constraints.fixed(cell * list[i].columns + gap * (list[i].columns - 1), tall * list[i].rows + gap * (list[i].rows - 1)))
        }
        layout(constraints.maxWidth, (rows * (tall + gap) - gap).coerceAtLeast(0)) {
            placed.forEachIndexed { i, p -> p.place(spots[i].first * (cell + gap), spots[i].second * (tall + gap)) }
        }
    }
}

private class Look(val back: Color, val ink: Color, val accent: Color, val radius: Dp, val border: Color? = null)
@Composable
private fun lookOf(w: HomeWidget): Look {
    val accent = MaterialTheme.colorScheme.primary
    return when (w.style) {
        "ios" -> if (w.type == "note") Look(Color(0xFFF7E9A8), Color(0xFF3A3000), Color(0xFF8A6A00), 28.dp)
            else Look(if (w.type == "weather") Color(0xFF244569) else Color(0xFF1C1C1E), Color.White, Color(0xFF30D158), 28.dp)
        "pixel" -> if (w.type in setOf("weather", "calendar", "count", "note")) Look(lerp(accent, Color.Black, .68f), lerp(accent, Color.White, .75f), accent, 32.dp)
            else Look(lerp(accent, Color.White, .74f), lerp(accent, Color.Black, .78f), lerp(accent, Color.Black, .45f), 32.dp)
        "sam" -> Look(Color.White.copy(alpha = .15f), Color.White, accent, 26.dp, Color.White.copy(alpha = .18f))
        else -> Look(Color(0xFF0B0B0B), Color.White, Color(0xFFE5222B), 22.dp, Color(0xFF2B2B2B))
    }
}

private val DOTS = listOf("01110100011001110101110011000101110", "00100011000010000100001000010001110", "01110100010000100010001000100011111", "11111000100010000010000011000101110",
    "00010001100101010010111110001000010", "11111100001111000001000011000101110", "00110010001000011110100011000101110", "11111000010001000100010000100001000",
    "01110100011000101110100011000101110", "01110100011000101111000010001001100")
private val PERCENT = listOf(0 to 0, 4 to 1, 3 to 2, 2 to 3, 1 to 4, 0 to 5, 4 to 6)

/** Digits drawn as a dot matrix. */
@Composable
private fun DotText(text: String, height: Dp, color: Color) {
    val width = text.sumOf { (when (it) { ':' -> 2; '°' -> 4; else -> 6 }).toInt() } - 1
    Canvas(Modifier.widthIn(max = height * (width / 7f)).fillMaxWidth().aspectRatio(width / 7f).semantics { contentDescription = text }) {
        val u = size.height / 7
        var x = 0
        fun dot(cx: Int, cy: Int, on: Boolean = true) = drawCircle(color.copy(alpha = if (on) 1f else .13f), u * .41f, Offset((cx + .5f) * u, (cy + .5f) * u))
        for (ch in text) when (ch) {
            ':' -> { dot(x, 2); dot(x, 4); x += 2 }
            '°' -> { dot(x, 1); dot(x + 1, 0); dot(x + 1, 2); dot(x + 2, 1); x += 4 }
            '%' -> { PERCENT.forEach { dot(x + it.first, it.second) }; x += 6 }
            else -> { ch.digitToIntOrNull()?.let { d -> DOTS[d].forEachIndexed { i, c -> dot(x + i % 5, i / 5, c == '1') } }; x += 6 }
        }
    }
}

@Composable
private fun Ring(part: Float, text: String, color: Color, ink: Color) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    Canvas(Modifier.fillMaxHeight(.9f).aspectRatio(1f)) {
        val line = size.minDimension * .1f
        val box = Size(size.width - line, size.height - line)
        drawArc(ink.copy(alpha = .2f), 0f, 360f, false, Offset(line / 2, line / 2), box, style = Stroke(line))
        drawArc(color, -90f, 360 * part.coerceIn(0f, 1f), false, Offset(line / 2, line / 2), box, style = Stroke(line, cap = StrokeCap.Round))
    }
    Text(text, color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun rememberTime(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    WhileVisible(Unit) { while (true) { now = LocalDateTime.now(); delay(5_000) } }
    return now
}

/** Keeps the weather fresh for the widget; the city is chosen in the widget's own settings. */
object WeatherState { var failed by mutableStateOf(false) }
@Composable
fun WeatherUpdates(city: String) {
    val factor = LocalPerf.current.updateFactor
    WhileVisible(city to factor) {
        if (city.isBlank()) { currentWeather = null; return@WhileVisible }
        while (true) {
            val result = withContext(Dispatchers.IO) { runCatching { loadWeather(city) } }
            WeatherState.failed = result.isFailure
            result.onSuccess { currentWeather = it }
            delay((if (result.isFailure) 5 * 60_000L else 30 * 60_000L) * factor)
        }
    }
}

private fun todos(data: String) = data.lines().filter { it.length > 1 }.map { (it[0] == '1') to it.drop(1) }
private fun saveTodos(list: List<Pair<Boolean, String>>) = list.joinToString("\n") { (if (it.first) "1" else "0") + it.second }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetView(w: HomeWidget, city: String, selected: Boolean = false, change: (HomeWidget) -> Unit = {}, hold: (() -> Unit)? = null, tap: (() -> Unit)? = null) {
    val context = LocalContext.current
    val look = lookOf(w)
    val shape = RoundedCornerShape(look.radius)
    val noth = w.style == "noth"
    val big = if (w.size == 2) 76.sp else 42.sp
    val weight = when (w.style) { "sam" -> FontWeight.Light; "pixel" -> FontWeight.Medium; else -> FontWeight.Bold }
    @Composable fun small(text: String) = Text(text, fontSize = 13.sp, color = look.ink.copy(alpha = .8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    @Composable fun title(text: String) = Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    @Composable fun number(text: String, dots: Dp = 46.dp, red: Boolean = false) =
        if (noth) DotText(text, if (w.size == 2) dots * 1.8f else dots, if (red) look.accent else look.ink) else Text(text, fontSize = big, fontWeight = weight, maxLines = 1, softWrap = false)
    val border = if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else if (look.border != null) Modifier.border(1.dp, look.border, shape) else Modifier
    val locale = if (malay) Locale("ms", "MY") else Locale.ENGLISH
    // What a plain tap does
    val action: () -> Unit = tap ?: { when (w.type) {
        "timer" -> ToolClock.run {
            val now = SystemClock.elapsedRealtime()
            if (timerEnd > 0) { timerLeft = timer(now); timerEnd = 0 }
            else { if (timerLeft <= 0) timerLeft = 25 * 60_000L; timerEnd = now + timerLeft }
        }
        "weather" -> if (city.isBlank()) hold?.invoke()
        "photo", "note" -> if (w.data.isEmpty()) hold?.invoke()
    } }
    CompositionLocalProvider(LocalContentColor provides look.ink) {
        Box(Modifier.fillMaxSize().clip(shape).background(look.back).then(border)
            .combinedClickable(onLongClick = hold, onClick = action)) {
            val body = Modifier.fillMaxSize().padding(16.dp)
            when (w.type) {
                "clock" -> {
                    val now = rememberTime()
                    val hm = now.format(DateTimeFormatter.ofPattern("HH:mm"))
                    val date = now.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale))
                    when (w.style) {
                        "ios" -> Box(body, Alignment.Center) { Canvas(Modifier.fillMaxHeight().aspectRatio(1f).semantics { contentDescription = hm }) {
                            val r = size.minDimension / 2
                            drawCircle(Color.White)
                            repeat(60) { i -> val a = i * PI / 30; val q = if (i % 5 == 0) .84f else .91f
                                drawLine(Color(0xFF222222).copy(alpha = if (i % 5 == 0) 1f else .35f), center + Offset((sin(a) * r * q).toFloat(), (-cos(a) * r * q).toFloat()), center + Offset((sin(a) * r * .95f).toFloat(), (-cos(a) * r * .95f).toFloat()), r * .025f) }
                            fun hand(turn: Double, long: Float, wide: Float) = drawLine(Color.Black, center, center + Offset((sin(turn) * r * long).toFloat(), (-cos(turn) * r * long).toFloat()), r * wide, StrokeCap.Round)
                            hand((now.hour % 12 + now.minute / 60.0) * PI / 6, .5f, .09f); hand(now.minute * PI / 30, .74f, .06f)
                            drawCircle(Color(0xFFFF9500), r * .07f)
                        } }
                        "pixel" -> Box(body.padding(0.dp), Alignment.Center) {
                            Canvas(Modifier.fillMaxHeight().aspectRatio(1f)) {
                                val r = size.minDimension / 2
                                val path = Path()
                                for (i in 0..180) { val t = i / 180.0 * 2 * PI; val q = r * (.94 + .06 * cos(t * 12)); val x = (center.x + q * cos(t)).toFloat(); val y = (center.y + q * sin(t)).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                                drawPath(path, look.ink)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val f = if (w.size == 2) 92.sp else 40.sp
                                Text(hm.take(2), color = look.back, fontSize = f, lineHeight = f, fontWeight = FontWeight.Bold)
                                Text(hm.takeLast(2), color = MaterialTheme.colorScheme.primary, fontSize = f, lineHeight = f, fontWeight = FontWeight.Bold)
                            }
                        }
                        else -> Column(body, Arrangement.SpaceBetween) { small(currentWeather?.place ?: widgetName("clock")); number(hm, 38.dp); title(date) }
                    }
                }
                "weather" -> Column(body, Arrangement.SpaceBetween) {
                    val data = currentWeather
                    title(data?.place ?: say("Weather", "Cuaca"))
                    if (data == null) small(if (city.isBlank()) say("Tap to choose your city", "Ketik untuk pilih bandar") else if (WeatherState.failed) say("Could not load. Hold to change city.", "Gagal dimuatkan. Tekan lama untuk tukar bandar.") else say("Loading…", "Memuatkan…"))
                    else {
                        number("${Math.round(data.temperature)}°", 54.dp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LineIcon(when { data.rain -> "rain"; !data.day -> "focus"; data.code <= 1 -> "settings"; else -> "cloud" }, size = 24.dp); small(tr(data.label))
                        }
                    }
                }
                "calendar" -> {
                    val today = rememberTime().toLocalDate()
                    val day = today.format(DateTimeFormatter.ofPattern("EEEE", locale))
                    if (w.style == "sam") Column(body, Arrangement.SpaceBetween) {
                        title(today.format(DateTimeFormatter.ofPattern("MMMM", locale)))
                        val first = today.withDayOfMonth(1).dayOfWeek.value % 7
                        val cells = List(first) { 0 } + (1..today.lengthOfMonth())
                        cells.chunked(7).forEach { week -> Row(Modifier.fillMaxWidth()) { repeat(7) { i ->
                            val d = week.getOrNull(i) ?: 0
                            Box(Modifier.weight(1f).height(if (w.size == 2) 38.dp else 17.dp), Alignment.Center) {
                                if (d == today.dayOfMonth) Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(CircleShape).background(look.accent))
                                if (d > 0) Text("$d", fontSize = if (w.size == 2) 16.sp else 11.sp, lineHeight = 14.sp, color = if (d == today.dayOfMonth) MaterialTheme.colorScheme.onPrimary else look.ink)
                            }
                        } } }
                    } else Column(body, Arrangement.SpaceBetween) {
                        Text(day, fontWeight = FontWeight.SemiBold, color = if (w.style == "ios") Color(0xFFFF453A) else look.ink)
                        if (noth) number("%02d".format(today.dayOfMonth), 66.dp, true) else Text("${today.dayOfMonth}", fontSize = if (w.size == 2) 130.sp else 64.sp, lineHeight = if (w.size == 2) 130.sp else 64.sp, fontWeight = if (w.style == "ios") FontWeight.Normal else FontWeight.Medium)
                        small(today.format(DateTimeFormatter.ofPattern("MMM yyyy", locale)))
                    }
                }
                "battery" -> {
                    var level by remember { mutableStateOf(battery(context)) }
                    WhileVisible(Unit) { while (true) { level = battery(context); delay(30_000) } }
                    val v = level.percent ?: 0
                    val state = if (level.charging == true) say("Charging", "Mengecas") else say("On battery", "Guna bateri")
                    when (w.style) {
                        "ios" -> Box(body) { Ring(v / 100f, "$v%", if (v <= 20) Color(0xFFFF453A) else look.accent, look.ink) }
                        "pixel" -> { Box(Modifier.fillMaxHeight().fillMaxWidth(v / 100f).background(MaterialTheme.colorScheme.primary.copy(alpha = .55f))); Column(body, Arrangement.SpaceBetween) { title(state); number("$v%") } }
                        else -> Column(body, Arrangement.SpaceBetween) {
                            title(widgetName("battery")); number("$v%", 44.dp)
                            if (noth) Canvas(Modifier.fillMaxWidth().height(8.dp)) { repeat(20) { drawCircle(look.ink.copy(alpha = if (it < v / 5) 1f else .2f), size.width / 56, Offset((it + .5f) * size.width / 20, center.y)) } }
                            else LinearProgressIndicator({ v / 100f }, Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), color = look.ink, trackColor = look.ink.copy(alpha = .2f))
                        }
                    }
                }
                "music" -> MusicWidget(w, look, body)
                "todo" -> Column(body.verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
                    title(widgetName("todo"))
                    val list = todos(w.data)
                    if (list.isEmpty()) small(say("Hold to add tasks", "Tekan lama untuk tambah tugasan"))
                    list.forEachIndexed { i, (done, text) ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).then(if (tap != null) Modifier else Modifier.clickable { change(w.copy(data = saveTodos(list.mapIndexed { j, t -> if (i == j) !t.first to t.second else t }))) }),
                            Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(20.dp).clip(if (w.style == "ios" || noth) CircleShape else RoundedCornerShape(6.dp)).background(if (done) look.accent else look.ink.copy(alpha = .2f)), Alignment.Center) { if (done) LineIcon("check", look.back.copy(alpha = 1f), 14.dp) }
                            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, color = look.ink.copy(alpha = if (done) .55f else 1f))
                        }
                    }
                }
                "timer" -> {
                    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
                    val running = ToolClock.timerEnd > 0
                    WhileVisible(running) { while (running) { now = SystemClock.elapsedRealtime(); delay(500) } }
                    val left = ToolClock.timer(if (running) now else 0L)
                    val text = "%02d:%02d".format(left / 60000, left / 1000 % 60)
                    if (w.style == "ios") Box(body) { Ring((left / 1_500_000f).coerceIn(0f, 1f), text, Color(0xFFFF9F0A), look.ink) }
                    else Column(body, Arrangement.SpaceBetween) { title(widgetName("timer")); number(text, 34.dp, running); small(if (running) say("Tap to pause", "Ketik untuk jeda") else say("Tap to start", "Ketik untuk mula")) }
                }
                "storage" -> {
                    val (used, total) = remember { runCatching { StatFs(Environment.getDataDirectory().path).let { (it.totalBytes - it.availableBytes) to it.totalBytes } }.getOrDefault(0L to 1L) }
                    val part = used.toFloat() / total
                    fun gb(b: Long) = "${Math.round(b / 1e9)} GB"
                    Column(body, Arrangement.SpaceBetween) {
                        title(widgetName("storage")); number(if (noth) "${(part * 100).toInt()}%" else gb(used), 46.dp)
                        if (!noth) LinearProgressIndicator({ part }, Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), color = look.accent, trackColor = look.ink.copy(alpha = .2f))
                        small((if (noth) gb(used) + " " else "") + say("of ", "daripada ") + gb(total))
                    }
                }
                "toggles" -> Row(body, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    val quick = rememberQuick()
                    listOf(quick.wifi, quick.bluetooth, quick.focus, quick.torch).forEach { q ->
                        Box(Modifier.weight(1f), Alignment.Center) {
                            Box(Modifier.widthIn(max = if (w.size == 2) 96.dp else 62.dp).fillMaxWidth().aspectRatio(1f).clip(if (w.style == "sam") RoundedCornerShape(20.dp) else CircleShape)
                                .background(if (q.on) look.accent else look.ink.copy(alpha = .16f)).then(if (tap != null) Modifier else Modifier.clickable { q.click() }).semantics { contentDescription = q.name }, Alignment.Center) {
                                LineIcon(q.icon, if (q.on && look.accent.luminance() > .4f) Color(0xFF111111) else if (q.on) Color.White else look.ink)
                            }
                        }
                    }
                }
                "photo" -> if (w.data.isEmpty()) Column(body, Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { LineIcon("wallpaper", size = 32.dp); small(say("Tap to choose a picture", "Ketik untuk pilih gambar")) }
                    else AsyncImage(w.data, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = if (noth) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null)
                "count" -> {
                    val parts = w.data.split("\n")
                    val target = runCatching { LocalDate.parse(parts[1]) }.getOrNull() ?: LocalDate.of(LocalDate.now().year + 1, 1, 1)
                    val days = ChronoUnit.DAYS.between(rememberTime().toLocalDate(), target)
                    Column(body, Arrangement.SpaceBetween) {
                        title(parts[0].ifEmpty { say("New Year", "Tahun Baharu") })
                        if (noth) number("${Math.abs(days)}", 62.dp, true) else Text("${Math.abs(days)}", fontSize = if (w.size == 2) 120.sp else 58.sp, lineHeight = if (w.size == 2) 120.sp else 58.sp, fontWeight = weight)
                        small(if (days >= 0) say("days left", "hari lagi") else say("days ago", "hari lalu"))
                    }
                }
                else -> Column(body, Arrangement.spacedBy(6.dp)) { title(widgetName("note")); Text(w.data.ifEmpty { say("Tap to write", "Ketik untuk tulis") }, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun MusicWidget(w: HomeWidget, look: Look, body: Modifier) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaController?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    WhileVisible(Unit) { while (true) { player = musicSessions(context)?.firstOrNull(); tick++; delay(1500) } }
    tick
    val data = player?.metadata
    val playing = player?.playbackState?.state == PlaybackState.STATE_PLAYING
    val art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
    val name = data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: say("Nothing playing", "Tiada lagu dimainkan")
    val artist = data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
    @Composable fun cover(modifier: Modifier) = Box(modifier.clip(if (w.style == "pixel") CircleShape else RoundedCornerShape(16.dp)).background(look.ink.copy(alpha = .15f)), Alignment.Center) {
        if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            colorFilter = if (w.style == "noth") ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null)
        else LineIcon("music", size = 28.dp)
    }
    @Composable fun info() = Column {
        Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (artist.isNotEmpty()) Text(artist, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = look.ink.copy(alpha = .8f))
        Row {
            val c = player?.transportControls
            IconButton({ c?.skipToPrevious() }, enabled = c != null) { LineIcon("prev") }
            IconButton({ if (playing) c?.pause() else c?.play() }, enabled = c != null) { LineIcon(if (playing) "pause" else "play", size = 26.dp) }
            IconButton({ c?.skipToNext() }, enabled = c != null) { LineIcon("next") }
        }
    }
    when (w.size) {
        1 -> Row(body, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { cover(Modifier.fillMaxHeight().aspectRatio(1f)); Box(Modifier.weight(1f)) { info() } }
        0 -> Column(body.padding(0.dp), Arrangement.spacedBy(4.dp)) { cover(Modifier.weight(1f).aspectRatio(1f)); info() }
        else -> Column(body, Arrangement.spacedBy(10.dp)) { cover(Modifier.weight(1f).fillMaxWidth()); info() }
    }
}

/** Widgets on Home; hold one to change it. */
@Composable
fun HomeWidgets(list: List<HomeWidget>, city: String, selected: Int, save: (List<HomeWidget>) -> Unit, select: (Int) -> Unit, add: () -> Unit) {
    WeatherUpdates(city)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column {
                Text("Widget", style = MaterialTheme.typography.titleLarge)
                Text(say("Hold a widget to change it", "Tekan lama widget untuk ubah"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
            }
            FilledTonalButton(add) { LineIcon("plus", size = 18.dp); Spacer(Modifier.width(8.dp)); Text(say("Add widget", "Tambah widget")) }
        }
        WidgetGrid(list) {
            list.forEachIndexed { i, w ->
                Box(Modifier.appear(i)) { WidgetView(w, city, i == selected, { next -> save(list.toMutableList().also { it[i] = next }) }, { select(i) }, if (selected >= 0) ({ select(i) }) else null) }
            }
        }
    }
}

@Composable
private fun Chips(title: String, names: List<String>, chosen: Int, pick: (Int) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { names.forEachIndexed { i, n -> FilterChip(i == chosen, { pick(i) }, { Text(n) }) } }
}

@Composable
fun BoxScope.WidgetEditor(list: List<HomeWidget>, index: Int, city: String, save: (List<HomeWidget>) -> Unit, setCity: (String) -> Unit, select: (Int) -> Unit) {
    val w = list.getOrNull(index) ?: return
    val context = LocalContext.current
    BackHandler { select(-1) }
    fun change(next: HomeWidget) = save(list.toMutableList().also { it[index] = next })
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); change(w.copy(data = uri.toString())) }
    }
    Surface(Modifier.align(Alignment.BottomCenter).widthIn(max = 720.dp).fillMaxWidth().imePadding(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 16.dp) {
        Column(Modifier.padding(20.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(widgetName(w.type), style = MaterialTheme.typography.titleLarge)
                Button({ select(-1) }) { Text(say("Done", "Selesai")) }
            }
            Chips(say("Style", "Gaya"), WIDGET_STYLES.map { it.second }, WIDGET_STYLES.indexOfFirst { it.first == w.style }) { change(w.copy(style = WIDGET_STYLES[it].first)) }
            Chips(say("Size", "Saiz"), listOf(say("Small", "Kecil"), say("Wide", "Lebar"), say("Large", "Besar")), w.size) { change(w.copy(size = it)) }
            key(index) { when (w.type) {
                "weather" -> {
                    var text by remember { mutableStateOf(city) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(text, { text = it }, Modifier.weight(1f), label = { Text(tr("Your city")) }, singleLine = true)
                        Button({ setCity(text.trim()) }) { Text("OK") }
                    }
                    Text((if (WeatherState.failed && city.isNotBlank()) say("City not found or no internet. ", "Bandar tidak dijumpai atau tiada internet. ") else "") + "Open-Meteo.com", style = MaterialTheme.typography.labelSmall)
                }
                "photo" -> Button({ pick.launch(arrayOf("image/*")) }) { Text(say("Choose picture", "Pilih gambar")) }
                "note" -> { var text by remember { mutableStateOf(w.data) }; OutlinedTextField(text, { text = it.take(300); change(w.copy(data = text)) }, Modifier.fillMaxWidth(), label = { Text(widgetName("note")) }, maxLines = 4) }
                "todo" -> {
                    var text by remember { mutableStateOf("") }
                    val items = todos(w.data)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(text, { text = it.replace("\n", " ").take(80) }, Modifier.weight(1f), label = { Text(tr("New task")) }, singleLine = true)
                        Button({ change(w.copy(data = saveTodos(items + (false to text.trim())))); text = "" }, enabled = text.isNotBlank()) { Text(tr("Add")) }
                    }
                    items.forEachIndexed { i, t -> Row(verticalAlignment = Alignment.CenterVertically) { Text(t.second, Modifier.weight(1f)); TextButton({ change(w.copy(data = saveTodos(items.filterIndexed { j, _ -> j != i }))) }) { Text(tr("Remove")) } } }
                }
                "count" -> {
                    var name by remember { mutableStateOf(w.data.split("\n")[0]) }
                    var date by remember { mutableStateOf(w.data.split("\n").getOrNull(1).orEmpty()) }
                    val valid = runCatching { LocalDate.parse(date.trim()) }.isSuccess
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(name, { name = it.replace("\n", " ").take(30) }, Modifier.weight(1f), label = { Text(say("Event", "Acara")) }, singleLine = true)
                        OutlinedTextField(date, { date = it }, Modifier.weight(1f), label = { Text("2027-03-20") }, singleLine = true, isError = date.isNotEmpty() && !valid)
                        Button({ change(w.copy(data = name.trim() + "\n" + date.trim())) }, enabled = valid) { Text("OK") }
                    }
                }
                "timer" -> Chips(say("Length", "Tempoh"), listOf("5 min", "15 min", "25 min", "50 min"), -1) { ToolClock.timerEnd = 0; ToolClock.timerLeft = listOf(5, 15, 25, 50)[it] * 60_000L }
            } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fun move(by: Int) { val to = index + by; if (to in list.indices) { save(list.toMutableList().also { it.add(to, it.removeAt(index)) }); select(to) } }
                OutlinedButton({ move(-1) }, enabled = index > 0) { Text(say("Move left", "Alih ke kiri")) }
                OutlinedButton({ move(1) }, enabled = index < list.lastIndex) { Text(say("Move right", "Alih ke kanan")) }
                OutlinedButton({ select(-1); save(list.filterIndexed { i, _ -> i != index }) }) { Text(tr("Remove"), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

/** All widgets in one look; tap to place one on Home. */
@Composable
fun WidgetGallery(start: String, city: String, add: (HomeWidget) -> Unit, close: () -> Unit) {
    var style by remember { mutableStateOf(start) }
    val context = LocalContext.current
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 32.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                IconButton(close, Modifier.semantics { contentDescription = say("Back", "Kembali") }) { LineIcon("left") }
                Text(say("Add widget", "Tambah widget"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                WIDGET_STYLES.forEach { (id, name) -> FilterChip(id == style, { style = id }, { Text(name) }) }
            }
            val list = WIDGET_TYPES.map { newWidget(it, style) }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WidgetGrid(list) { list.forEach { w -> Box { WidgetView(w, city, tap = {
                    add(w); android.widget.Toast.makeText(context, widgetName(w.type) + say(" added to Home", " ditambah ke Utama"), android.widget.Toast.LENGTH_SHORT).show()
                }) } } }
            }
        }
    }
}
