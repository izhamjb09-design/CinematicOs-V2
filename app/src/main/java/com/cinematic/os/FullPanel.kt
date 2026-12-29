package com.cinematic.os

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.datastore.preferences.core.edit
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/* The Control Center as a page of its own: music and the aircond on the left, connections, brightness and volume in the middle, the round keys on the right. */

private val EARTH = Color(0xFF3D3633)
private val HAZE = Color.White.copy(alpha = .8f)

@Composable
private fun Line(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Color.White, weight: FontWeight = FontWeight.Medium, align: TextAlign? = null, lines: Int = 1) = Text(text, modifier, color, with(LocalDensity.current) { size.dp.toSp() }, fontWeight = weight, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = with(LocalDensity.current) { (size * 1.28f).dp.toSp() })

/** A bar that fills with white from the left, its name inside. The finger may start anywhere on it; holding opens more. */
@Composable
fun FillBar(icon: String, name: String, value: Float, modifier: Modifier, hold: () -> Unit, change: (Float, Boolean) -> Unit) {
    val send by rememberUpdatedState(change); val more by rememberUpdatedState(hold); val now by rememberUpdatedState(value); var at by remember { mutableFloatStateOf(0f) }; var held by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(value.coerceIn(0f, 1f), spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh), label = "fill"); val grip by animateFloatAsState(if (held) 1.35f else 1f, spring(.5f, 500f), label = "grip")
    @Composable fun words(ink: Color) = Row(Modifier.fillMaxSize().padding(horizontal = 26.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { GlassIcon(icon, 26.dp, ink); Line(name, 17, Modifier.weight(1f), ink, FontWeight.SemiBold); Line("${(value * 100).roundToInt()}%", 17, color = ink, weight = FontWeight.SemiBold) }
    Box(modifier.glassPane(32.dp).semantics(mergeDescendants = true) { contentDescription = "$name ${(value * 100).roundToInt()}%"; progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f); setProgress { v -> send(v.coerceIn(0f, 1f), true); true } }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { more() }) { send((it.x / size.width).coerceIn(0f, 1f), true) } }
        .pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { held = true; at = now }, onDragEnd = { held = false; send(at, true) }, onDragCancel = { held = false; send(at, true) }) { c, d -> c.consume(); at = (at + d / size.width).coerceIn(0f, 1f); send(at, false) } }) {
        words(Color.White)
        // The same words once more in dark, seen only where the white reaches
        Box(Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent { val e = 7.dp.toPx(); val w = (size.width - 2 * e) * shown; if (w > 2f) { val r = CornerRadius(minOf(25.dp.toPx(), w / 2)); drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFE9E5E2))), Offset(e, e), Size(w, size.height - 2 * e), r)
            clipRect(right = e + w) { this@drawWithContent.drawContent() }
            if (w > 30.dp.toPx()) { val h = 26.dp.toPx() * grip; drawRoundRect(EARTH.copy(alpha = .38f), Offset(e + w - 13.dp.toPx(), (size.height - h) / 2), Size(4.dp.toPx(), h), CornerRadius(2.dp.toPx())) } } }) { words(EARTH) }
    }
}

/** Which small window is open, and the key it belongs to. */
class Minis { var open by mutableStateOf<String?>(null); val places = HashMap<String, Rect>(); fun mark(id: String) = Modifier.onGloballyPositioned { places[id] = it.boundsInRoot() } }

@Composable
fun MiniSwitch(on: Boolean, name: String, flip: () -> Unit) { val k by animateFloatAsState(if (on) 1f else 0f, spring(.62f, 420f), label = "switch"); val ink = Color.White
    Box(Modifier.size(58.dp, 46.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { flip() }.semantics { contentDescription = name; toggleableState = androidx.compose.ui.state.ToggleableState(on) }, Alignment.Center) {
        Canvas(Modifier.size(52.dp, 30.dp)) { val part = k.coerceIn(0f, 1f); drawRoundRect(lerp(ink.copy(alpha = .26f), Color(0xFF3F86F0), part), cornerRadius = CornerRadius(size.height)); val far = 1f - 2 * kotlin.math.abs(part - .5f); val d = size.height - 7.dp.toPx(); val w = d * (1f + .42f * far); val m = 3.5.dp.toPx(); drawRoundRect(Color.White, Offset(m + (size.width - 2 * m - w) * part, m + d * .06f * far), Size(w, d * (1f - .12f * far)), CornerRadius(d)) } } }
/** Choices in one row; the mark glides to the chosen one. */
@Composable
fun GlideChoice(names: List<String>, chosen: Int, modifier: Modifier = Modifier, ink: Color = Color.White, mark: Color = Color.White, on: Color = EARTH, pick: (Int) -> Unit) {
    val at by animateFloatAsState(chosen.coerceAtLeast(0).toFloat(), spring(.74f, 380f), label = "glide")
    Row(modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(ink.copy(alpha = .11f)).drawBehind { if (chosen >= 0) { val m = 4.dp.toPx(); val w = (size.width - 2 * m) / names.size; val off = kotlin.math.abs(at - chosen).coerceAtMost(1f); val more = w * .16f * off * (1f - off) * 4f; drawRoundRect(mark, Offset(m + w * at - more / 2, m + more * .1f), Size(w + more, size.height - 2 * m - more * .2f), CornerRadius(size.height)) } }) {
        names.forEachIndexed { i, n -> Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(25.dp)).clickable { pick(i) }.semantics { selected = i == chosen }, Alignment.Center) { Line(n, 15, color = if (i == chosen) on else ink, weight = FontWeight.SemiBold) } } } }
@Composable
private fun MiniSlider(icon: String, name: String, value: Float, able: Boolean = true, change: (Float) -> Unit) { val send by rememberUpdatedState(change); var held by remember { mutableStateOf<Float?>(null) }; val v = held ?: value
    Row(Modifier.fillMaxWidth().height(52.dp).graphicsLayer { alpha = if (able) 1f else .5f }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { GlassIcon(icon, 21.dp); Line(name, 15, Modifier.width(76.dp))
        Box(Modifier.weight(1f).height(46.dp).semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(v.coerceIn(0f, 1f), 0f..1f); setProgress { send(it); true } }.pointerInput(able) { if (able) detectTapGestures { send((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(able) { if (able) detectHorizontalDragGestures(onDragEnd = { held = null }, onDragCancel = { held = null }) { c, _ -> c.consume(); held = (c.position.x / size.width).coerceIn(0f, 1f).also(send) } }.drawBehind { val h = 8.dp.toPx(); val y = (size.height - h) / 2; drawRoundRect(Color.White.copy(alpha = .22f), Offset(0f, y), Size(size.width, h), CornerRadius(h)); drawRoundRect(Color.White, Offset(0f, y), Size(size.width * v.coerceIn(0f, 1f), h), CornerRadius(h)); drawCircle(Color.White, 11.dp.toPx(), Offset((size.width * v).coerceIn(11.dp.toPx(), size.width - 11.dp.toPx()), size.height / 2)) }) } }
@Composable
private fun MiniLine(name: String, note: String, lit: Boolean = false, end: (@Composable () -> Unit)? = null, press: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).then(if (press != null) Modifier.clickable(onClick = press) else Modifier), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Line(name, 17, weight = FontWeight.SemiBold, color = if (lit) Color(0xFFF1D9C6) else Color.White); if (note.isNotEmpty()) Line(note, 14, color = HAZE, weight = FontWeight.Normal, lines = 3) }; end?.invoke() }

/** The small window itself. It opens out of the key it belongs to and shows only what this app can really change; the rest is one press further. */
@Composable
fun BoxScope.MiniWindow(minis: Minis, root: Rect, tick: Int, go: (String) -> Unit, blue: () -> Unit, bright: Float, light: (Float, Boolean) -> Unit, state: (String) -> String, changed: () -> Unit) {
    val id = minis.open; var last by remember { mutableStateOf("snd") }; if (id != null) last = id; val k by animateFloatAsState(if (id != null) 1f else 0f, if (id != null) spring(.8f, 300f) else tween(170), label = "mini"); if (k <= .01f && id == null) return
    val c = LocalContext.current; val audio = remember { c.getSystemService(AudioManager::class.java) }; val alerts = remember { c.getSystemService(NotificationManager::class.java) }; val d = LocalDensity.current; val scope = rememberCoroutineScope(); val write = Settings.System.canWrite(c); val resolver = c.contentResolver; tick
    Box(Modifier.matchParentSize().drawBehind { val m = 400.dp.toPx(); drawRect(Color.Black.copy(alpha = .35f * k.coerceIn(0f, 1f)), Offset(-m, -m), Size(size.width + 2 * m, size.height + 2 * m)) }.clickable(remember { MutableInteractionSource() }, null) { minis.open = null })
    val from = minis.places[last] ?: Rect(root.center, 1f); var high by remember(last) { mutableIntStateOf(0) }; val wide = with(d) { 364.dp.toPx() }; val gap = with(d) { 10.dp.toPx() }; val below = from.bottom + gap + high < root.bottom
    val x = (from.center.x - wide / 2 - root.left).coerceIn(0f, (root.width - wide).coerceAtLeast(0f)); val y = if (below) from.bottom + gap - root.top else (from.top - gap - high - root.top).coerceIn(0f, (root.height - high).coerceAtLeast(0f))
    Column(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(364.dp).onGloballyPositioned { high = it.size.height }.graphicsLayer { val o = k.coerceIn(0f, 1.1f); alpha = if (high == 0) 0f else k.coerceIn(0f, 1f); transformOrigin = TransformOrigin(((from.center.x - root.left - x) / wide).coerceIn(0f, 1f), if (below) 0f else 1f); rotationX = (1f - o) * if (below) -46f else 46f; val s = .82f + .18f * o; scaleX = s; scaleY = s; cameraDistance = 14 * density }
        .glassPane(30.dp).background(Color(0xA61B1E2A)).clickable(remember { MutableInteractionSource() }, null) {}.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 8.dp)) {
        @Composable fun head(title: String, on: Boolean? = null, flip: () -> Unit = {}) = Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) { Line(title, 20, Modifier.weight(1f), weight = FontWeight.SemiBold); if (on != null) MiniSwitch(on, title, flip) }
        var more = ""
        when (last) {
            "snd" -> { more = Settings.ACTION_SOUND_SETTINGS; head(say("Sound", "Bunyi")); val zen = alerts.isNotificationPolicyAccessGranted
                GlideChoice(listOf(say("Ring", "Bunyi"), say("Vibrate", "Getar"), say("Silent", "Senyap")), when (audio.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> 0; AudioManager.RINGER_MODE_VIBRATE -> 1; else -> 2 }, Modifier.padding(vertical = 6.dp)) { i -> if (!zen) go(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) else { runCatching { audio.ringerMode = listOf(AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT)[i] }; changed() } }
                listOf(Triple(AudioManager.STREAM_MUSIC, "volume", "Media"), Triple(AudioManager.STREAM_RING, "bell", say("Ringtone", "Nada dering")), Triple(AudioManager.STREAM_ALARM, "timer", say("Alarm", "Penggera"))).forEach { (s, icon, name) -> val top = audio.getStreamMaxVolume(s).coerceAtLeast(1); MiniSlider(icon, name, audio.getStreamVolume(s) / top.toFloat(), !audio.isVolumeFixed) { v -> runCatching { audio.setStreamVolume(s, (v * top).roundToInt(), 0) }; changed() } } }
            "br" -> { more = Settings.ACTION_DISPLAY_SETTINGS; head(say("Brightness", "Kecerahan")); MiniSlider("sun", say("Level", "Tahap"), bright) { light(it, true) }; val auto = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1
                MiniLine(say("Automatic", "Automatik"), if (write) say("Follows the light in the room", "Ikut cahaya bilik") else say("Needs permission", "Perlu izin"), end = { MiniSwitch(auto, say("Automatic", "Automatik")) { if (write) { runCatching { Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (auto) 0 else 1) }; changed() } else go(Settings.ACTION_MANAGE_WRITE_SETTINGS) } }) }
            "dark" -> { more = "theme"; head(say("Dark mode", "Mod gelap")); val lightNow = tintOf(Tone.FOLLOW).light; val now = LocalLook.current.shade.let { if (it == Shade.THEME || it == Shade.SYSTEM) (if (lightNow) Shade.LIGHT else Shade.DARK) else it }; val all = listOf(Shade.LIGHT, Shade.DARK, Shade.TIME)
                GlideChoice(listOf(say("Light", "Cerah"), say("Dark", "Gelap"), say("By the clock", "Ikut jam")), all.indexOf(now), Modifier.padding(vertical = 6.dp)) { i -> scope.launch { c.applicationContext.store.edit { it[GLASS] = GlassLook.decode(it[GLASS].orEmpty()).toned(all[i]).encode() } } }
                Line(say("By the clock: light from 7:00 to 19:00", "Ikut jam: cerah dari 7:00 hingga 19:00"), 14, Modifier.padding(vertical = 8.dp), HAZE, FontWeight.Normal, lines = 2) }
            "rotate" -> { more = Settings.ACTION_DISPLAY_SETTINGS; val on = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1; head(say("Auto-rotate", "Auto putar"), on) { if (write) { runCatching { Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 0 else 1) }; changed() } else go(Settings.ACTION_MANAGE_WRITE_SETTINGS) }; Line(say("Off keeps the screen the way it is now", "Mati mengekalkan skrin seperti sekarang"), 15, Modifier.padding(vertical = 8.dp), HAZE, FontWeight.Normal, lines = 2) }
            "bluetooth" -> { more = Settings.ACTION_BLUETOOTH_SETTINGS; val on = runCatching { c.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter?.isEnabled }.getOrNull() == true; head("Bluetooth", on, blue)
                val list = if (on) runCatching { bondedDevices(c) }.getOrDefault(emptyList()) else emptyList(); if (!on) MiniLine(say("Bluetooth is off", "Bluetooth dimatikan"), "") else if (list.isEmpty()) MiniLine(say("No paired devices", "Tiada peranti dipasangkan"), say("Pair one in the settings of the tablet", "Pasangkan dalam tetapan tablet"))
                list.take(4).forEach { b -> val live = runCatching { b.javaClass.getMethod("isConnected").invoke(b) as Boolean }.getOrDefault(false); @Suppress("MissingPermission") MiniLine(runCatching { b.name }.getOrNull() ?: b.address, if (live) say("Connected", "Disambung") else say("Paired", "Dipasangkan"), live) { go(Settings.ACTION_BLUETOOTH_SETTINGS) } } }
            "battery" -> { more = Settings.ACTION_BATTERY_SAVER_SETTINGS; head(say("Battery", "Bateri")); val b = c.getSystemService(android.os.BatteryManager::class.java); val power = c.getSystemService(android.os.PowerManager::class.java)
                MiniLine("${b.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)}%", if (b.isCharging) say("Charging", "Sedang mengecas") else say("On battery", "Guna bateri")); MiniLine(say("Battery saver", "Penjimat bateri"), say("HarmonyOS switches it on its own page", "HarmonyOS menukarnya di halamannya sendiri"), end = { Line(if (power.isPowerSaveMode) say("On", "Hidup") else say("Off", "Mati"), 16, weight = FontWeight.SemiBold) }) { go(Settings.ACTION_BATTERY_SAVER_SETTINGS) } }
            else -> { more = when (last) { "plane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS; "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS; "hotspot" -> "hotspot"; else -> Settings.ACTION_DISPLAY_SETTINGS }; head(state("name:$last")); MiniLine(say("Now", "Sekarang"), state(last)); Line(say("This switch belongs to HarmonyOS. See more opens its own page.", "Suis ini milik HarmonyOS. Lagi membuka halamannya sendiri."), 14, Modifier.padding(vertical = 6.dp), HAZE, FontWeight.Normal, lines = 3) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { listOf(say("See more", "Lagi") to { minis.open = null; go(more) }, "OK" to { minis.open = null }).forEach { (n, press) -> Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).clickable { press() }, Alignment.Center) { Line(n, 16, weight = FontWeight.SemiBold, color = Color.White) } } }
    }
}

/** One press sets the aircond, the light, the sound and the bedroom together. Only what is allowed on this tablet is changed. */
enum class Mood(val icon: String, private val en: String, private val ms: String) { FILM("film", "Movie night", "Malam filem"), SLEEP("moon", "Sleep", "Tidur"), MORNING("sun", "Morning", "Pagi"), AWAY("home", "Going out", "Keluar"); val title get() = say(en, ms) }
object Moods { var now by mutableStateOf<Mood?>(null)
    suspend fun run(c: Context, s: Mood) { now = s; val a = Climate.state
        if (!a.lock) Climate.change(c, when (s) { Mood.FILM -> a.copy(on = true, degrees = 23.coerceIn(a.low, a.high)); Mood.SLEEP -> a.copy(on = true, degrees = 25.coerceIn(a.low, a.high), sleep = true); Mood.MORNING -> a.copy(sleep = false); Mood.AWAY -> a.copy(on = false) })
        val level = when (s) { Mood.FILM -> .28f; Mood.SLEEP -> .06f; Mood.MORNING -> .74f; Mood.AWAY -> null }
        if (level != null && Settings.System.canWrite(c)) runCatching { Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0); Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (level * 255).roundToInt()) }
        if (c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) runCatching { c.getSystemService(AudioManager::class.java).ringerMode = if (s == Mood.MORNING) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_SILENT }
        val room = when (s) { Mood.FILM, Mood.SLEEP -> "r_dim"; Mood.MORNING -> "room"; Mood.AWAY -> null }
        if (room != null) c.applicationContext.store.edit { val l = GlassLook.decode(it[GLASS].orEmpty()); if (isRoom(l.home)) it[GLASS] = l.copy(home = room).encode() } } }
@Composable
fun SceneKeys(modifier: Modifier, tall: Dp, after: () -> Unit) { val c = LocalContext.current; val scope = rememberCoroutineScope()
    Row(modifier, Arrangement.spacedBy(14.dp)) { Mood.entries.forEach { s -> val on = Moods.now == s; val ink = if (on) EARTH else Color.White
        Column(Modifier.weight(1f).height(tall).then(if (on) Modifier.clip(RoundedCornerShape(32.dp)).background(Color.White) else Modifier.glassPane(32.dp)).clickable { scope.launch { Moods.run(c, s); after() } }.semantics(mergeDescendants = true) { selected = on }, Arrangement.spacedBy(9.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { ModIcon(s.icon, 25.dp, ink); Line(s.title, 14, color = ink) } } } }

@Composable
fun ClimateCard(modifier: Modifier) { val c = LocalContext.current; val s = Climate.state
    Row(modifier.glassPane(36.dp).padding(start = 24.dp, end = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { ModIcon("snow", 21.dp, Color.White); Line("Aircond", 17, weight = FontWeight.SemiBold); Line(Climate.note.ifEmpty { if (s.on) modeName(s.mode) + ", " + s.fan.label else say("Off", "Tutup") }, 14, Modifier.weight(1f), HAZE, FontWeight.Normal) }
            Row(Modifier.graphicsLayer { alpha = if (s.on) 1f else .6f }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { @Composable fun step(icon: String, name: String, by: Int) = Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = .15f)).clickable { Climate.step(c, by) }.semantics { contentDescription = name }, Alignment.Center) { ModIcon(icon, 22.dp, Color.White, 2.2f) }
                step("minus", say("Cooler", "Lebih sejuk"), -1); Line("${s.degrees}°", 42, Modifier.width(92.dp), weight = FontWeight.Light, align = TextAlign.Center); step("plus", say("Warmer", "Lebih panas"), 1) } }
        Box(Modifier.size(50.dp).clip(CircleShape).background(if (s.on) CinematicThemeEngine.face else Color.White.copy(alpha = .15f)).clickable { Climate.power(c) }.semantics { contentDescription = if (s.on) say("Turn the aircond off", "Matikan aircond") else say("Turn the aircond on", "Pasang aircond") }, Alignment.Center) { ModIcon("power", 23.dp, if (s.on) (if (CinematicThemeEngine.plain) EARTH else CinematicThemeEngine.faceInk) else Color.White, 2f) } } }

/** A list of names that opens below a pill. Used where there are many choices. */
@Composable
fun GlassMenu(open: Boolean, close: () -> Unit, down: Dp, wide: Dp = 280.dp, end: Boolean = false, dark: Boolean = false, content: @Composable ColumnScope.() -> Unit) { val k = remember { Animatable(0f) }; var here by remember { mutableStateOf(false) }; LaunchedEffect(open) { if (open) { here = true; k.animateTo(1f, spring(.78f, 330f)) } else if (here) { k.animateTo(0f, tween(150)); here = false } }
    if (!here) return; val light = !dark && tintOf(Tone.FOLLOW).light; val y = with(LocalDensity.current) { down.roundToPx() }; val top = with(LocalDensity.current) { (LocalContext.current.resources.displayMetrics.heightPixels * .7f).toDp() }
    Popup(if (end) Alignment.TopEnd else Alignment.TopStart, IntOffset(0, y), close, PopupProperties(focusable = true)) { Pressed {
        Column(Modifier.graphicsLayer { val v = k.value; alpha = v.coerceIn(0f, 1f); rotationX = (1f - v) * -48f; val s = .86f + .14f * v; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(if (end) .8f else .2f, 0f); cameraDistance = 14 * density }.width(wide).heightIn(max = top).clip(RoundedCornerShape(26.dp)).background(CinematicThemeEngine.menu(light)).drawWithContent { drawContent(); clearRim(26.dp.toPx(), light, .8f) }.verticalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(8.dp), content = content) } } }
@Composable
fun MenuLine(name: String, on: Boolean, own: Color, icon: String? = null, press: () -> Unit) { val ink = if (on && !CinematicThemeEngine.plain) Color.White else own; Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).background(if (on) CinematicThemeEngine.chosen(ink) else Color.Transparent).clickable(onClick = press).semantics { selected = on }.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (icon != null) LineIcon(icon, ink, 18.dp); Text(name, Modifier.weight(1f), ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge); if (on) LineIcon("check", ink, 18.dp) } }
/** Many choices in one pill. */
@Composable
fun PillChoice(title: String, names: List<String>, chosen: Int, pick: (Int) -> Unit) { var open by remember { mutableStateOf(false) }; val ink = MaterialTheme.colorScheme.onBackground
    Box { Row(Modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(ink.copy(alpha = .12f)).border(1.dp, ink.copy(alpha = .22f), RoundedCornerShape(23.dp)).clickable { open = true }.semantics(mergeDescendants = true) { contentDescription = title + ", " + names.getOrElse(chosen) { "" }; role = Role.DropdownList }.padding(start = 20.dp, end = 15.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Text(names.getOrElse(chosen) { say("Choose", "Pilih") }, Modifier.widthIn(max = 260.dp), ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge); LineIcon("down", ink.copy(alpha = .8f), 15.dp) }
        GlassMenu(open, { open = false }, 54.dp, end = true) { val t = tintOf(Tone.FOLLOW).ink; names.forEachIndexed { i, n -> MenuLine(n, i == chosen, t) { open = false; pick(i) } } } } }
