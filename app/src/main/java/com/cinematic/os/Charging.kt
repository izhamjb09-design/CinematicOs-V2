package com.cinematic.os

import android.content.Context
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/*
 * The charger. With the screen off or locked a ring comes in a window of [EdgeGuard] that takes no touch, so the lock of the tablet works on below it. While the tablet is in
 * use only the Live Island tells of the charger. Android gives an ordinary app no way to switch off the tablet's own charging picture; the ring waits for that one to end.
 */

/** The look that is saved, read once for the launcher and its service together. */
object Charging {
    var look by mutableStateOf(ChargeLook()); private set
    private var on = false
    fun follow(c: Context) { if (on) return; on = true; val store = c.applicationContext.store; kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { store.data.collect { p -> val n = ChargeLook.decode(p[CHARGE].orEmpty()); if (n != look) look = n } } }
    /** Both ends of the colour. [theme] is the accent that is on. */
    fun tones(l: ChargeLook, theme: Color) = when (l.mode) { 0 -> theme to theme; 1 -> Color(l.one) to Color(l.one); else -> Color(l.one) to Color(l.two) }
}

private fun bolt(w: Float, h: Float) = Path().apply { moveTo(w * .60f, 0f); lineTo(w * .14f, h * .57f); lineTo(w * .46f, h * .57f); lineTo(w * .40f, h); lineTo(w * .86f, h * .41f); lineTo(w * .54f, h * .41f); close() }
/** From one side to the other of a box, turned by [dir] degrees. */
private fun across(a: Color, b: Color, s: Size, dir: Int): Brush { if (a == b) return SolidColor(a); val r = Math.toRadians(dir.toDouble()); val x = kotlin.math.cos(r).toFloat() * s.width / 2; val y = kotlin.math.sin(r).toFloat() * s.height / 2; return Brush.linearGradient(listOf(a, b), Offset(s.width / 2 - x, s.height / 2 - y), Offset(s.width / 2 + x, s.height / 2 + y)) }

/** The large ring. [glow], [sign] and [number] come one after the other when it enters. */
@Composable
fun ChargeCircle(l: ChargeLook, part: Int, size: Dp, glow: () -> Float = { 1f }, sign: () -> Float = { 1f }, number: () -> Float = { 1f }, moves: Boolean = true) { val (a, b) = Charging.tones(l, MaterialTheme.colorScheme.primary); val full by animateFloatAsState(part.coerceIn(0, 100) / 100f, tween(700), label = "charge"); val run = remember { Animatable(0f) }
    WhileVisible(moves) { while (moves) { run.snapTo(0f); run.animateTo(1f, tween(170_000 / l.speed)); delay(1500) } }
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val s = this.size.minDimension; val w = s * (.04f + .10f * l.thick / 100f); val pad = s * .07f + w / 2; val r = s / 2 - pad; val at = Offset(pad, pad); val box = Size(r * 2, r * 2); val ink = across(a, b, this.size, l.dir)
            drawCircle(Color(0xFF0D0C11), r - w / 2 + 1f, center, .66f); drawCircle(Color(0xFF0D0C11), r, center, .5f, Stroke(w)); drawCircle(Color.White, r, center, .1f, Stroke(w))
            val g = l.glow / 100f * glow(); if (g > .01f) for (i in 3 downTo 1) drawArc(ink, -90f, 360f * full, false, at, box, .15f * g, Stroke(w + s * .026f * i * (.4f + g), cap = StrokeCap.Round))
            drawArc(ink, -90f, 360f * full, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
            val v = run.value; if (v > 0f && v < 1f) drawArc(Color.White, -90f + (360f * full - 26f).coerceAtLeast(0f) * v, minOf(26f, 360f * full), false, at, box, .45f * kotlin.math.sin(v * Math.PI.toFloat()), Stroke(w * .6f, cap = StrokeCap.Round)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(size * .02f)) {
            Canvas(Modifier.size(size * .16f, size * .22f).graphicsLayer { alpha = sign() }) { drawPath(bolt(this.size.width, this.size.height), across(a, b, this.size, l.dir)) }
            Text("$part%", Modifier.graphicsLayer { val n = number(); alpha = n; scaleX = .85f + .15f * n; scaleY = scaleX }, color = Color.White, maxLines = 1, style = MaterialTheme.typography.displayLarge.copy(fontSize = (size.value * .2f).sp, lineHeight = (size.value * .22f).sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")) } } }

/** The small ring of the island. The light runs once every few seconds; between two runs nothing is drawn. */
@Composable
fun ChargeRing(part: Int, size: Dp, ink: Color) { val l = Charging.look; val (a, b) = Charging.tones(l, MaterialTheme.colorScheme.primary); val run = remember { Animatable(0f) }; val move = LocalPerf.current.moving && !LocalPerf.current.reducedMotion
    val full by animateFloatAsState(part.coerceIn(0, 100) / 100f, tween(700), label = "charge")
    WhileVisible(move) { while (move) { run.snapTo(0f); run.animateTo(1f, tween(130_000 / l.speed)); delay(3200) } }
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val w = this.size.minDimension * .13f; val at = Offset(w / 2, w / 2); val s = Size(this.size.width - w, this.size.height - w); val pen = Stroke(w, cap = StrokeCap.Round); drawArc(ink.copy(alpha = .2f), -90f, 360f, false, at, s, style = pen); drawArc(across(a, b, this.size, l.dir), -90f, 360f * full, false, at, s, style = pen)
            val r = run.value; if (r > 0f && r < 1f) drawArc(Color.White.copy(alpha = .6f * kotlin.math.sin(r * Math.PI.toFloat())), -90f + (360f * full - 22f).coerceAtLeast(0f) * r, minOf(22f, 360f * full), false, at, s, style = pen) }
        Canvas(Modifier.fillMaxSize(.46f)) { drawPath(bolt(this.size.width, this.size.height), ink) } } }

/** In: ring, sign, number, glow. Out: glow first, then the rest. One of them at a time. */
private class ChargeStage { val body = Animatable(0f); val sign = Animatable(0f); val number = Animatable(0f); val glow = Animatable(0f); private val soft = CubicBezierEasing(.2f, .8f, .2f, 1f)
    suspend fun enter(speed: Int, calm: Boolean) = kotlinx.coroutines.coroutineScope { val k = 100f / speed; fun t(ms: Int, wait: Int): TweenSpec<Float> { return tween((ms * k).toInt(), (wait * k).toInt(), soft) }
        if (calm) { listOf(sign, number, glow).forEach { it.snapTo(1f) }; body.animateTo(1f, tween(200)) } else { launch { body.animateTo(1f, t(700, 0)) }; launch { sign.animateTo(1f, t(520, 380)) }; launch { number.animateTo(1f, t(560, 560)) }; launch { glow.animateTo(1f, t(900, 760)) } } }
    suspend fun leave(speed: Int, calm: Boolean) = kotlinx.coroutines.coroutineScope { val k = 100f / speed; if (calm) body.animateTo(0f, tween(180)) else { launch { glow.animateTo(0f, tween((280 * k).toInt())) }; body.animateTo(0f, tween((420 * k).toInt(), (100 * k).toInt(), FastOutLinearInEasing)) } }
    suspend fun zero() { body.snapTo(0f); sign.snapTo(0f); number.snapTo(0f); glow.snapTo(0f) } }

/** The ring over the dark or locked screen. [dark]: the screen was off, so nothing of the lock shows behind it. */
class ChargeWindow(private val service: Context, private val dark: Boolean, /** The screen is off; Android is asked to light it. */ private val wakes: Boolean, private val ended: (untouched: Boolean) -> Unit) {
    private var touched = false
    private val life = OverOwner(); private val windows = service.getSystemService(WindowManager::class.java); private var view: View? = null; private var out by mutableStateOf(false)
    /** Goes with its movement. Asked twice it still goes once. */
    fun leave() { out = true }
    fun gone() { val v = view ?: return; view = null; runCatching { windows.removeViewImmediate(v) }; life.end(); if (!Over.home && !Over.busy && !FarIsle.on) CinematicPerformanceEngine.close(); ended(wakes && !touched) }
    fun show(): Boolean { val first = runBlocking { runCatching { service.store.data.first() }.getOrNull() } ?: return false; val look = ChargeLook.decode(first[CHARGE].orEmpty())
        CinematicPerformanceEngine.start(service.applicationContext); CinematicPerformanceEngine.open()
        val v = object : android.widget.FrameLayout(service) { override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean { touched = true; return false } }; v.setViewTreeLifecycleOwner(life); v.setViewTreeSavedStateRegistryOwner(life)
        v.addView(ComposeView(service).apply { setContent { CompositionLocalProvider(LocalContext provides service) { FarTheme(service, first, {}) { _, _ -> Face(look) } } } })
        @Suppress("DEPRECATION") val flags = (if (wakes) WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else 0) or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val at = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, android.graphics.PixelFormat.TRANSLUCENT); at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (android.os.Build.VERSION.SDK_INT >= 30) at.fitInsetsTypes = 0
        view = v; if (runCatching { windows.addView(v, at) }.isFailure) { view = null; life.end(); return false }; return true }
    @Composable
    private fun Face(l: ChargeLook) { val s = remember { ChargeStage() }; val calm = LocalMoves.current.still || LocalPerf.current.reducedMotion; val part = CinematicPerformanceEngine.signs.battery
        LaunchedEffect(Unit) { s.enter(l.speed, calm); delay(l.stay * 1000L); out = true }
        LaunchedEffect(out) { if (out) { s.leave(l.speed, calm); view?.post { gone() } } }
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = s.body.value }.background(if (dark) Color.Black else Color(0x4D000000)), Alignment.Center) { val size = minOf(maxWidth, maxHeight) * if (maxWidth > maxHeight) .52f else .62f
            if (part in 0..100) Box(Modifier.graphicsLayer { val k = .84f + .16f * s.body.value; scaleX = k; scaleY = k }) { ChargeCircle(l, part, size, { s.glow.value }, { s.sign.value }, { s.number.value }, !calm) } } }
}

private val RING = listOf(0xFF4F7DF9, 0xFF9A62F2, 0xFF2FC9E6, 0xFFEC4B4B, 0xFF2FC46B, 0xFFFF8F2B, 0xFFF5F5F7, 0xFFF25FA8).map { it.toInt() }
@Composable
fun ChargePage(h: SetHost) { val c = LocalContext.current; val scope = rememberCoroutineScope(); val saved = Charging.look; var l by remember(saved) { mutableStateOf(saved) }; val t = tintOf(Tone.FOLLOW); val stage = remember { ChargeStage() }; var plays by remember { mutableIntStateOf(0) }; val calm = LocalMoves.current.still
    fun save(n: ChargeLook) { l = n; h.charge(n) }
    LaunchedEffect(plays) { stage.zero(); stage.enter(l.speed, calm) }
    val part = CinematicPerformanceEngine.signs.battery.takeIf { it in 0..100 } ?: 0
    SetGroup(say("Preview", "Pratonton"), SetKind.OWN, say("The number is the battery of this tablet now.", "Nombor ini ialah bateri tablet ini sekarang.")) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(300.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF08070B)), Alignment.Center) { Box(Modifier.graphicsLayer { val v = stage.body.value; alpha = v; scaleX = .84f + .16f * v; scaleY = scaleX }) { ChargeCircle(l, part, 250.dp, { stage.glow.value }, { stage.sign.value }, { stage.number.value }, !calm) } }
        PanelRow(say("Play the entrance", "Mainkan animasi masuk"), "", end = { LineIcon("restore", t.soft, 18.dp) }) { plays++ } }
    SetGroup(say("Colour", "Warna"), SetKind.OWN, say("Your own colour stays when the theme changes. The Live Island uses it too.", "Warna sendiri kekal bila tema ditukar. Live Island pun guna warna ini.")) {
        PanelChoice(say("Mode", "Mod"), listOf(say("As the theme", "Auto ikut tema"), say("Own colour", "Warna sendiri"), say("Gradient", "Gradien")), l.mode) { save(l.copy(mode = it)) }
        if (l.mode > 0) { Say(say("First colour", "Warna utama"), 14, t.soft, Modifier.padding(top = 8.dp)); Box(Modifier.padding(vertical = 8.dp)) { Colours(RING, l.one) { save(l.copy(one = it)) } } }
        if (l.mode == 2) { Say(say("Second colour", "Warna kedua"), 14, t.soft, Modifier.padding(top = 8.dp)); Box(Modifier.padding(vertical = 8.dp)) { Colours(RING, l.two) { save(l.copy(two = it)) } }; SetSlider(say("Direction", "Arah gradien"), l.dir, 0..360, "°") { save(l.copy(dir = it)) } } }
    SetGroup(say("Ring", "Gelang"), SetKind.OWN) { SetSlider(say("Glow", "Cahaya"), l.glow, 0..100) { save(l.copy(glow = it)) }; SetSlider(say("Thickness", "Tebal gelang"), l.thick, 10..100) { save(l.copy(thick = it)) }; SetSlider(say("Speed of the animation", "Kelajuan animasi"), l.speed, 50..180) { save(l.copy(speed = it)) } }
    SetGroup(say("When it shows", "Bila ia keluar"), SetKind.OWN, say("While you use the tablet only the Live Island shows the charger. The tablet's own charging picture cannot be switched off by an ordinary app: choose a wait that is long enough for it to end.", "Semasa tablet digunakan, hanya Live Island yang papar pengecas. Animasi mengecas asal tablet tidak boleh dimatikan oleh app biasa: pilih masa tunggu yang cukup sampai ia habis.")) {
        PanelSwitch(say("On the lock screen and with the screen off", "Pada skrin kunci dan bila skrin padam"), if (EdgeGuard.enabled(c)) "" else say("Needs CinematicOS in Accessibility", "Perlukan CinematicOS dalam Kebolehcapaian"), l.on) { save(l.copy(on = it)) }
        if (l.on) { SetSlider(say("Wait for the tablet's own animation", "Tunggu animasi asal tablet"), l.wait, 0..8, " s") { save(l.copy(wait = it)) }; SetSlider(say("Stays for", "Kekal selama"), l.stay, 2..15, " s") { save(l.copy(stay = it)) } }
        PanelRow("Live Island", say("Small ring while the tablet is in use", "Gelang kecil semasa tablet digunakan")) { h.go("island") } }
    SetGroup { ResetRow(say("The charging animation as at first.", "Animasi mengecas seperti asal.")) { save(ChargeLook()) } }
}
