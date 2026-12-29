package com.cinematic.os

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** The editor of a widget and of the lock screen, and the page with all designs. Every choice shows at once. */

val INKS = listOf(0, 0xFFFFFFFF.toInt(), 0xFF171B26.toInt(), 0xFFFFD08A.toInt(), 0xFFFF7A6B.toInt(), 0xFFFF5FD6.toInt(), 0xFFB98CFF.toInt(), 0xFF6FB5FF.toInt(), 0xFF4FE0C0.toInt(), 0xFF9BDC6A.toInt())
private val BACKS = listOf(0, 0xFF0A0A0A.toInt(), 0xFFF4F2ED.toInt(), 0xFF43372F.toInt(), 0xFFF7EDD7.toInt(), 0xFF3C61C9.toInt(), 0xFF14523F.toInt(), 0xFF7A2340.toInt(), 0xFF3B2A78.toInt(), 0xFFB9C6A3.toInt())
val WEIGHTS = listOf(300 to ("Thin" to "Nipis"), 400 to ("Normal" to "Biasa"), 500 to ("Medium" to "Sederhana"), 700 to ("Bold" to "Tebal"))

/** A panel at the side on a wide screen, at the bottom on an upright one, so that what is edited stays in sight. */
@Composable
fun BoxScope.SideSheet(title: String, close: () -> Unit, undo: (() -> Unit)? = null, foot: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = close)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).imePadding()) {
        val wide = maxWidth > maxHeight
        Surface((if (wide) Modifier.align(Alignment.CenterEnd).padding(14.dp).width(412.dp).fillMaxHeight() else Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().height(maxHeight * .54f)).clickable(remember { MutableInteractionSource() }, null) {},
            shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 20.dp) {
            Column {
                Row(Modifier.padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                    if (undo != null) IconButton(undo, Modifier.semantics { contentDescription = say("Start again", "Mula semula") }) { ModIcon("undo", 22.dp) }
                    IconButton(close, Modifier.semantics { contentDescription = tr("Close") }) { LineIcon("close") }
                }
                Column(Modifier.weight(1f).smoothScroll().padding(horizontal = 24.dp, vertical = 6.dp), Arrangement.spacedBy(16.dp), content = content)
                if (foot != null) Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp), content = foot)
            }
        }
    }
}
@Composable
fun Opt(name: String, value: String = "", content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(name, color = LocalContentColor.current.copy(alpha = .72f), style = MaterialTheme.typography.bodyMedium); if (value.isNotEmpty()) Text(value, color = LocalContentColor.current.copy(alpha = .72f), style = MaterialTheme.typography.bodyMedium) }
    content()
}
@Composable
fun Pill(on: Boolean, click: () -> Unit, content: @Composable RowScope.() -> Unit) { val main = MaterialTheme.colorScheme.primary; val shape = RoundedCornerShape(15.dp)
    Row(Modifier.clip(shape).background(if (on) main.copy(alpha = .34f) else LocalContentColor.current.copy(alpha = .08f)).then(if (on) Modifier.border(1.5.dp, main, shape) else Modifier).clickable(onClick = click).semantics { selected = on }.heightIn(min = 44.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content = content) }
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Picks(all: List<Pair<T, String>>, now: T?, pick: (T) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { all.forEach { (v, n) -> Pill(v == now, { pick(v) }) { Text(n, maxLines = 1, style = MaterialTheme.typography.labelLarge) } } }
/** The number is kept only when the finger lifts, but everything follows it before. */
@Composable
fun Slide(name: String, value: Int, range: IntRange, unit: String = "%", change: (Int) -> Unit) = Opt(name, "$value$unit") { Slider(value.toFloat(), { change(Math.round(it)) }, Modifier.semantics { contentDescription = name }, valueRange = range.first.toFloat()..range.last.toFloat()) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Fonts(now: String, pick: (String) -> Unit) {
    val c = LocalContext.current
    var own by remember { mutableStateOf(OwnFonts.own(c)) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { val n = OwnFonts.add(c, uri); if (n == null) Toast.makeText(c, say("This file is no font (.ttf or .otf)", "Fail ini bukan font (.ttf atau .otf)"), Toast.LENGTH_SHORT).show() else { own = OwnFonts.own(c); pick(n) } } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        (FONT_SIZE.keys + own).forEach { f -> Pill(f == now, { pick(f) }) { Text(OwnFonts.label(f), maxLines = 1, style = TextStyle(fontFamily = rememberFont(f, 500), fontSize = (16 * (FONT_SIZE[f] ?: 1f)).sp)) } }
        Pill(false, { file.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/vnd.ms-opentype", "application/octet-stream")) }) { LineIcon("plus", size = 16.dp); Text(say("Your own font file", "Fail font sendiri"), style = MaterialTheme.typography.labelLarge) }
    }
}
/** Ready colours, the theme's one first, and any other colour by hue, strength and light. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Colours(all: List<Int>, now: Int, pick: (Int) -> Unit) {
    var more by remember { mutableStateOf(false) }
    val main = MaterialTheme.colorScheme.primary; val ink = LocalContentColor.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        all.forEach { v -> val on = v == now
            Box(Modifier.size(40.dp).clip(CircleShape).then(if (on) Modifier.border(2.5.dp, ink, CircleShape).padding(5.dp) else Modifier).clip(CircleShape).background(if (v == 0) main else Color(v)).border(1.dp, ink.copy(alpha = .3f), CircleShape).clickable { pick(v) }.semantics { selected = on; contentDescription = if (v == 0) say("Follow theme", "Ikut tema") else say("Colour ", "Warna ") + "#%06X".format(v and 0xFFFFFF) }, Alignment.Center) { if (v == 0) Text("A", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium) } }
        Box(Modifier.size(40.dp).clip(CircleShape).then(if (now !in all) Modifier.border(2.5.dp, ink, CircleShape).padding(5.dp) else Modifier).clip(CircleShape).background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))).clickable { more = !more }.semantics { contentDescription = say("Your own colour", "Warna sendiri") })
    }
    if (more) {
        val hsv = remember(now) { FloatArray(3).also { android.graphics.Color.colorToHSV(if (now == 0) main.toArgb() else now, it) } }
        // The hue is kept here, because grey and black have none
        var h by remember { mutableFloatStateOf(hsv[0]) }; var s by remember { mutableFloatStateOf(hsv[1]) }; var v by remember { mutableFloatStateOf(hsv[2]) }
        fun set() = pick(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
        listOf(Triple(say("Hue", "Rona"), h / 360f) { x: Float -> h = x * 360f }, Triple(say("Strength", "Kepekatan"), s) { x: Float -> s = x }, Triple(say("Light", "Kecerahan"), v) { x: Float -> v = x }).forEach { (n, at, go) -> Row(verticalAlignment = Alignment.CenterVertically) { Text(n, Modifier.width(84.dp), style = MaterialTheme.typography.bodyMedium); Slider(at, { go(it); set() }, Modifier.weight(1f).semantics { contentDescription = n }) } }
    }
}
/** A small sign of a style. */
@Composable
fun LookCard(id: String, on: Boolean, click: () -> Unit) {
    val k = LOOKS[id]; val shape = RoundedCornerShape(minOf(k?.corner ?: 18, 20).dp)
    Column(Modifier.width(80.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = click).semantics { selected = on }.padding(vertical = 3.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(78.dp, 56.dp).then(if (on) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp)).padding(4.dp) else Modifier.padding(2.dp)).clip(shape).then(when {
            k == null -> Modifier.background(Brush.sweepGradient(listOf(Color(0xFFF4F2ED), Color(0xFFFF5FD6), Color(0xFF3C61C9), Color(0xFFB9C6A3), Color(0xFFF4F2ED))))
            k.fill == Fill.BLEND -> Modifier.background(Brush.linearGradient(listOf(Color(k.back), Color(k.back2)))); k.fill == Fill.NONE -> Modifier.border(1.dp, LocalContentColor.current.copy(alpha = .4f), shape); k.back == 0L -> Modifier.background(Brush.linearGradient(listOf(Color(0xFF6C6976), Color(0xFF2C2A35)))); else -> Modifier.background(Color(k.back)) })
            .then(if (k?.border == 2) Modifier.border(1.5.dp, Color(k.accent), shape) else Modifier), Alignment.Center) {
            if (k != null) Text("12:45", color = if (k.ink == 0L) (if (k.fill == Fill.NONE) LocalContentColor.current else Color.White) else Color(k.ink), maxLines = 1, softWrap = false, style = TextStyle(fontFamily = rememberFont(k.font, k.weight), fontSize = (19 * (FONT_SIZE[k.font] ?: 1f)).sp))
        }
        Text(k?.name ?: say("Mixed", "Campur"), maxLines = 1, style = MaterialTheme.typography.labelSmall)
    }
}
private fun designName(d: Design) = say(d.en, d.ms)
private val sizeNames get() = listOf(say("Small", "Kecil"), say("Wide", "Lebar"), say("Large", "Besar"), say("Tall", "Tinggi"))
/** An older widget in the nearest new design; it only changes when something is chosen. */
fun reborn(w: HomeWidget): HomeWidget { if (w.own != null) return w; val id = DESIGNS.entries.firstOrNull { it.value.type == w.type }?.key ?: "note"; val d = DESIGNS.getValue(id); return HomeWidget(w.type, "own", w.size.takeIf { it in d.sizes } ?: d.sizes[0], w.data, style(mapOf("ios" to "ios", "pixel" to "pixel", "sam" to "sam", "noth" to "noth")[w.style].orEmpty(), id)) }

@Composable
fun BoxScope.WidgetEditor(list: List<HomeWidget>, index: Int, city: String, save: (List<HomeWidget>) -> Unit, setCity: (String) -> Unit, select: (Int) -> Unit) {
    val old = list.getOrNull(index) ?: return
    val c = LocalContext.current
    val first = remember(index) { old }
    val w = reborn(old); val o = w.own!!; val d = DESIGNS.getValue(o.design)
    fun change(next: HomeWidget) = save(list.toMutableList().also { it[index] = next })
    fun own(next: Own) = change(w.copy(own = next))
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); change(w.copy(data = uri.toString())) } }
    SideSheet(designName(d), { select(-1) }, { change(first) }, {
        OutlinedButton({ select(-1); save(list.filterIndexed { i, _ -> i != index }) }, Modifier.weight(1f)) { Text(tr("Remove"), color = MaterialTheme.colorScheme.error) }
        Button({ select(-1) }, Modifier.weight(1f)) { Text(say("Done", "Selesai")) }
    }) {
        key(index, o.design) { Content(w, city, setCity, { picture.launch(arrayOf("image/*")) }) { change(it) } }
        Opt(say("Style", "Gaya")) { LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), flingBehavior = rememberGlide()) { items(LOOKS.keys.toList()) { k -> LookCard(k, o.look == k) { own(style(k, o.design).copy(size = o.size, align = o.align)) } } } }
        Opt(say("Design", "Reka bentuk")) { Picks(DESIGNS.filter { it.value.group == d.group && (it.value.type == d.type || d.group != "Tools") }.map { it.key to designName(it.value) }, o.design) { id -> val n = DESIGNS.getValue(id); change(w.copy(type = n.type, size = w.size.takeIf { it in n.sizes } ?: n.sizes[0], own = o.copy(design = id))) } }
        if (d.sizes.size > 1) Opt(say("Size on Home", "Saiz di Utama")) { Picks(d.sizes.sorted().map { it to sizeNames[it] }, w.size) { change(w.copy(size = it)) } }
        Opt(say("Place on Home", "Kedudukan di Utama")) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun move(by: Int) { val to = index + by; if (to in list.indices) { save(list.toMutableList().also { it.add(to, it.removeAt(index)) }); select(to) } }
            OutlinedButton({ move(-1) }, enabled = index > 0) { Text(say("Earlier", "Ke depan")) }; OutlinedButton({ move(1) }, enabled = index < list.lastIndex) { Text(say("Later", "Ke belakang")) } } }
        Opt("Font") { Fonts(o.font) { own(o.copy(font = it)) } }
        Slide(say("Text size", "Saiz tulisan"), o.size, 60..150) { own(o.copy(size = it)) }
        Opt(say("Thickness", "Ketebalan")) { Picks(WEIGHTS.map { it.first to say(it.second.first, it.second.second) }, o.weight) { own(o.copy(weight = it)) } }
        Opt(say("Text colour", "Warna tulisan")) { Colours(INKS, o.ink) { own(o.copy(ink = it)) } }
        Opt(say("Accent colour", "Warna aksen")) { Colours(INKS, o.accent) { own(o.copy(accent = it)) } }
        Opt(say("Background", "Latar")) { Picks(listOf(Fill.SOLID to say("Solid", "Penuh"), Fill.GLASS to say("Glass", "Kaca"), Fill.BLEND to say("Gradient", "Gradien"), Fill.PICTURE to say("Bedroom", "Bilik"), Fill.NONE to say("None", "Tiada")), o.fill) { own(o.copy(fill = it)) } }
        if (o.fill != Fill.NONE && o.fill != Fill.PICTURE) { Opt(say("Background colour", "Warna latar")) { Colours(BACKS, o.back) { own(o.copy(back = it)) } }
            if (o.fill == Fill.BLEND) Opt(say("Second colour", "Warna kedua")) { Colours(BACKS.drop(1), o.back2) { if (it != 0) own(o.copy(back2 = it)) } }
            Slide(say("Opacity", "Kelegapan"), o.clear, 10..100) { own(o.copy(clear = it)) } }
        Slide(say("Corners", "Bucu"), o.corner, 0..60, "") { own(o.copy(corner = it)) }
        Opt(say("Border", "Garis tepi")) { Picks(listOf(0 to say("None", "Tiada"), 1 to say("Thin", "Nipis"), 2 to say("Accent", "Aksen")), o.border) { own(o.copy(border = it)) } }
        Opt(say("Alignment", "Susunan")) { Picks(listOf(0 to say("Left", "Kiri"), 1 to say("Centre", "Tengah"), 2 to say("Right", "Kanan")), o.align) { own(o.copy(align = it)) } }
    }
}
/** What the person types or picks for a widget. */
@Composable
private fun Content(w: HomeWidget, city: String, setCity: (String) -> Unit, picture: () -> Unit, change: (HomeWidget) -> Unit) { when (w.type) {
    "weather" -> { var text by remember { mutableStateOf(city) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(text, { text = it }, Modifier.weight(1f), label = { Text(tr("Your city")) }, singleLine = true); Button({ setCity(text.trim()) }) { Text("OK") } }
        Text((if (WeatherState.failed && city.isNotBlank()) say("City not found or no internet. ", "Bandar tidak dijumpai atau tiada internet. ") else "") + "Open-Meteo.com", style = MaterialTheme.typography.labelSmall) }
    "photo" -> Button(picture) { Text(say("Choose picture", "Pilih gambar")) }
    "note" -> { var text by remember { mutableStateOf(w.data) }; OutlinedTextField(text, { text = it.take(300); change(w.copy(data = text)) }, Modifier.fillMaxWidth(), label = { Text(widgetName("note")) }, maxLines = 4) }
    "todo" -> { var text by remember { mutableStateOf("") }; val items = todos(w.data)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(text, { text = it.replace("\n", " ").take(80) }, Modifier.weight(1f), label = { Text(tr("New task")) }, singleLine = true); Button({ change(w.copy(data = saveTodos(items + (false to text.trim())))); text = "" }, enabled = text.isNotBlank()) { Text(tr("Add")) } }
        items.forEachIndexed { i, t -> Row(verticalAlignment = Alignment.CenterVertically) { Text(t.second, Modifier.weight(1f)); TextButton({ change(w.copy(data = saveTodos(items.filterIndexed { j, _ -> j != i }))) }) { Text(tr("Remove")) } } } }
    "count" -> { var name by remember { mutableStateOf(w.data.split("\n")[0]) }; var date by remember { mutableStateOf(w.data.split("\n").getOrNull(1).orEmpty()) }; val valid = runCatching { LocalDate.parse(date.trim()) }.isSuccess
        OutlinedTextField(name, { name = it.replace("\n", " ").take(30) }, Modifier.fillMaxWidth(), label = { Text(say("Event", "Acara")) }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(date, { date = it }, Modifier.weight(1f), label = { Text(say("Date, such as 2027-03-20", "Tarikh, contoh 2027-03-20")) }, singleLine = true, isError = date.isNotEmpty() && !valid); Button({ change(w.copy(data = name.trim() + "\n" + date.trim())) }, enabled = valid) { Text("OK") } } }
    "timer" -> Opt(say("Length", "Tempoh")) { Picks(listOf(5, 15, 25, 50).map { it to "$it min" }, null) { ToolClock.timerEnd = 0; ToolClock.timerLeft = it * 60_000L } }
} }

/** Every design, in its own style or all in one; a press puts it on Home. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetGallery(first: String, city: String, add: (HomeWidget) -> Unit, close: () -> Unit) {
    val c = LocalContext.current
    var look by remember { mutableStateOf(first.takeIf { it in LOOKS }.orEmpty()) }; var group by remember { mutableStateOf("") }
    BackHandler(onBack = close); WeatherUpdates(city)
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
        Image(ImageBitmap.imageResource(R.drawable.room_soft), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = .7f)))
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 32.dp).padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { IconButton(close, Modifier.semantics { contentDescription = say("Back", "Kembali") }) { LineIcon("left") }; Text(say("Add widget", "Tambah widget"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge); Text(say("${DESIGNS.size} designs, ${LOOKS.size} styles", "${DESIGNS.size} reka bentuk, ${LOOKS.size} gaya"), style = MaterialTheme.typography.bodySmall) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), flingBehavior = rememberGlide()) { items(listOf("") + LOOKS.keys) { k -> LookCard(k, look == k) { look = k } } }
            Picks(listOf("" to tr("All")) + GROUPS.map { it.first to say(it.first, it.second) }, group) { group = it }
            val list = remember(look, group) { DESIGNS.filter { group.isEmpty() || it.value.group == group }.keys.map { designed(it, look) } }
            Column(Modifier.smoothScroll().padding(bottom = 40.dp)) { WidgetGrid(list) { list.forEach { w -> Box(Modifier.semantics { contentDescription = designName(DESIGNS.getValue(w.own!!.design)) }) { WidgetView(w, city, tap = { add(w); Toast.makeText(c, designName(DESIGNS.getValue(w.own!!.design)) + say(" added to Home", " ditambah ke Utama"), Toast.LENGTH_SHORT).show() }) } } } }
        } }
    }
}
