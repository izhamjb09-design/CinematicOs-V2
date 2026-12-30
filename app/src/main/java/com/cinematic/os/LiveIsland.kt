package com.cinematic.os

import android.app.Notification
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Something that goes on now. [id] changes when it is a new event of the same kind, so one that was swiped away stays away. */
private class Live(val kind: Isle, val id: String, val since: Long)

/** The island in the launcher. It shows only what the tablet reports: a player, the launcher's timer, a device that connects, a new message, a download, the aircond. */
/** Where the island stands in the window at this moment, so that a new message makes room for it. Null while there is none. */
object IslePlace { /** A search field or the like lies in the middle of the upper edge: the island goes to the side. */ var aside by mutableStateOf(false); var now by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

@Composable
fun BoxScope.LiveIsland(cfg: ModConfig, hidden: Boolean, bar: Boolean, /** Set when it stands in a small window over other apps. */ far: FarIsle? = null) {
    if (!cfg.isle) return
    val c = LocalContext.current; val scope = rememberCoroutineScope()
    val gone = remember { mutableStateListOf<String>() }; var big by remember { mutableStateOf(false) }; var swap by remember { mutableIntStateOf(0) }; var held by remember { mutableStateOf<Isle?>(null) }
    val song = if (Isle.MUSIC in cfg.isles) rememberNowPlaying() else null
    // A device that connects is shown for a while
    var device by remember { mutableStateOf<Pair<String, Long>?>(null) }
    if (Isle.BLUETOOTH in cfg.isles) DisposableEffect(Unit) {
        val heard = object : BroadcastReceiver() { @Suppress("DEPRECATION", "MissingPermission") override fun onReceive(x: Context, i: Intent) {
            val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE); val name = runCatching { d?.name }.getOrNull() ?: "Bluetooth"
            device = if (i.action == BluetoothDevice.ACTION_ACL_CONNECTED) name to SystemClock.elapsedRealtime() else null } }
        val ok = runCatching { androidx.core.content.ContextCompat.registerReceiver(c, heard, IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED).apply { addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED) }, androidx.core.content.ContextCompat.RECEIVER_EXPORTED) }.isSuccess
        onDispose { if (ok) runCatching { c.unregisterReceiver(heard) } }
    }
    LaunchedEffect(device, big) { if (device != null && !big) { delay(9000); device = null } }
    // Only messages that arrive while the launcher is open
    val start = remember { System.currentTimeMillis() }; var last by remember { mutableLongStateOf(start) }
    val all = MediaListener.active; val muted = LocalSys.current.muted; val hide = LocalSys.current.hide
    val sent = all.firstOrNull { n -> val f = n.notification.flags; f and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY) == 0 && n.packageName !in muted && n.postTime > last && !n.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) && n.notification.visibility != Notification.VISIBILITY_SECRET }
    LaunchedEffect(sent?.key, sent?.postTime, big) { if (sent != null && !big) { delay(8000); last = maxOf(last, sent.postTime) } }
    val load = all.firstOrNull { it.notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0 && it.notification.extras.getInt(Notification.EXTRA_PROGRESS) < it.notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX) && it.packageName !in muted }
    val ends = ToolClock.timerEnd; val watch = ToolClock.stopwatchStart
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    WhileVisible(ends to watch) { while (ends > 0 || watch > 0) { now = SystemClock.elapsedRealtime(); delay(250) } }
    val air = Climate.note
    // The charger was just plugged in
    val power = CinematicPerformanceEngine.signs; val had = remember { booleanArrayOf(power.charging) }; var plug by remember { mutableLongStateOf(0L) }; LaunchedEffect(power.charging) { if (power.charging && !had[0]) plug = SystemClock.elapsedRealtime(); had[0] = power.charging; if (!power.charging) plug = 0L }; LaunchedEffect(plug, big) { if (plug > 0 && !big) { delay(7000); plug = 0L } }
    // Android tells that something records, not which app. The tablet's own sign for it stays as it is
    var hears by remember { mutableStateOf(false) }
    if (Isle.MIC in cfg.isles) DisposableEffect(Unit) { val a = c.getSystemService(android.media.AudioManager::class.java); val ear = object : android.media.AudioManager.AudioRecordingCallback() { override fun onRecordingConfigChanged(l: MutableList<android.media.AudioRecordingConfiguration>?) { hears = !l.isNullOrEmpty() } }
        hears = runCatching { a.activeRecordingConfigurations.isNotEmpty() }.getOrDefault(false); runCatching { a.registerAudioRecordingCallback(ear, null) }; onDispose { runCatching { a.unregisterAudioRecordingCallback(ear) }; hears = false } }
    val list = buildList {
        fun put(kind: Isle, id: String, since: Long) { if (kind in cfg.isles && id !in gone) add(Live(kind, id, since)) }
        if (sent != null) put(Isle.NOTES, "n${sent.key}${sent.postTime}", 6)
        device?.let { put(Isle.BLUETOOTH, "b${it.second}", 5) }
        if (plug > 0 && power.battery in 0..100) put(Isle.CHARGE, "p$plug", 5)
        if (hears) put(Isle.MIC, "mic", 4)
        if (air.isNotEmpty() || big && held == Isle.CLIMATE) put(Isle.CLIMATE, "air", 4)
        if (ends > 0) put(Isle.TIMER, "t$ends", 3) else if (watch > 0) put(Isle.TIMER, "s$watch", 3)
        if (load != null) put(Isle.DOWNLOADS, "d${load.key}", 2)
        if (song != null && song.playing) put(Isle.MUSIC, "m", 1)
        else if (song != null && big) put(Isle.MUSIC, "m", 1)
        // After its first seconds the charger waits behind everything else
        if (plug == 0L && cfg.stay && power.charging && power.battery in 0..100) put(Isle.CHARGE, "q", 0)
    }
    LaunchedEffect(power.charging, hears) { if (!power.charging) gone.remove("q"); if (!hears) gone.remove("mic") }
    val none = hidden || list.isEmpty(); if (far != null) { SideEffect { far.show(!none) }; val beside = far.left; LaunchedEffect(beside) { if (beside) { far.left = false; big = false } } }
    if (none) { if (big) SideEffect { big = false }; return }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { IslePlace.now = null } }
    val at = (if (big) list.find { it.kind == held } else null) ?: list.getOrElse(swap) { list[0] }; val next = list.firstOrNull { it !== at }
    if (big && far == null) { androidx.activity.compose.BackHandler { big = false }; Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { big = false }) }
    LaunchedEffect(big, at.id, song?.playing) { if (big && cfg.closes > 0) { delay(cfg.closes * 1000L); big = false } }
    val t = tintOf(if (cfg.look == 0) Tone.DARK else cfg.island); val ink = if (cfg.look == 1) t.ink else Color.White; val accent = if (cfg.look == 1) t.accent else tintOf(Tone.DARK).accent
    val face = when (cfg.look) { 1 -> if (t.light) Brush.linearGradient(listOf(Color(if (big) 0xF0FFFFFF else 0xB3FFFFFF), Color(if (big) 0xE6F3EDE5 else 0x8CF3EDE5))) else Brush.linearGradient(listOf(Color(if (big) 0xE06D6A7A else 0x806D6A7A), Color(if (big) 0xE82A2833 else 0x8C1E1C26))); 2 -> Brush.linearGradient(listOf(lerp(t.deep, Color(0xFF05070D), .35f), lerp(t.deep, Color(0xFF05070D), .7f))); else -> SolidColor(Color(0xF5050609)) }
    val below = LocalTop.current > 0.dp && onPhone(); BoxWithConstraints(if (far != null) Modifier else Modifier.fillMaxSize().then(if (below) Modifier.underTop() else Modifier.windowInsetsPadding(WindowInsets.displayCutout))) {
        val wide = far != null || maxWidth > maxHeight
        // Between the tabs and the clock on a wide screen, below the tabs on an upright one, and between clock and search on a phone, where the tabs lie below
        val slim = !wide && !bar && maxWidth < 600.dp
        val place = if (IslePlace.aside && wide) Alignment.TopEnd else when (cfg.side) { 0 -> Alignment.TopStart; 2 -> Alignment.TopEnd; else -> Alignment.TopCenter }
        val drag = remember(at.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
        fun away() { val was = at; gone += was.id; big = false; swap = 0; val m = when (was.kind) { Isle.MUSIC -> say("Hidden. The music keeps playing", "Disorok. Lagu terus dimainkan"); Isle.TIMER -> say("Hidden. The timer keeps running", "Disorok. Pemasa terus berjalan"); else -> "" }; if (m.isNotEmpty()) Toast.makeText(c, m, Toast.LENGTH_SHORT).show(); if (was.kind == Isle.NOTES && sent != null) last = maxOf(last, sent.postTime) }
        // The music may come back once it was stopped
        LaunchedEffect(song?.playing) { if (song?.playing != true) gone.remove("m") }
        Row((if (far != null) Modifier.padding(FAR_ROOM) else Modifier.align(place).padding(top = (cfg.top + if (wide && !bar || slim && !big) 0 else if (slim) 116 else 62).dp).padding(horizontal = 20.dp).padding(start = if (slim && !big) (if (below) 0.dp else 162.dp) else if (wide && cfg.side == 0) 500.dp else 0.dp, end = if (slim && !big) 114.dp else if (wide && cfg.side == 2) 270.dp else 0.dp).graphicsLayer { val s = cfg.size / 100f; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(cfg.side / 2f, 0f) }.onGloballyPositioned { val r = it.boundsInWindow(); if (r != IslePlace.now) IslePlace.now = r }), Arrangement.spacedBy(8.dp)) {
            Box(Modifier.graphicsLayer { translationX = drag.value.x; translationY = drag.value.y; alpha = (1f - drag.value.getDistance() / 500f).coerceIn(.2f, 1f) }.then(if (cfg.look == 1) Modifier.softShadow(40, if (big) 36.dp else 30.dp) else Modifier.shadow(12.dp, RoundedCornerShape(if (big) 36.dp else 30.dp))).clip(RoundedCornerShape(if (big) 36.dp else 30.dp)).then(if (cfg.look == 1 && !big) Modifier.lens(30.dp, 9.dp) else Modifier).background(face).then(if (cfg.look == 1) Modifier.drawWithContent { drawContent(); clearRim((if (big) 36 else 30).dp.toPx(), t.light) } else Modifier).border(1.dp, ink.copy(alpha = .16f), RoundedCornerShape(if (big) 36.dp else 30.dp))
                .pointerInput(at.id) { detectDragGestures(onDragEnd = { val o = drag.value; if (o.y < -9.dp.toPx() || kotlin.math.abs(o.x) > 80.dp.toPx()) away() else scope.launch { drag.animateTo(Offset.Zero, spring()) } }, onDragCancel = { scope.launch { drag.snapTo(Offset.Zero) } }) { p, d -> p.consume(); scope.launch { drag.snapTo(Offset(drag.value.x + d.x, (drag.value.y + d.y).coerceAtMost(12.dp.toPx()))) } } }
                .clickable(remember { MutableInteractionSource() }, null, enabled = !big) { held = at.kind; big = true }.semantics { contentDescription = "Live Island" }.then(if (far != null) Modifier else Modifier.animateContentSize(spring(.8f, 420f)))) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) { if (big) Whole(at, song, device?.first, sent, load, now, ink, accent, t, hide, ::away) else Short(at, song, device?.first, sent, load, now, ink, accent, hide) }
            }
            if (next != null && !big && !slim) Box(Modifier.size(46.dp).shadow(12.dp, CircleShape).clip(CircleShape).background(face).border(1.dp, ink.copy(alpha = .16f), CircleShape).clickable { swap = list.indexOf(next) }.semantics { contentDescription = "Live Island 2" }, Alignment.Center) { ModIcon(when (next.kind) { Isle.MUSIC -> "music"; Isle.TIMER -> "clock"; Isle.BLUETOOTH -> "bluetooth"; Isle.NOTES -> "bell"; Isle.DOWNLOADS -> "down"; Isle.CLIMATE -> "snow"; Isle.CHARGE -> "battery"; Isle.MIC -> "mic" }, 22.dp, accent, 2f) }
        }
    }
}
private fun clock(ms: Long): String { val s = (ms + 500) / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
private fun title(n: android.service.notification.StatusBarNotification) = n.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
private fun words(n: android.service.notification.StatusBarNotification) = n.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
private fun part(n: android.service.notification.StatusBarNotification) = n.notification.extras.let { it.getInt(Notification.EXTRA_PROGRESS).toFloat() / it.getInt(Notification.EXTRA_PROGRESS_MAX).coerceAtLeast(1) }
/** Follows the person's choice for the notification panel. */
private fun secret(n: android.service.notification.StatusBarNotification, hide: Int) = hide == 2 || hide == 1 && n.notification.visibility == Notification.VISIBILITY_PRIVATE

/** Held upright there is only room for the picture between the clock and the search. */
@Composable private fun phone() = onPhone()
@Composable
private fun Short(at: Live, song: NowPlaying?, device: String?, sent: android.service.notification.StatusBarNotification?, load: android.service.notification.StatusBarNotification?, now: Long, ink: Color, accent: Color, hide: Int) = Row(Modifier.height(46.dp).widthIn(min = if (phone()) 60.dp else 130.dp, max = 300.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
    val c = LocalContext.current
    when (at.kind) {
        Isle.MUSIC -> { CoverArt(song, Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)), ink); if (!phone()) Say(song?.title.orEmpty(), 15, ink, Modifier.widthIn(max = 170.dp)); Bars(accent, song?.playing == true) }
        Isle.TIMER -> { if (ToolClock.timerEnd > 0 && ToolClock.timerLeft > 0) PartRing(ToolClock.timer(now).toFloat() / ToolClock.timerLeft, 26.dp, accent, ink) else ModIcon("clock", 24.dp, accent, 2.1f); Say(clock(if (ToolClock.timerEnd > 0) ToolClock.timer(now) else ToolClock.stopwatch(now)), 16, ink) }
        Isle.BLUETOOTH -> { ModIcon("bluetooth", 24.dp, accent, 2f); Say((device ?: "Bluetooth") + say(" connected", " disambung"), 15, ink) }
        Isle.NOTES -> if (sent != null) { val from = remember(sent.key) { senderOf(c, sent) }; if (from.icon != null) androidx.compose.foundation.Image(from.icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(9.dp))) else LineIcon("bell", accent, 24.dp); Say(if (secret(sent, hide)) from.name else listOf(title(sent), words(sent)).filter { it.isNotEmpty() }.joinToString(": ").ifEmpty { from.name }, 15, ink) }
        Isle.MIC -> { LineIcon("mic", Color(0xFFFFA45C), 23.dp); Say(say("Microphone on", "Mikrofon aktif"), 15, ink) }
        Isle.DOWNLOADS -> if (load != null) { PartRing(part(load), 26.dp, accent, ink); Say(title(load).ifEmpty { senderOf(c, load).name }, 15, ink, Modifier.widthIn(max = 180.dp)); Say("${(part(load) * 100).toInt()}%", 14, ink.copy(alpha = .75f)) }
        Isle.CHARGE -> { ChargeRing(CinematicPerformanceEngine.signs.battery, 28.dp, ink); Say("${CinematicPerformanceEngine.signs.battery}%", 16, ink) }
        Isle.CLIMATE -> { val s = Climate.state; ModIcon(modeIcon(s.mode), 25.dp, accent); Say(if (s.on) "${modeName(s.mode)} ${s.degrees}°" else say("Aircond off", "Aircond tutup"), 15, ink) }
    }
}
/** Only what Android names; nothing when it does not say. */
fun chargeFrom(c: Context) = when (c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0)) { android.os.BatteryManager.BATTERY_PLUGGED_AC -> say("Wall charger", "Pengecas dinding"); android.os.BatteryManager.BATTERY_PLUGGED_USB -> "USB"; android.os.BatteryManager.BATTERY_PLUGGED_WIRELESS -> say("Wireless", "Tanpa wayar"); else -> "" }
/** How far something has come. */
@Composable
private fun PartRing(part: Float, size: androidx.compose.ui.unit.Dp, color: Color, ink: Color) { val p by androidx.compose.animation.core.animateFloatAsState(part.coerceIn(0f, 1f), androidx.compose.animation.core.tween(400), label = "part"); androidx.compose.foundation.Canvas(Modifier.size(size)) { val w = this.size.minDimension * .15f; val at = Offset(w / 2, w / 2); val s = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w); val pen = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = StrokeCap.Round); drawArc(ink.copy(alpha = .2f), -90f, 360f, false, at, s, style = pen); drawArc(color, -90f, 360f * p, false, at, s, style = pen) } }
@Composable
private fun Bars(color: Color, on: Boolean) { val move = on && LocalPerf.current.moving; val k = remember { mutableFloatStateOf(0f) }
    WhileVisible(move) { var last = SystemClock.uptimeMillis(); while (move) { beat(66); val n = SystemClock.uptimeMillis(); k.floatValue += (n - last) / 1000f; last = n } }
    androidx.compose.foundation.Canvas(Modifier.size(22.dp, 18.dp)) { repeat(4) { i -> val h = size.height * (.35f + .6f * kotlin.math.abs(kotlin.math.sin(k.floatValue * (3f + i * .7f) + i))); drawLine(color, Offset((i + .5f) * size.width / 4, (size.height + h) / 2), Offset((i + .5f) * size.width / 4, (size.height - h) / 2), 3.dp.toPx(), StrokeCap.Round) } } }

@Composable
private fun Whole(at: Live, song: NowPlaying?, device: String?, sent: android.service.notification.StatusBarNotification?, load: android.service.notification.StatusBarNotification?, now: Long, ink: Color, accent: Color, t: Tint, hide: Int, away: () -> Unit) = Column(Modifier.width(424.dp).padding(20.dp), Arrangement.spacedBy(14.dp)) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val c = LocalContext.current; val soft = ink.copy(alpha = .7f); val open = LocalOpenPanel.current
    @Composable fun line(p: Float) = androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(5.dp)) { val k = androidx.compose.ui.geometry.CornerRadius(size.height); drawRoundRect(ink.copy(alpha = .2f), cornerRadius = k); drawRoundRect(accent, size = androidx.compose.ui.geometry.Size(size.width * p.coerceIn(0f, 1f), size.height), cornerRadius = k) }
    @Composable fun key(name: String, icon: String? = null, main: Boolean = false, click: () -> Unit) = Box(Modifier.height(50.dp).widthIn(min = if (main) 84.dp else 54.dp).clip(CircleShape).background(if (main) Brush.verticalGradient(listOf(t.strong, t.deep)) else SolidColor(ink.copy(alpha = .13f))).clickable(onClick = click).padding(horizontal = 16.dp).semantics { contentDescription = name }, Alignment.Center) { val k = if (main) Color.White else ink; if (icon != null) ModIcon(icon, 26.dp, k, 2.2f) else Say(name, 15, k) }
    @Composable fun keys(inner: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { inner() }
    when (at.kind) {
        Isle.MUSIC -> if (song != null) {
            var p by remember { mutableLongStateOf(song.at()) }; WhileVisible(song.title to song.playing) { while (true) { p = song.at(); delay(500) } }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { CoverArt(song, Modifier.size(86.dp).clip(RoundedCornerShape(20.dp)), ink); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Say(song.title, 18, ink, weight = FontWeight.SemiBold); Say(song.artist, 15, soft); Say(remember(song.app) { senderOf(c, song.app).name }, 13, soft) } }
            if (song.length > 0) { line(p.toFloat() / song.length); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Say(clock(p), 13, soft); Say(clock(song.length), 13, soft) } }
            keys { key(say("Previous", "Sebelumnya"), "prev") { song.previous() }; key(if (song.playing) say("Pause", "Jeda") else say("Play", "Main"), if (song.playing) "pause" else "play", true) { song.toggle(context) }; key(say("Next", "Seterusnya"), "next") { song.next() } }
        }
        Isle.CHARGE -> { val b = CinematicPerformanceEngine.signs.battery; Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) { ChargeRing(b, 84.dp, ink); Column { Say("$b%", 34, ink, weight = FontWeight.SemiBold); val from = remember(CinematicPerformanceEngine.signs.charging) { chargeFrom(c) }; if (from.isNotEmpty()) Say(from, 15, soft) } }; keys { key(say("Battery", "Bateri"), null, true) { open("battery") } } }
        Isle.TIMER -> if (ToolClock.timerEnd > 0) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Say(say("Timer", "Pemasa"), 18, ink); Degreesless(clock(ToolClock.timer(now)), ink) }
            keys { key(say("+1 min", "+1 min")) { ToolClock.timerEnd += 60_000 }; key(say("Pause", "Jeda"), null, true) { ToolClock.run { val n = SystemClock.elapsedRealtime(); timerLeft = timer(n); timerEnd = 0 } }; key(say("Stop", "Henti")) { ToolClock.timerEnd = 0; ToolClock.timerLeft = 300_000 } } }
            else { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Say(say("Stopwatch", "Jam randik"), 18, ink); Degreesless(clock(ToolClock.stopwatch(now)), ink) }; keys { key(say("Pause", "Jeda"), null, true) { ToolClock.run { stopwatchSaved = stopwatch(SystemClock.elapsedRealtime()); stopwatchStart = 0 } } } }
        Isle.BLUETOOTH -> { Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { ModIcon("buds", 54.dp, accent, 1.4f); Column { Say(device ?: "Bluetooth", 18, ink, weight = FontWeight.SemiBold); Say(say("Connected with Bluetooth", "Disambung dengan Bluetooth"), 15, soft) } }; keys { key(say("Bluetooth settings", "Tetapan Bluetooth")) { open("bt") } } }
        Isle.NOTES -> if (sent != null) { val from = remember(sent.key) { senderOf(c, sent) }; val s = secret(sent, hide)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { if (from.icon != null) androidx.compose.foundation.Image(from.icon, null, Modifier.size(50.dp).clip(RoundedCornerShape(16.dp))); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Say(if (s) from.name else title(sent).ifEmpty { from.name }, 18, ink, weight = FontWeight.SemiBold); Say(if (s) say("The words are hidden", "Kandungan disorok") else words(sent), 15, ink, lines = 4); Say(from.name, 13, soft) } }
            keys { if (sent.isClearable) key(say("Dismiss", "Buang")) { SoundEngine.play(Fx.DISMISS); MediaListener.service?.cancelNotification(sent.key); away() }; key(say("Open", "Buka"), null, true) { away(); openNotification(c, sent) } } }
        Isle.MIC -> { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon("mic", Color(0xFFFFA45C), 40.dp); Column { Say(say("Microphone in use", "Mikrofon sedang digunakan"), 18, ink, weight = FontWeight.SemiBold); Say(say("Android does not say by which app", "Android tidak beritahu app mana"), 14, soft) } }; keys { key(say("Hide", "Sorok"), click = away) } }
        Isle.DOWNLOADS -> if (load != null) { val p = part(load); Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { PartRing(p, 54.dp, accent, ink); Column { Say(title(load).ifEmpty { say("Download", "Muat turun") }, 18, ink, weight = FontWeight.SemiBold); Say("${(p * 100).toInt()}%  ·  " + remember(load.key) { senderOf(c, load).name }, 15, soft) } }; line(p); keys { key(say("Hide", "Sorok"), click = away); key(say("Open", "Buka"), null, true) { openNotification(c, load) } } }
        Isle.CLIMATE -> { val s = Climate.state; Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { ModIcon(modeIcon(s.mode), 38.dp, accent); Column { Say(if (s.on) modeName(s.mode) else "Off", 18, ink); Say(Climate.status, 13, soft) } }; Degreesless("${s.degrees}°", ink) }
            keys { key(say("Cooler", "Lebih sejuk"), "minus") { Climate.step(c, -1) }; key(say("On or off", "Hidup atau tutup"), "power", true) { Climate.power(c) }; key(say("Warmer", "Lebih panas"), "plus") { Climate.step(c, 1) } } }
    }
}
@Composable
private fun Degreesless(text: String, ink: Color) = Say(text, 48, ink)
