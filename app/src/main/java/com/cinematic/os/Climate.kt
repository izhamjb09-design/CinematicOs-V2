package com.cinematic.os

import android.content.Context
import android.hardware.ConsumerIrManager
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The aircond, one state for Home, the widget, the live island and the lock screen. ClimateLink sends the changes through the chosen app's own service;
 * without one the control is a demo, and every change says that nothing was sent.
 */
object Climate {
    var state by mutableStateOf(AcState())
        private set
    /** What happened to the last change, for a moment. */
    var note by mutableStateOf("")
        private set
    /** The temperature under the finger, before it counts. */
    var held by mutableStateOf<Int?>(null)
    /** How cold and how warm the bedroom looks; read only while drawing. */
    var chill by mutableFloatStateOf(0f)
    var warm by mutableFloatStateOf(0f)
    private var loaded = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var saying: kotlinx.coroutines.Job? = null
    private var asked = 0L

    fun load(text: String) { if (!loaded) { loaded = true; state = AcState.decode(text) } }
    /** Settings of the screen itself, which would never be sent. */
    fun own(c: Context, next: AcState) { if (next == state) return; state = next; val text = next.encode(); scope.launch { c.applicationContext.store.edit { it[AIR] = text } } }
    /** A change the aircond would have to hear about. */
    fun change(c: Context, next: AcState) {
        if (next == state) return
        val told = ClimateLink.differs(state, next)
        own(c, next)
        when {
            ClimateLink.linked -> if (told) ClimateLink.queue()
            ClimateLink.now == LinkNow.DEMO -> tell(say("Demo, nothing sent", "Demo, tiada isyarat dihantar"), 2200)
            else -> tell(if (ClimateLink.now == LinkNow.OPEN) say("Not sent, use ", "Tidak dihantar, guna ") + ClimateLink.config.label else say("Not sent, key needed", "Tidak dihantar, perlu kunci"), 2600)
        }
    }
    fun tell(text: String, ms: Long) { saying?.cancel(); note = text; saying = scope.launch { delay(ms); note = "" } }
    fun quiet() { saying?.cancel(); note = "" }
    fun power(c: Context) {
        val s = state
        if (s.lock) return tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup"))
        if (!s.on && s.ask && SystemClock.elapsedRealtime() - asked > 4000) { asked = SystemClock.elapsedRealtime(); return tell(c, say("Press again to turn the aircond on", "Tekan sekali lagi untuk hidupkan aircond")) }
        asked = 0; change(c, s.power())
    }
    fun step(c: Context, by: Int) { val s = state; if (s.lock) tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup")) else if (!s.on) tell(c, say("Turn the aircond on first", "Hidupkan aircond dahulu")) else change(c, s.warmth(s.degrees + by)) }
    fun tell(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
    val status get() = note.ifEmpty { ClimateLink.status }
    fun emitter(c: Context) = runCatching { c.getSystemService(ConsumerIrManager::class.java)?.hasIrEmitter() }.getOrNull() == true
}

fun modeName(m: AcMode) = when (m) { AcMode.AUTO -> "Auto"; AcMode.COOL -> "Cool"; AcMode.DRY -> "Dry"; AcMode.FAN -> "Fan" }
fun modeIcon(m: AcMode) = when (m) { AcMode.AUTO -> "autoa"; AcMode.COOL -> "snow"; AcMode.DRY -> "drop"; AcMode.FAN -> "fan" }
fun partName(p: AcPart) = when (p) { AcPart.FAN -> "Fan Speed"; AcPart.SWING -> "4-Way Swing"; AcPart.ECO -> "Eco"; AcPart.TURBO -> "Turbo"; AcPart.SLEEP -> "Sleep"; AcPart.TIMER -> "Timer"; AcPart.GENTLE -> "Gentle Wind"; AcPart.DISPLAY -> "Display"; AcPart.FEEL -> "I Feel"; AcPart.QUIET -> "Quiet"; AcPart.CLEAN -> "Self-Clean"; AcPart.FRESH -> "Fresh Air" }
private fun partIcon(p: AcPart) = when (p) { AcPart.FAN -> "fan"; AcPart.SWING -> "swing"; AcPart.ECO -> "leaf"; AcPart.TURBO -> "gauge"; AcPart.SLEEP -> "moon"; AcPart.TIMER -> "clock"; AcPart.GENTLE -> "wind"; AcPart.DISPLAY -> "screen"; AcPart.FEEL -> "feel"; AcPart.QUIET -> "quiet"; AcPart.CLEAN -> "spark"; AcPart.FRESH -> "tree" }
private fun yes(v: Boolean) = if (v) "On" else "Off"
private fun AcState.flag(p: AcPart) = when (p) { AcPart.ECO -> eco; AcPart.TURBO -> turbo; AcPart.SLEEP -> sleep; AcPart.TIMER -> timer > 0; AcPart.GENTLE -> gentle; AcPart.DISPLAY -> display; AcPart.FEEL -> feel; AcPart.QUIET -> quiet; AcPart.CLEAN -> clean; AcPart.FRESH -> fresh != AcAir.OFF; else -> false }
private fun AcState.told(p: AcPart) = when (p) { AcPart.FAN -> fan.label; AcPart.SWING -> { val (ud, lr) = ClimateLink.device?.plan?.swings ?: (true to true); listOfNotNull("Up/Down".takeIf { ud && upDown }, "Left/Right".takeIf { lr && leftRight }).joinToString("\n").ifEmpty { "Off" } }; AcPart.TIMER -> if (timer > 0) hours(timer) else "Off"; AcPart.FRESH -> when (fresh) { AcAir.OFF -> "Off"; AcAir.LOW -> "Low"; AcAir.MID -> "Mid"; AcAir.HIGH -> "High" }; else -> yes(flag(p)) }
private fun why(p: AcPart, b: AcBar) = when (b) {
    AcBar.OFF -> say("Turn the aircond on first", "Hidupkan aircond dahulu"); AcBar.ON -> say("Self-Clean works only while the aircond is off", "Self-Clean hanya semasa aircond ditutup")
    AcBar.COOL -> partName(p) + say(" works only in Cool", " hanya dalam mod Cool"); AcBar.DRY -> partName(p) + say(" does not work in Dry", " tidak berfungsi dalam mod Dry")
}

@Composable
fun ClimateChip(t: Tint, modifier: Modifier = Modifier) = Row(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    if (Climate.note.isNotEmpty() || ClimateLink.now == LinkNow.READY || ClimateLink.now == LinkNow.SYNC) Box(Modifier.size(20.dp), Alignment.Center) { Box(Modifier.size(9.dp).clip(CircleShape).background(if (ClimateLink.now == LinkNow.READY) t.accent else t.soft)) }
    else ModIcon(when (ClimateLink.now) { LinkNow.NOKEY, LinkNow.BADKEY -> "locked"; LinkNow.OPEN -> "open"; else -> "ban" }, 20.dp, t.ink)
    Say(Climate.status, 14, t.ink) }

/** The approved control: the temperature at the top right, four modes and the panel with the functions below. */
@Composable
fun ClimatePanel(tone: Tone) {
    val c = LocalContext.current; val s = Climate.state; val plain = tintOf(tone)
    val share by androidx.compose.animation.core.animateFloatAsState(s.share(Climate.held ?: s.degrees), androidx.compose.animation.core.tween(420), label = "heat")
    val t = if (s.tinted) remember(share, plain.light) { val h = heatColour(share); val icy = share < .3f; fun of(rgb: Int) = Color(rgb or (0xFF shl 24))
        Tint(plain.light, plain.ink, of(if (plain.light) blend(h, 0x10151F, .42f) else blend(h, 0xFFFFFF, .18f)), of(blend(h, 0x0B2A5E, if (icy) .42f else .14f)), of(blend(h, 0x0B1C40, if (icy) .62f else .38f))) } else plain
    val cold = if (s.on && s.weather) coldness(share) else 0f; val hot = if (s.on && s.weather) hotness(share) else 0f
    // The bedroom goes along, and is as it was while the aircond is off
    val follows = s.on && s.tinted; val aim = s.share(Climate.held ?: s.degrees)
    val chill by androidx.compose.animation.core.animateFloatAsState(if (follows) roomChill(aim) else 0f, androidx.compose.animation.core.tween(800), label = "chill"); val warm by androidx.compose.animation.core.animateFloatAsState(if (follows) roomWarmth(aim) else 0f, androidx.compose.animation.core.tween(800), label = "warm")
    SideEffect { Climate.chill = chill; Climate.warm = warm }
    val time = airTime(cold > 0f || hot > 0f)
    WhileVisible(ClimateLink.now) { while (true) { delay(60_000); if (!still) ClimateLink.look() } }
    DisposableEffect(Unit) { onDispose { Climate.held = null } }
    val dim by androidx.compose.animation.core.animateFloatAsState(if (s.on) 1f else .42f, label = "power")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 1000.dp
        Column(horizontalAlignment = Alignment.End) {
            Row(Modifier.padding(top = 2.dp, bottom = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.height(44.dp).frost(t, 22.dp).clickable(onClickLabel = say("Change the aircond app", "Tukar app aircond")) { ClimateLink.picking = true }.padding(horizontal = 17.dp), Alignment.Center) { ClimateChip(t) }
                Box(Modifier.size(52.dp).frost(t, 26.dp).clickable { Climate.power(c) }.semantics { contentDescription = if (s.on) say("Turn the aircond off", "Tutup aircond") else say("Turn the aircond on", "Hidupkan aircond"); role = Role.Button }, Alignment.Center) { ModIcon("power", 26.dp, if (s.on) t.accent else t.ink, 2.2f) }
            }
            Box(Modifier.padding(end = if (wide) 9.dp else 0.dp).size(319.dp, 280.dp).frost(t, 40.dp)) {
            if (cold > 0f || hot > 0f) ClimateAir(cold, hot, t.light, time)
            Column(Modifier.fillMaxSize().padding(start = 30.dp, end = 30.dp, top = 20.dp, bottom = 18.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Row(Modifier.alpha(dim), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { if (s.on) ModIcon(modeIcon(s.mode), 37.dp, t.accent, 2f); Say(if (s.on) modeName(s.mode) else "Off", 23, t.accent) }
                Row(Modifier.alpha(dim).padding(start = 14.dp).semantics(mergeDescendants = true) { contentDescription = say("Set to ${s.degrees} degrees", "Ditetapkan ${s.degrees} darjah") }) { Degrees(s.degrees, 94, t.ink); Say("°C", 37, t.ink, Modifier.padding(start = 9.dp, top = 4.dp), FontWeight.Normal) }
                WarmSlider(s, t, Modifier.alpha(dim)) { v -> Climate.change(c, Climate.state.warmth(v)) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp), Arrangement.SpaceBetween) {
                    listOf(Triple("minus", -1, say("Cooler", "Lebih sejuk")), Triple("plus", 1, say("Warmer", "Lebih panas"))).forEach { (icon, by, name) ->
                        Box(Modifier.size(58.dp).clip(CircleShape).background(if (t.light) Color(0x99FFFFFF) else Color(0x26FFFFFF)).border(1.dp, Color(0x2EFFFFFF), CircleShape).clickable { Climate.step(c, by) }.semantics { contentDescription = name }, Alignment.Center) { ModIcon(icon, 28.dp, t.ink, 2.5f) }
                    }
                }
            }
            }
            Spacer(Modifier.height(if (wide) 13.dp else 96.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) 40.dp else 0.dp), Arrangement.spacedBy(if (wide) 20.dp else 12.dp, Alignment.CenterHorizontally)) {
                AcMode.entries.filter { m -> ClimateLink.device?.let { m in it.modes } != false }.forEach { m ->
                    val on = s.mode == m
                    val base = Modifier.weight(if (m == AcMode.AUTO) 213f else if (m == AcMode.FAN) 225f else 250f, wide.not()).then(if (wide) Modifier.widthIn(max = if (m == AcMode.AUTO) 213.dp else if (m == AcMode.FAN) 225.dp else 250.dp).fillMaxWidth() else Modifier.fillMaxWidth()).height(63.dp)
                    val face = if (on) Modifier.shadow(if (s.on) 14.dp else 0.dp, CircleShape, ambientColor = t.strong, spotColor = t.strong).clip(CircleShape).background(Brush.verticalGradient(if (s.on) listOf(t.strong, t.deep) else listOf(Color(0xFF6B7384), Color(0xFF545C6C)))).border(1.2.dp, Color(0x80FFFFFF), CircleShape) else Modifier.frost(t, 32.dp)
                    Box(base) { Box(face.fillMaxSize().clickable { if (s.lock) Climate.tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup")) else if (!s.on) Climate.tell(c, why(AcPart.FAN, AcBar.OFF)) else Climate.change(c, s.mode(m)) }.semantics { selected = on; role = Role.Button }, Alignment.Center) {
                        val ink = if (on) Color.White else t.ink
                        if (cold > 0f || hot > 0f) ControlAir(cold, hot, t.light, time, m.ordinal, 5, 3, 46.dp, false)
                        Row(horizontalArrangement = Arrangement.spacedBy(if (wide) 20.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) { ModIcon(modeIcon(m), if (wide) 36.dp else 30.dp, ink); Say(modeName(m), if (wide) 21 else 19, ink) }
                    }; if (cold > 0f) SnowCap(cold, m.ordinal, 11.dp, 7.dp) }
                }
            }
            Spacer(Modifier.height(13.dp))
            Box(Modifier.fillMaxWidth()) { Functions(s, t, if (wide) 6 else 4, cold, hot, time); if (cold > 0f) SnowCap(cold, 4, 14.dp, 9.dp) }
        }
    }
}

@Composable
fun Degrees(v: Int, size: Int, ink: Color) { val s = with(androidx.compose.ui.platform.LocalDensity.current) { size.dp.toSp() }; Text("$v", color = ink, maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(fontSize = s, lineHeight = s, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", letterSpacing = s * -.04f, platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))) }

/** The change counts when the finger lifts, so that one slide is one signal. */
@Composable
private fun WarmSlider(s: AcState, t: Tint, modifier: Modifier, set: (Int) -> Unit) {
    val held = Climate.held
    val now by rememberUpdatedState(s); val done by rememberUpdatedState(set)
    val shown = held ?: s.degrees
    fun at(x: Float, w: Float, r: Float) = (now.low + ((x - r) / (w - 2 * r)).coerceIn(0f, 1f) * (now.high - now.low)).let { Math.round(it) }
    Box(modifier.fillMaxWidth().height(34.dp).semantics { contentDescription = say("Temperature", "Suhu"); progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), s.low.toFloat()..s.high.toFloat()); setProgress { v -> done(Math.round(v)); true } }
        .pointerInput(s.on, s.lock) { if (s.on && !s.lock) detectTapGestures { done(at(it.x, size.width.toFloat(), 15.dp.toPx())) } }
        .pointerInput(s.on, s.lock) { if (s.on && !s.lock) detectHorizontalDragGestures(onDragEnd = { Climate.held?.let(done); Climate.held = null }, onDragCancel = { Climate.held = null }) { p, _ -> p.consume(); Climate.held = at(p.position.x, size.width.toFloat(), 15.dp.toPx()) } }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 15.dp.toPx(); val high = 13.dp.toPx(); val x = r + (size.width - 2 * r) * (shown - s.low) / (s.high - s.low).coerceAtLeast(1); val y = (size.height - high) / 2
            drawRoundRect(t.faint, Offset(0f, y), Size(size.width, high), CornerRadius(high / 2))
            drawRoundRect(Brush.horizontalGradient(listOf(t.accent, t.strong), 0f, x), Offset(0f, y), Size(x, high), CornerRadius(high / 2))
            drawCircle(Color.Black.copy(alpha = .25f), r * 1.06f, Offset(x, size.height / 2 + 1.5.dp.toPx())); drawCircle(Color.White, r, Offset(x, size.height / 2))
        }
        if (held != null) Box(Modifier.align(Alignment.TopCenter).offset(y = (-40).dp).clip(CircleShape).background(t.deep).padding(horizontal = 14.dp, vertical = 5.dp)) { Say("$shown°C", 17, Color.White) }
    }
}

@Composable
private fun Functions(s: AcState, t: Tint, columns: Int, cold: Float, hot: Float, time: State<Float>) = Box(Modifier.fillMaxWidth().frost(t, 34.dp)) {
    if (cold > 0f || hot > 0f) ControlAir(cold, hot, t.light, time, 7, if (s.folded) 10 else 38, if (s.folded) 6 else 13, 130.dp, !s.folded, Modifier.matchParentSize())
    Column(Modifier.fillMaxWidth().padding(horizontal = if (columns == 6) 24.dp else 14.dp).padding(top = 6.dp, bottom = 8.dp)) {
    val c = LocalContext.current
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(CircleShape).clickable { Climate.own(c, s.copy(folded = !s.folded)) }.padding(horizontal = 6.dp, vertical = 7.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { LineIcon(if (s.folded) "hide" else "show", t.ink, 22.dp); Say("More Functions", 16, t.ink) }
        Spacer(Modifier.weight(1f))
        Row(Modifier.clip(CircleShape).clickable { Climate.change(c, s.copy(lock = !s.lock)) }.padding(horizontal = 8.dp, vertical = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { val ink = if (s.lock) t.accent else t.soft; ModIcon(if (s.lock) "locked" else "unlock", 20.dp, ink); Say("Child Lock ${yes(s.lock)}", 14, ink) }
    }
    if (!s.folded) AcPart.entries.filter { it !in s.hidden && ClimateLink.device?.parts?.contains(it) != false }.chunked(columns).forEachIndexed { row, parts ->
        if (row > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(t.faint))
        Row(Modifier.fillMaxWidth().height(74.dp), verticalAlignment = Alignment.CenterVertically) {
            parts.forEachIndexed { i, p ->
                if (i > 0) Box(Modifier.width(1.dp).height(46.dp).background(t.faint))
                Cell(p, s, t, Modifier.weight(1f), columns == 6)
            }
            repeat(columns - parts.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    }
}

@Composable
private fun Cell(p: AcPart, s: AcState, t: Tint, modifier: Modifier, roomy: Boolean) = Box(modifier) {
    val c = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val bar = s.bar(p)
    // Only the leaf has a colour of its own; Display, fan and swing stay quiet while they are on
    val glow = when { !s.flag(p) || p == AcPart.DISPLAY -> t.ink; p == AcPart.ECO -> Color(0xFF76D34F); else -> t.accent }
    Row(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(18.dp)).clickable { if (s.lock) Climate.tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup")) else if (bar != null) Climate.tell(c, why(p, bar)) else open = true }.alpha(if (bar != null || s.lock) .42f else 1f).padding(start = if (roomy) 24.dp else 10.dp, end = 4.dp)
        .semantics(mergeDescendants = true) { stateDescription = s.told(p) }, Arrangement.spacedBy(if (roomy) 18.dp else 12.dp), Alignment.CenterVertically) {
        ModIcon(partIcon(p), 33.dp, glow, 1.7f)
        Column {
            Say(partName(p), 14, t.ink.copy(alpha = .92f))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Say(s.told(p), 15.5, t.ink, lines = 2); LineIcon("hide", t.soft, 15.dp) }
        }
    }
    PanelTheme { androidx.activity.compose.BackHandler(open) { open = false }
        // Without taking the focus, so that the tablet's own bars stay away
        DropdownMenu(open, { open = false }, Modifier.widthIn(min = 210.dp), properties = androidx.compose.ui.window.PopupProperties(focusable = false), shape = RoundedCornerShape(22.dp)) {
        @Composable fun head(text: String) = Text(text, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).widthIn(max = 220.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
        @Composable fun pick(name: String, on: Boolean, stay: Boolean = false, next: () -> AcState) = DropdownMenuItem({ Text(name) }, { Climate.change(c, next()); if (!stay) open = false }, trailingIcon = { if (on) LineIcon("check", MaterialTheme.colorScheme.primary, 18.dp) })
        when (p) {
            AcPart.FAN -> AcFan.entries.filter { ClimateLink.device?.let { d -> it in d.fans } != false && (it != AcFan.TURBO || s.bar(AcPart.TURBO) == null) && (it != AcFan.QUIET || s.bar(AcPart.QUIET) == null) }.forEach { f -> pick(f.label, s.fan == f) { s.fan(f) } }
            AcPart.SWING -> { val (ud, lr) = ClimateLink.device?.plan?.swings ?: (true to true)
                if (ud) { head("Up/Down"); pick("Swing", s.upDown, true) { s.swing(ud = true) }; pick("Hold still", !s.upDown, true) { s.swing(ud = false) } }
                if (lr) { head("Left/Right"); pick("Swing ", s.leftRight, true) { s.swing(lr = true) }; pick("Hold still ", !s.leftRight, true) { s.swing(lr = false) } } }
            AcPart.FRESH -> AcAir.entries.filter { ClimateLink.device?.plan?.let { p -> it in p.airs } != false }.forEach { a -> pick(when (a) { AcAir.OFF -> "Off"; AcAir.LOW -> "Low"; AcAir.MID -> "Mid"; AcAir.HIGH -> "High" }, s.fresh == a) { s.air(a) } }
            AcPart.TIMER -> {
                head(if (s.on) say("Turns off after", "Tutup selepas") else say("Turns on after", "Hidup selepas"))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    @Composable fun key(icon: String, name: String, by: Int) = Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .1f)).clickable { Climate.change(c, Climate.state.let { n -> ClimateLink.device?.plan?.hours?.takeIf { it.isNotEmpty() }?.let { h -> if (n.lock) n else n.copy(timer = h[(h.indexOf(n.timer).coerceAtLeast(0) + by).coerceIn(0, h.lastIndex)]) } ?: n.wait(by) }) }.semantics { contentDescription = name }, Alignment.Center) { LineIcon(icon) }
                    key("minus", say("Less", "Kurang"), -1); Text(if (s.timer > 0) hours(s.timer) else "Off", style = MaterialTheme.typography.titleLarge); key("plus", say("More", "Lagi"), 1)
                }
                pick(say("No timer", "Tiada pemasa"), s.timer == 0) { s.wait(0) }
            }
            else -> {
                pick("On", s.flag(p)) { s.flip(p, true) }; pick("Off", !s.flag(p)) { s.flip(p, false) }
                if (p == AcPart.SLEEP) head(say("Goes back to your setting after 10 hours", "Kembali ke tetapan awak selepas 10 jam")); if (p == AcPart.CLEAN) head(say("Takes about 30 minutes", "Ambil masa kira-kira 30 minit"))
                if (p == AcPart.FEEL) head(say("The Coway remote measures the temperature near you for this. The tablet has no such sensor.", "Remote Coway mengukur suhu berdekatan awak untuk fungsi ini. Tablet tiada pengesan itu."))
            }
        }
    } }
}
