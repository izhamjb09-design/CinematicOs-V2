package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/*
 * Parts that only the One UI identity has: neutral cards, the floating Quick Panel, the app drawer, the clock card. Every value and every switch is the one the
 * other identities use. All shapes, signs and colours are drawn here; nothing comes from another maker.
 */

object One { fun ground(light: Boolean) = CinematicThemeEngine.wash(if (light) Color(0xFFF1F1F4) else Color(0xFF010102)); fun card(light: Boolean) = CinematicThemeEngine.wash(if (light) Color(0xFFFCFCFE) else Color(0xFF17171A))
    val on get() = CinematicThemeEngine.own ?: Color(0xFF3E91FF) }
/** Inside a floating panel the cards are light strips on its dark ground. */
val LocalPanelCards = compositionLocalOf { false }
@Composable
fun Modifier.oneCard(radius: Dp = 26.dp): Modifier = clip(RoundedCornerShape(radius * Radius.part)).background(One.card(MaterialTheme.colorScheme.background.luminance() > .5f))
/** The ground of a floating panel. */
@Composable
fun Modifier.onePanel(): Modifier = crystal(32.dp, Tone.DARK).background(Color(0x7A141417))
/** Two and more words in one line under a title, in the accent, with a list that opens there. */
@Composable
fun OneChoice(title: String, names: List<String>, chosen: Int, pick: (Int) -> Unit) { var open by remember { mutableStateOf(false) }; val now = names.getOrElse(chosen) { say("Choose", "Pilih") }
    Box(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().rowLine().clickable { open = true }.semantics(mergeDescendants = true) { contentDescription = "$title, $now"; role = Role.DropdownList }.heightIn(min = 64.dp).padding(vertical = 11.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) { Text(title, style = MaterialTheme.typography.bodyLarge); Text(now, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) }
        GlassMenu(open, { open = false }, 30.dp, end = false) { val t = tintOf(Tone.FOLLOW).ink; names.forEachIndexed { i, n -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).clickable { open = false; pick(i) }.semantics { selected = i == chosen }.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text(n, Modifier.weight(1f), if (i == chosen) MaterialTheme.colorScheme.primary else t, fontWeight = if (i == chosen) FontWeight.SemiBold else FontWeight.Normal, style = MaterialTheme.typography.bodyLarge); if (i == chosen) LineIcon("check", MaterialTheme.colorScheme.primary, 18.dp) } } } } }

// ---- Quick Panel ----

/** What the Quick Panel shows and what a press on it does. The values are read and set by the Control Center. */
internal class QuickDeeds(val tool: (String) -> Tool, val press: (String) -> Unit, val long: (String) -> Unit, val mark: (String) -> Modifier, val net: () -> Unit, val blue: () -> Unit, val light: (Float, Boolean) -> Unit, val auto: () -> Unit, val loud: (Float, Boolean) -> Unit,
    val allLoud: () -> Unit, val output: () -> Unit, val cast: () -> Unit, val hub: () -> Unit, val settings: () -> Unit, val power: () -> Unit, val save: (CcLayout) -> Unit, val after: () -> Unit)

@Composable
private fun WideKey(icon: String, name: String, note: String, on: Boolean, modifier: Modifier, act: () -> Unit, more: () -> Unit) = Row(modifier.height(74.dp).glassPane(37.dp).padding(start = 11.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(50.dp).clip(CircleShape).background(if (on) QUICK_ON else Color(0x38000000)).clickable(onClick = act).semantics { contentDescription = "$name, $note" }, Alignment.Center) { GlassIcon(icon, 24.dp, if (on) QUICK_INK else Color.White) }
    Column(Modifier.weight(1f).fillMaxHeight().clickable(onClick = more).semantics(mergeDescendants = true) { contentDescription = name + say(", more", ", lagi") }.padding(start = 11.dp, end = 12.dp), Arrangement.Center) { SheetText(name, 15f, weight = FontWeight.SemiBold); if (note.isNotEmpty()) SheetText(note, 12.5f, color = SHEET_SOFT, weight = FontWeight.Normal) } }

private val QUICK_ON = Color(0xFFF1F1F4); private val QUICK_INK = Color(0xFF26262B)
/** A thick bar that fills with white from the left. */
@Composable
private fun WideBar(icon: String, /** The filling grows from grey to white */ soft: Boolean, warm: Boolean, name: String, value: Float, modifier: Modifier, hold: () -> Unit, change: (Float, Boolean) -> Unit) { val send by rememberUpdatedState(change); val more by rememberUpdatedState(hold); val now by rememberUpdatedState(value); var at by remember { mutableFloatStateOf(0f) }
    val shown by animateFloatAsState(value.coerceIn(0f, 1f), spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh), label = "bar")
    Box(modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color.White.copy(alpha = .16f)).semantics { contentDescription = "$name ${(value * 100).roundToInt()}%"; progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f); setProgress { v -> send(v.coerceIn(0f, 1f), true); true } }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { more() }) { send((it.x / size.width).coerceIn(0f, 1f), true); SoundEngine.play(Fx.SLIDE) } }
        .pointerInput(Unit) { detectHorizontalDragGestures({ at = now }, { send(at, true); SoundEngine.play(Fx.SLIDE) }, { send(at, true) }) { c, d -> c.consume(); at = (at + d / size.width).coerceIn(0f, 1f); send(at, false) } }
        .drawBehind { val far = size.width * shown; if (far > 1f) drawRoundRect(if (soft) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFFB2B2B6), Color(0xFFF4F4F6)), endX = maxOf(far, 1f)) else SolidColor(Color(0xFFF4F4F6)), size = Size(far, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }, Alignment.CenterStart) { GlassIcon(icon, 22.dp, if (shown > .13f) (if (warm && shown > .6f) Color(0xFFE0702A) else QUICK_INK) else Color.White, Modifier.padding(start = 14.dp)) } }
@Composable
private fun SmallRound(icon: String, name: String, on: Boolean, press: () -> Unit) = Box(Modifier.size(46.dp).clip(CircleShape).background(if (on) QUICK_ON else Color(0x38000000)).clickable(onClick = press).semantics { contentDescription = name; selected = on; role = Role.Button }, Alignment.Center) { LineIcon(icon, if (on) QUICK_INK else Color.White, 21.dp) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OneQuick(ctl: Sheet, modifier: Modifier, layout: CcLayout, d: QuickDeeds, edit: Boolean, setEdit: (Boolean) -> Unit, power: Battery, wifi: Pair<Boolean, String>, blue: Pair<Boolean, String>, bright: Float, auto: Boolean, volume: Float, song: @Composable () -> Unit) {
    val scroll = rememberScrollState(); val density = LocalDensity.current.density; val nest = remember(density) { SheetScroll(ctl, density) }; val quiet = remember { MutableInteractionSource() }
    var whole by remember { mutableStateOf(false) }; val begin = remember { android.os.SystemClock.uptimeMillis() }; val goal = ctl.goal; LaunchedEffect(goal) { if (goal == 1) whole = false else if (goal == 2 && android.os.SystemClock.uptimeMillis() - begin > 900) whole = true }; val all = whole || edit; val own = layout.visible.filter { it != "wifi" && it != "bluetooth" }; val shown = if (all) own else own.take(8)
    var held by remember { mutableStateOf<String?>(null) }; var by by remember { mutableStateOf(Offset.Zero) }; val c = LocalContext.current; var air by remember { mutableStateOf(false) }; var modes by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalPanelCards provides true) { Column(modifier.graphicsLayer { alpha = (ctl.open * 2.4f).coerceAtMost(1f); val z = .9f + .1f * ctl.open.coerceAtMost(1f); scaleX = z; scaleY = z; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.9f, 0f) }.clickable(quiet, null) {}.pullsSheet(ctl).nestedScroll(nest).verticalScroll(scroll, flingBehavior = rememberGlide()).padding(horizontal = 6.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
            SheetText(listOfNotNull(power.percent?.let { "$it%" }, if (power.charging == true) say("Charging", "Mengecas") else null).joinToString(" · "), 14f, Modifier.weight(1f), weight = FontWeight.SemiBold)
            @Composable fun top(icon: String, name: String, press: () -> Unit) = Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = press).semantics { contentDescription = name }, Alignment.Center) { if (icon == "edit") GlassIcon(icon, 19.dp) else LineIcon(icon, Color.White, 20.dp) }
            if (edit) SheetPill(say("Done", "Siap")) { setEdit(false) } else { top("edit", say("Change the buttons", "Ubah butang")) { setEdit(true) }; top("pw", say("Power menu", "Menu kuasa"), d.power); top("settings", tr("Settings"), d.settings) } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { WideKey("wifi", "Wi-Fi", wifi.second, wifi.first, Modifier.weight(1f).then(d.mark("wifi")), { d.press("wifi") }, d.net); WideKey("bluetooth", "Bluetooth", blue.second, blue.first, Modifier.weight(1f).then(d.mark("bluetooth")), { d.press("bluetooth") }, d.blue) }
        BoxWithConstraints(Modifier.fillMaxWidth().glassPane(28.dp).padding(top = 14.dp)) { val col = 4; val cell = maxWidth / col; val rowHigh = if (all) 88.dp else 66.dp; val cw = with(LocalDensity.current) { cell.toPx() }; val ch = with(LocalDensity.current) { rowHigh.toPx() }
            Column(Modifier.animateContentSize(spring(.9f, 420f)), horizontalAlignment = Alignment.CenterHorizontally) { shown.chunked(col).forEach { line -> Row(Modifier.fillMaxWidth()) { line.forEach { id -> key(id) { val k = d.tool(id); val on = k.on != null; val here = held == id
                Column(Modifier.width(cell).height(rowHigh).zIndex(if (here) 1f else 0f).graphicsLayer { if (here) { translationX = by.x; translationY = by.y; scaleX = 1.1f; scaleY = 1.1f } }.then(d.mark(id))
                    .then(if (edit) Modifier.pointerInput(id, own) { detectDragGesturesAfterLongPress({ held = id; by = Offset.Zero; SoundEngine.play(Fx.SELECT) }, { val from = own.indexOf(id); val to = (from + (by.x / cw).roundToInt() + (by.y / ch).roundToInt() * col).coerceIn(0, own.lastIndex); if (to != from) { d.save(layout.move(id, to, own)); SoundEngine.play(Fx.PLACE) }; held = null; by = Offset.Zero }, { held = null; by = Offset.Zero }) { p, m -> p.consume(); by += m } } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box { Box(Modifier.size(54.dp).clip(CircleShape).background(if (on) QUICK_ON else Color(0x38000000)).combinedClickable(onLongClick = if (edit) null else ({ d.long(id) })) { if (!edit) d.press(id) else if (own.size > 4) d.save(layout.toggle(id)) else android.widget.Toast.makeText(c, say("At least four buttons stay", "Sekurang-kurangnya empat butang kekal"), android.widget.Toast.LENGTH_SHORT).show() }.semantics { contentDescription = k.name + ", " + k.state; selected = on; role = Role.Button }, Alignment.Center) { GlassIcon(k.icon, 24.dp, if (on) QUICK_INK else Color.White.copy(alpha = if (k.able) 1f else .4f)) }
                        if (edit) Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(Color.White), Alignment.Center) { Box(Modifier.size(9.dp, 2.dp).background(Color(0xFF17171A))) } }
                    if (all) SheetText(k.name, 11.5f, Modifier.padding(top = 4.dp, start = 3.dp, end = 3.dp), align = TextAlign.Center) } } } } }
                Box(Modifier.fillMaxWidth().height(22.dp).clickable(remember { MutableInteractionSource() }, null) { whole = !whole }.semantics { contentDescription = if (all) say("Show fewer buttons", "Tunjuk kurang butang") else say("Show all buttons", "Tunjuk semua butang") }, Alignment.Center) { Box(Modifier.size(34.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = .4f))) } } }
        if (edit) { val rest = layout.order.filter { it in layout.hidden && it != "wifi" && it != "bluetooth" }
            Row(Modifier.fillMaxWidth().glassPane(28.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (rest.isEmpty()) SheetText(say("Every button is shown", "Semua butang sudah dipapar"), 14f, color = SHEET_SOFT)
                rest.forEach { id -> val k = d.tool(id); Column(Modifier.width(72.dp).clickable { d.save(layout.toggle(id).let { n -> n.move(id, n.visible.size) }) }.semantics(mergeDescendants = true) { contentDescription = say("Add ", "Tambah ") + k.name }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Box(Modifier.size(50.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f)), Alignment.Center) { GlassIcon(k.icon, 22.dp) }; SheetText(k.name, 11.5f, align = TextAlign.Center) } } }
            SheetText(say("Press to take away or add. Hold and drag to move.", "Tekan untuk buang atau tambah. Tekan lama dan heret untuk alih."), 12.5f, Modifier.padding(horizontal = 8.dp), SHEET_SOFT, FontWeight.Normal, 2) }
        Column(Modifier.fillMaxWidth().glassPane(28.dp).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { WideBar("sun", false, true, say("Brightness", "Kecerahan"), bright, Modifier.weight(1f).then(d.mark("br")), { d.long("br") }, d.light); SmallRound("auto", say("Automatic brightness", "Kecerahan automatik"), auto, d.auto); val dark = d.tool("dark"); SmallRound("focus", dark.name, dark.on != null) { d.press("dark") } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { WideBar(if (volume <= 0f) "mute" else "music", true, false, say("Volume", "Kelantangan"), volume, Modifier.weight(1f).then(d.mark("snd")), { d.long("snd") }, d.loud); SmallRound("volume", say("All volumes", "Semua kelantangan"), volume > 0f, d.allLoud) } }
        song()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { LinkKey("nearby", say("Nearby devices", "Peranti berdekatan"), "", Modifier.weight(1f), d.hub); LinkKey("hub", say("Device control", "Kawalan peranti"), say("Aircond", "Aircond"), Modifier.weight(1f)) { air = !air } }
        if (air || all) Box(Modifier.fillMaxWidth().height(74.dp)) { AirTile(Modifier) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { WideKey("cast", say("Cast", "Papar ke TV"), say("Mirror the screen", "Cermin skrin"), false, Modifier.weight(1f), d.cast, d.cast); WideKey("focus", say("Modes", "Mod"), "", false, Modifier.weight(1f), { modes = !modes }) { modes = !modes } }
        if (modes || all) Box(Modifier.fillMaxWidth().glassPane(28.dp).padding(horizontal = 8.dp, vertical = 6.dp).height(84.dp)) { MoodRow(Modifier, d.after) }
    } } }

/** Without a round ground: it leads to something instead of switching it. */
@Composable
private fun LinkKey(icon: String, name: String, note: String, modifier: Modifier, press: () -> Unit) = Row(modifier.height(74.dp).glassPane(37.dp).clickable(onClick = press).semantics(mergeDescendants = true) { contentDescription = name }.padding(start = 20.dp, end = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { LineIcon(icon, Color.White, 27.dp); Column { Text(name, color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); if (note.isNotEmpty()) SheetText(note, 12.5f, color = SHEET_SOFT, weight = FontWeight.Normal) } }
/** Nothing is playing: a line that opens the music app and the choice of the output. */
@Composable
internal fun OneSilent(music: () -> Unit, output: () -> Unit) = Row(Modifier.fillMaxWidth().height(74.dp).glassPane(37.dp).clickable(onClick = music).padding(start = 24.dp, end = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon("music", Color.White, 19.dp); SheetText(say("Play music", "Main muzik"), 15.5f, weight = FontWeight.SemiBold) }
    Box(Modifier.height(46.dp).clip(CircleShape).background(Color(0x47000000)).clickable(onClick = output).padding(horizontal = 18.dp), Alignment.Center) { SheetText(say("Media output", "Output media"), 14.5f) } }

/** The five sounds Android lets an app change, side by side. */
@Composable
internal fun OneVolume(modifier: Modifier, output: String, tick: () -> Unit, settings: () -> Unit, close: () -> Unit) { val c = LocalContext.current; val audio = remember { c.getSystemService(android.media.AudioManager::class.java) }; var turn by remember { mutableIntStateOf(0) }; turn
    val quiet = remember { MutableInteractionSource() }; val light = MaterialTheme.colorScheme.background.luminance() > .5f; val ink = if (light) QUICK_INK else Color.White
    BackHandler { close() }
    Column(modifier.width(316.dp).crystal(30.dp, if (light) Tone.LIGHT else Tone.DARK).clickable(quiet, null) {}.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { @Composable fun side(i: String, n: String, act: () -> Unit) = Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = act).semantics { contentDescription = n }, Alignment.Center) { LineIcon(i, ink, 19.dp) }
            side("close", tr("Close"), close); Text(output, Modifier.weight(1f), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2); side("settings", tr("Settings"), settings) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(Triple(android.media.AudioManager.STREAM_SYSTEM, "sliders", say("System", "Sistem")), Triple(android.media.AudioManager.STREAM_NOTIFICATION, "bell", say("Notifications", "Notifikasi")), Triple(android.media.AudioManager.STREAM_ALARM, "timer", say("Alarm", "Penggera")), Triple(android.media.AudioManager.STREAM_MUSIC, "music", "Media"), Triple(android.media.AudioManager.STREAM_RING, "volume", say("Ringtone", "Nada dering"))).forEach { (stream, icon, name) ->
            val top = remember(stream) { audio.getStreamMaxVolume(stream).coerceAtLeast(1) }; var hand by remember(stream) { mutableStateOf<Float?>(null) }; val real = remember(turn, stream) { audio.getStreamVolume(stream) / top.toFloat() }; val v = hand ?: real; val now by rememberUpdatedState(v)
            fun set(x: Float) { if (!audio.isVolumeFixed) runCatching { audio.setStreamVolume(stream, (x * top).roundToInt(), 0) } }
            Box(Modifier.size(44.dp, 206.dp).clip(RoundedCornerShape(22.dp)).background(if (light) Color(0x40604A70) else Color(0x33FFFFFF)).semantics { contentDescription = "$name ${(v * 100).roundToInt()}%"; progressBarRangeInfo = ProgressBarRangeInfo(v.coerceIn(0f, 1f), 0f..1f); setProgress { x -> set(x); turn++; tick(); true } }
                .pointerInput(stream) { var at = 0f; detectVerticalDragGestures({ at = now }, { hand = null; turn++; tick(); SoundEngine.play(Fx.SLIDE) }, { hand = null; turn++ }) { p, d -> p.consume(); at = (at - d / size.height).coerceIn(0f, 1f); hand = at; set(at) } }
                .drawBehind { val h = size.height * v; if (h > 1f) drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White, Color(0xFFE9E3EE)), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(size.width / 2)) }, Alignment.BottomCenter) { LineIcon(icon, if (v > .12f) QUICK_INK else ink, 19.dp, Modifier.padding(bottom = 13.dp)) } } } } }

// ---- Home ----

/** Weather, date and time on a card in the colour of the sky. Without a city it shows the day in its place. */
@Composable
fun OneHero(press: () -> Unit, modifier: Modifier, phone: Boolean) { val n = rememberTime(); val w = currentWeather; val place = if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH; @Composable fun fix(v: Float) = with(LocalDensity.current) { v.dp.toSp() }
    val night = w?.day == false || w == null && n.hour !in 7..18; val sky = when { night -> listOf(Color(0xFF263A78), Color(0xFF46589C)); w?.rain == true -> listOf(Color(0xFF54677F), Color(0xFF8095AB)); w != null && w.code > 1 -> listOf(Color(0xFF5A84BC), Color(0xFF8FB0D4)); else -> listOf(Color(0xFF4A7BD6), Color(0xFF6FA3DE)) }
    @Composable fun word(t: String, s: Float, k: FontWeight = FontWeight.Medium, o: Float = 1f) = Text(t, color = Color.White.copy(alpha = o), fontSize = fix(s), lineHeight = fix(s * 1.12f), fontWeight = k, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(sky)).clickable(onClickLabel = tr("Notifications"), onClick = press).padding(horizontal = if (phone) 20.dp else 26.dp, vertical = if (phone) 15.dp else 20.dp)) {
        Column(Modifier.align(Alignment.TopStart)) { if (w != null) { word("${w.temperature.roundToInt()}°", if (phone) 34f else 40f); word(w.place, 14f, FontWeight.Normal, .88f) } else { word("${n.dayOfMonth}", if (phone) 34f else 40f); word(n.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", place)), 14f, FontWeight.Normal, .88f) } }
        val s = if (phone) 46.dp else 60.dp; if (w != null && (w.rain || w.code > 1)) LineIcon(if (w.rain) "rain" else "cloud", Color.White, s, Modifier.align(Alignment.TopEnd)) else Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(s).clip(CircleShape).background(if (night) Color(0xFFE9EDFA) else Color(0xFFF7CF66)))
        Column(Modifier.align(Alignment.BottomEnd), horizontalAlignment = Alignment.End) { word(n.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMMM", place)), 14f); val kit = LocalKit.current; val z = fix((if (phone) 38f else 46f) * minOf(kit.clockSize, 110) / 100f); Text(String.format("%02d:%02d", n.hour, n.minute), color = Color.White, fontSize = z, lineHeight = z * 1.12f, fontFamily = rememberFont("Inter", kit.weight(Skin.ONEUI)), maxLines = 1) } } }

/** This month. Today stands on a dark point, Sundays are red. */
@Composable
fun OneMonth(modifier: Modifier) { val n = rememberTime().toLocalDate(); val light = MaterialTheme.colorScheme.background.luminance() > .5f; val ink = if (light) QUICK_INK else Color(0xFFF4F4F6); val red = if (light) Color(0xFFD6423B) else Color(0xFFFF7A70); val place = if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH; @Composable fun fix(v: Float) = with(LocalDensity.current) { v.dp.toSp() }
    val c = LocalContext.current; val first = n.withDayOfMonth(1); val lead = first.dayOfWeek.value - 1; val rows = (lead + n.lengthOfMonth() + 6) / 7
    Column(modifier.clip(RoundedCornerShape(28.dp)).background(if (light) Color(0xE8FCF7FA) else Color(0xD9232327)).clickable(onClickLabel = say("Open the calendar", "Buka kalendar")) { runCatching { c.startActivity(android.content.Intent.makeMainSelectorActivity(android.content.Intent.ACTION_MAIN, android.content.Intent.CATEGORY_APP_CALENDAR).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }.semantics(mergeDescendants = true) { contentDescription = n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", place)) }.padding(horizontal = 13.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n.format(java.time.format.DateTimeFormatter.ofPattern("MMM", place)).uppercase(place), color = ink, fontSize = fix(12.5f), lineHeight = fix(16f), fontWeight = FontWeight.Bold)
        Column(Modifier.fillMaxWidth().weight(1f)) { line9(Modifier.weight(1f)) { (if (malay) "ISRKJSA" else "MTWTFSS").forEachIndexed { i, d -> Text("$d", Modifier.weight(1f), color = if (i == 6) red else ink, fontSize = fix(10.5f), lineHeight = fix(12f), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) } }
            repeat(rows) { r -> line9(Modifier.weight(1f)) { repeat(7) { x -> val d = r * 7 + x - lead + 1; Box(Modifier.weight(1f), Alignment.Center) { if (d in 1..n.lengthOfMonth()) { if (d == n.dayOfMonth) Box(Modifier.size(20.dp).clip(CircleShape).background(ink)); Text("$d", color = if (d == n.dayOfMonth) (if (light) Color.White else Color(0xFF17171A)) else if (x == 6) red else ink, fontSize = fix(11f), lineHeight = fix(13f), fontWeight = FontWeight.Medium) } } } } } } } }
@Composable
private fun line9(m: Modifier, cells: @Composable RowScope.() -> Unit) = Row(m.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = cells)
/** The line to search with on the first page. */
@Composable
fun OneSearch(press: () -> Unit, modifier: Modifier) { val light = MaterialTheme.colorScheme.background.luminance() > .5f; val ink = if (light) Color(0xFF55555C) else Color(0xFFC9C9CF)
    Row(modifier.height(48.dp).clip(CircleShape).background(if (light) Color(0xE8FCF7FA) else Color(0xD9232327)).clickable(onClick = press).semantics(mergeDescendants = true) { contentDescription = tr("Search apps") }.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { LineIcon("search", ink, 20.dp); Text(say("Search apps", "Cari app"), color = ink, fontSize = 15.sp) } }

/** The clock with the date and, where a city is set, the weather. */
@Composable
fun OneClock(press: () -> Unit, phone: Boolean) { val n = rememberTime(); val w = currentWeather; val light = MaterialTheme.colorScheme.background.luminance() > .5f; val ink = if (light) Color(0xFF17171A) else Color(0xFFFAFAFA); val place = if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH
    @Composable fun fix(v: Float) = with(LocalDensity.current) { v.dp.toSp() }
    // Its height is fixed, because the page counts with it
    Row(Modifier.fillMaxWidth().height(if (phone) 106.dp else 128.dp).clip(RoundedCornerShape(28.dp)).background(if (light) Color(0xE6FFFFFF) else Color(0xD9232326)).clickable(onClickLabel = tr("Notifications"), onClick = press).padding(horizontal = if (phone) 20.dp else 24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column { Text(String.format("%02d:%02d", n.hour, n.minute), color = ink, fontSize = fix(if (phone) 50f else 62f), lineHeight = fix(if (phone) 54f else 66f), fontWeight = FontWeight.Light, letterSpacing = (-2).sp, maxLines = 1, softWrap = false); Text(n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", place)), color = ink.copy(alpha = .8f), fontSize = fix(14.5f), fontWeight = FontWeight.Medium, maxLines = 1) }
        if (w != null) Column(horizontalAlignment = Alignment.CenterHorizontally) { val tone = if (light) Color(0xFF387AFF) else One.on; if (!w.rain && w.day && w.code <= 1) GlassIcon("sun", 36.dp, tone) else LineIcon(if (w.rain) "rain" else if (!w.day) "focus" else "cloud", tone, 36.dp); Text("${w.temperature.roundToInt()}°", color = ink, fontSize = fix(24f)); Text(w.place, Modifier.widthIn(max = 110.dp), color = ink.copy(alpha = .65f), fontSize = fix(12f), maxLines = 1, overflow = TextOverflow.Ellipsis) } } }

/** All apps from A to Z in one page that runs downwards: the search below, where the thumb is, and the letters at the side. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OneDrawer(apps: List<App>, style: Int, phone: Boolean, ink: Color, menu: (App) -> List<Deed>, open: (App) -> Unit, close: () -> Unit) { var typed by remember { mutableStateOf("") }; var held by remember { mutableStateOf<String?>(null) }; val focus = LocalFocusManager.current; val scope = rememberCoroutineScope(); val at = rememberLazyGridState(); val soft = LocalBehind.current; val ground = MaterialTheme.colorScheme.background; val quiet = remember { MutableInteractionSource() }; val barTop = LocalTop.current
    val list = remember(apps, typed) { if (typed.isBlank()) apps.sortedBy { it.name.lowercase() } else findApps(apps, typed) }; val letters = remember(list) { drawerLetters(list.map { it.name }) }
    BackHandler { if (typed.isNotEmpty()) { typed = ""; focus.clearFocus() } else close() }
    val far = with(LocalDensity.current) { 90.dp.toPx() }; val shut by rememberUpdatedState(close)
    val nest = remember { object : NestedScrollConnection { var sum = 0f
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (source != NestedScrollSource.UserInput) return Offset.Zero; if (available.y > 0f) { sum += available.y; if (sum > far) { sum = -1e6f; shut() } } else if (consumed.y != 0f) sum = 0f; return Offset.Zero }
        override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity { sum = 0f; return androidx.compose.ui.unit.Velocity.Zero } } }
    val screen = LocalView.current.rootView; var from by remember { mutableStateOf(Offset.Zero) }
    // The ground also covers the strip of the bar above and beside the camera
    Box(Modifier.fillMaxSize().onGloballyPositioned { if (from == Offset.Zero) from = it.localToRoot(Offset.Zero).let { p -> Offset(maxOf(0f, p.x), 0f) } }) { Canvas(Modifier.fillMaxSize()) { val top = barTop.toPx(); val w = screen.width.toFloat(); val h = screen.height.toFloat(); drawContext.canvas.save(); drawContext.transform.translate(-from.x, -top); drawContext.transform.clipRect(0f, 0f, w, h); if (soft != null) { drawImage(soft, dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt())); drawRect(ground.copy(alpha = .34f), size = Size(w, h)) } else drawRect(ground.copy(alpha = .9f), size = Size(w, h)); drawContext.canvas.restore() }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(quiet, null) { focus.clearFocus() }.nestedScroll(nest)) {
        val s = if (phone) 58.dp else 68.dp; val side = if (phone) 14.dp else 52.dp
        LazyVerticalGrid(GridCells.Adaptive(s + if (phone) 24.dp else 52.dp), Modifier.fillMaxSize().padding(start = side, end = side + 16.dp), at, contentPadding = PaddingValues(top = 20.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(if (phone) 20.dp else 28.dp), flingBehavior = rememberGlide()) { items(list, key = { it.pkg }) { a ->
            Box(contentAlignment = Alignment.TopCenter) { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).combinedClickable(onLongClick = { held = a.pkg }) { open(a) }.padding(vertical = 4.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) { NormalIcon(a, s, style); Text(a.name, Modifier.padding(horizontal = 4.dp), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
                if (held == a.pkg) OriginMenu(true, a, { held = null }, menu(a)) } } }
        if (list.isEmpty()) Say(tr("No matches."), 17, ink, Modifier.align(Alignment.Center))
        if (letters.size > 4 && typed.isBlank() && maxHeight > 420.dp) { fun jump(y: Float, high: Int) { val i = (y / high * letters.size).toInt().coerceIn(0, letters.lastIndex); scope.launch { at.scrollToItem(letters[i].second) } }
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp, bottom = 90.dp).width(26.dp).pointerInput(letters) { detectTapGestures { jump(it.y, size.height) } }.pointerInput(letters) { detectVerticalDragGestures { p, _ -> p.consume(); jump(p.position.y, size.height) } }.semantics { contentDescription = say("Letters", "Huruf") }, horizontalAlignment = Alignment.CenterHorizontally) { letters.forEach { Text(it.first.toString(), Modifier.padding(vertical = 1.5.dp), color = ink.copy(alpha = .75f), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold) } } }
        Row(Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = 26.dp, start = 20.dp, end = 20.dp).widthIn(max = 560.dp).fillMaxWidth().height(54.dp).crystal(27.dp).padding(start = 20.dp, end = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { LineIcon("search", ink, 20.dp)
            Box(Modifier.weight(1f)) { if (typed.isEmpty()) Say(say("Search", "Cari"), 16, ink.copy(alpha = .7f), weight = FontWeight.Normal); BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().semantics { contentDescription = tr("Search apps") }, textStyle = TextStyle(ink, 16.sp), singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { list.firstOrNull()?.takeIf { typed.isNotBlank() }?.let(open) }) }
            if (typed.isNotEmpty()) Box(Modifier.size(40.dp).clip(CircleShape).clickable { typed = "" }.semantics { contentDescription = say("Clear search", "Kosongkan carian") }, Alignment.Center) { LineIcon("close", ink, 16.dp) } }
    } } }
