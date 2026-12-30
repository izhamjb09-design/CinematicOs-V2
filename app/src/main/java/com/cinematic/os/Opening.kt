package com.cinematic.os

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/*
 * The opening of CinematicOS. It belongs to the launcher and plays after the tablet has started and Android shows its Home app; the start picture and the lock of
 * HarmonyOS stay as they are. Everything is drawn from the colours of the theme that is on, with the same times as in the approved film.
 */

enum class Act { NONE, /** The start page covers Home until the tablet is ready, or until its button is pressed */ READY, LONG, /** The first picture of the greeting lies ready while the screen is still dark */ DARK, /** Clock and arrow wait for a press */ HOLD, BACK }
object Opening {
    var act by mutableStateOf(Act.NONE); private set
    /** Seconds since the film began. Read only while drawing. */
    var t by mutableFloatStateOf(0f)
    var config by mutableStateOf(OpenConfig()); private set
    private var offAt = 0L; private var onAt = 0L; private var freeAt = 0L; private var ear: BroadcastReceiver? = null; private var player: MediaPlayer? = null
    private val hand = Handler(Looper.getMainLooper())
    /** Ground, accent and brightness of the page in front, so that the lock screen of the launcher can show the very first picture of the greeting. */
    var paint: Triple<Color, Color, Boolean>? = null
    /** Set by the launcher: whether it may lie in front of the tablet's own lock. Only used on a tablet without PIN, pattern or password. */
    var over: ((Boolean) -> Unit)? = null
    /** Set by the lock screen of the launcher while it stands there: it makes room for the greeting in the dark. */
    var lock: (() -> Unit)? = null
    /** Set by the launcher: the screen woke while it was in front already. */
    var woke: (() -> Unit)? = null
    /** The screen has been dark long enough for a greeting. */
    fun greets() = !plain && config.lock && offAt > 0L && (if (onAt > offAt) onAt else SystemClock.elapsedRealtime()) - offAt >= config.minutes * 60_000L
    /** With the Normal Home there is no film, no start page and no greeting. */
    private var plain = false
    fun plain(c: Context, on: Boolean) { if (on != plain) { plain = on; kept(c).edit().putBoolean("plain", on).apply(); if (on && act != Act.NONE) end() } }
    private fun kept(c: Context) = c.applicationContext.getSharedPreferences("opening", Context.MODE_PRIVATE)
    fun save(c: Context, next: OpenConfig) { config = next; kept(c).edit().putString("config", next.encode()).apply() }
    private fun boots(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)
    private val due = AlarmManager.OnAlarmListener { if (config.lock && offAt > 0L) { if (act == Act.NONE) { t = 0f; act = Act.DARK }; over?.invoke(true); lock?.invoke() } }

    /** Called once when the launcher is made. A start of the tablet that has not been greeted yet brings the opening. */
    fun start(c: Context) { val app = c.applicationContext; config = OpenConfig.decode(kept(c).getString("config", "").orEmpty()); offAt = kept(c).getLong("off", 0L).takeIf { it <= SystemClock.elapsedRealtime() } ?: 0L
        plain = kept(c).getBoolean("plain", false)
        if (!plain && config.boot && kept(c).getInt("boots", -1) != boots(c)) { offAt = 0L; act = Act.READY; tune(app, true) }
        if (ear == null) { ear = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { val now = SystemClock.elapsedRealtime(); val alarm = app.getSystemService(AlarmManager::class.java)
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { if (offAt == 0L || onAt == 0L || !app.getSystemService(KeyguardManager::class.java).isKeyguardLocked) offAt = now /* Else it lit up without being opened: the time goes on */; onAt = 0L; freeAt = 0L; kept(app).edit().putLong("off", offAt).apply(); if (act == Act.LONG || act == Act.BACK || act == Act.DARK) end(); over?.invoke(false)
                    // One alarm for each time the screen goes dark; nothing runs while it waits
                    if (config.lock) runCatching { alarm.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, offAt + config.minutes * 60_000L, "opening", due, hand) } }
                Intent.ACTION_SCREEN_ON -> { onAt = now; freeAt = now; runCatching { alarm.cancel(due) }; woke?.invoke() }
                else -> freeAt = now } } }
            app.registerReceiver(ear, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) }) } }
    /** The launcher is in front again. Only the moment after the screen woke counts, not a later return from an app. */
    fun back(c: Context) { val off = offAt; if (off == 0L || act != Act.NONE && act != Act.DARK || !c.getSystemService(PowerManager::class.java).isInteractive) return; val now = SystemClock.elapsedRealtime()
        val fresh = freeAt == 0L || now - freeAt < 20_000; val long = greets(); offAt = 0L; kept(c).edit().putLong("off", 0L).apply()
        if (long && fresh) { if (config.tap) hold(c) else play(c, Act.BACK); Snapshot.sendApplyNotifications() } else if (act == Act.DARK) end() }
    fun play(c: Context, next: Act) { if (next == Act.LONG) kept(c).edit().putInt("boots", boots(c)).apply(); t = 0f; act = next; if (next == Act.LONG || next == Act.BACK) sound(c, next == Act.LONG) }
    fun hold(c: Context) { t = 0f; act = Act.HOLD; tune(c, false) }
    fun ready(c: Context) { t = 0f; act = Act.READY; tune(c, true) }
    fun end() { act = Act.NONE; hush() }
    /** In without the film, for the Home key and Back. */
    fun leave(c: Context) { if (act == Act.READY) kept(c).edit().putInt("boots", boots(c)).apply(); end() }
    /** Everything about the sound happens here: loading it took the drawing thread long enough to lose pictures. */
    private val band = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var ready: Pair<String, MediaPlayer>? = null
    fun hush() { band.execute { stop() } }
    private fun stop() { player?.let { runCatching { it.stop() }; it.release() }; player = null; ready?.second?.release(); ready = null }
    private fun own(long: Boolean) = if (long) config.own else config.ownBack
    private fun made(c: Context, long: Boolean, file: Boolean): MediaPlayer? { val p = MediaPlayer(); val how = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        return runCatching { p.setAudioAttributes(how); if (file) p.setDataSource(c.applicationContext, Uri.parse(own(long))) else c.resources.openRawResourceFd(if (long) R.raw.opening else R.raw.welcome).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }; p.prepare(); p }.onFailure { android.util.Log.w("CineOpening", "sound: $it"); p.release() }.getOrNull() }
    /** Loads the sound while the logo waits, so that it comes with the first picture. */
    private fun tune(c: Context, long: Boolean) { val app = c.applicationContext; band.execute { if (config.sound && ready == null) ((if (own(long).isNotEmpty()) made(app, long, true) else null) ?: made(app, long, false))?.let { ready = "$long${own(long)}" to it } } }
    /** Whether the tablet plays media at no volume at all, which no app may talk over. */
    fun mute(c: Context) = c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    /**
     * Played as media, so it is heard with the volume that films and songs have. As a system sound it was silent on a tablet whose ring volume is off.
     * It stays quiet while another app plays. False when the chosen file cannot be played; the built-in sound is heard then.
     */
    fun sound(c: Context, long: Boolean, test: Boolean = false): Boolean { val app = c.applicationContext
        val work = java.util.concurrent.Callable { val kept = ready?.takeIf { !test && it.first == "$long${own(long)}" }?.second; if (kept != null) ready = null; stop()
            if (!test && (!config.sound || app.getSystemService(AudioManager::class.java).isMusicActive)) { kept?.release(); return@Callable true }
            val mine = if (kept == null && own(long).isNotEmpty()) made(app, long, true) else null; val p = kept ?: mine ?: made(app, long, false); val v = config.loud / 100f; player = p
            p?.let { it.setOnCompletionListener { x -> band.execute { if (player === x) { player = null; x.release() } } }; runCatching { it.setVolume(v * v, v * v); it.start() } }
            android.util.Log.i("CineOpening", "sound long=$long kept=${kept != null} own=${mine != null} volume=${config.loud}"); own(long).isEmpty() || kept != null || mine != null }
        val done = band.submit(work); return if (test) done.get() else true }
}

/** The colours of one moment, taken from the theme that is on. */
private class Hues(val ground: Color, val accent: Color, val light: Boolean, val skin: Skin) {
    val dark = if (light) lerp(ground, Color.White, .3f) else if (skin == Skin.NOTHING) Color.Black else lerp(ground, Color.Black, .74f); val ink = if (light) Color(0xFF171B26) else Color.White
    val glow = if (light) Color(0xFF4678D2).takeIf { skin != Skin.NOTHING } ?: accent else lerp(accent, ground, .2f); val second = if (skin == Skin.NOTHING) Color(0xFF5A5A5A) else if (light) Color(0xFF7869C8) else lerp(lerp(accent, Color(accent.blue, accent.red, accent.green), .45f), ground, .4f)
    val pale = lerp(accent, Color.White, if (light) .8f else .55f)
}
@Composable
private fun rememberHues(): Hues { val s = MaterialTheme.colorScheme; val top = LocalThemeTop.current; val skin = LocalLook.current.skin; return remember(s.primary, top, s.background, skin) { Hues(top, s.primary, s.background.luminance() > .5f, skin) } }

/** Runs the clock of the film, and gives up at once when movement is not wanted. */
@Composable
fun OpeningClock(calm: Boolean) { val act = Opening.act; val c = LocalContext.current; val top = LocalThemeTop.current; val s = MaterialTheme.colorScheme; SideEffect { Opening.paint = Triple(top, s.primary, s.background.luminance() > .5f) }
    LaunchedEffect(act) { if (act == Act.LONG || act == Act.BACK) { if (calm) { Opening.end(); return@LaunchedEffect }; var last = 0L; var k = 0f; val end = if (act == Act.LONG) Curve.LONG else Curve.SHORT
        // A picture that takes long, such as the first one of Home, makes the film wait for it instead of jumping past what follows
        while (true) { withFrameNanos { n -> if (last > 0L) k += ((n - last) / 1e9f).coerceAtMost(.05f); last = n }; if (k >= end) break; Opening.t = k }; Opening.end() } }
    BackHandler(act != Act.NONE) { Opening.leave(c) } }

/** A picture of its own on the graphics chip: what lies in it is drawn once, and then only moved. */
private fun Modifier.sheet(move: GraphicsLayerScope.() -> Unit = {}) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; move() }
/** Home itself: it comes out of the depth at the end of the long film. While something lies over it, it is not drawn at all. */
@Composable
fun Modifier.openingHome(): Modifier { val act = Opening.act; var loaded by remember { mutableStateOf(false) }
    // Under the start page it is drawn once, so that everything is loaded when it has to appear
    LaunchedEffect(act) { if (act == Act.READY) { kotlinx.coroutines.delay(1800); loaded = true } }
    return graphicsLayer { when (Opening.act) {
        Act.NONE -> {}
        Act.READY -> if (loaded) alpha = 0f
        Act.DARK, Act.HOLD -> alpha = 0f
        Act.BACK -> if (Opening.t < 1.1f) alpha = 0f
        Act.LONG -> { val h = Curve.part(Opening.t - .35f, 6.15f, 7.15f); val e = Curve.inOut(h); if (h <= 0f) alpha = 0f else { compositingStrategy = CompositingStrategy.Offscreen; val s = Curve.mix(.1f, 1f, e); scaleX = s; scaleY = s; translationY = Curve.mix(size.height * .1f, 0f, e); alpha = Curve.part(h, 0f, .18f); if (e < 1f) { clip = true; shape = RoundedCornerShape((40 * (1f - e) / maxOf(s, .3f)).dp) } } } } } }

/** A hole that opens like a pupil. A round outline is cut by the graphics chip itself; a path would need a mask as large as the screen. */
private class Pupil(val r: Float) : Shape { override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) = Outline.Rounded(androidx.compose.ui.geometry.RoundRect(size.width / 2 - r, size.height / 2 - r, size.width / 2 + r, size.height / 2 + r, CornerRadius(r))) }
/** One letter as a finished white picture. Letters that turn and grow would otherwise be made anew from their outlines in every frame. */
private class Glyph(val picture: ImageBitmap, val wide: Int, val high: Int)
private const val EDGE = 6
@Composable
private fun rememberGlyphs(text: String, size: Float, tight: Boolean): List<Glyph> { val measure = rememberTextMeasurer(); val font = CinematicThemeEngine.dots ?: rememberFont("Inter", 640); val d = LocalDensity.current
    return remember(text, font, size) { text.map { ch -> val l = measure.measure(ch.toString(), TextStyle(fontFamily = font, fontSize = with(d) { size.toSp() }, fontWeight = FontWeight.SemiBold, letterSpacing = if (tight) 0.sp else androidx.compose.ui.unit.TextUnit.Unspecified)); val w = l.size.width + 2 * EDGE; val h = l.size.height + 2 * EDGE
        val b = ImageBitmap(w, h); androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(d, androidx.compose.ui.unit.LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) { drawText(l, Color.White, Offset(EDGE.toFloat(), EDGE.toFloat())) }; b.asAndroidBitmap().prepareToDraw(); Glyph(b, l.size.width, l.size.height) } } }
private fun DrawScope.glyph(g: Glyph, at: Offset, c: Color) = drawImage(g.picture, Offset(at.x - EDGE, at.y - EDGE), alpha = c.alpha, colorFilter = ColorFilter.tint(c.copy(alpha = 1f)))
/** A soft light, drawn once at a moderate size and then only moved, grown and dimmed. [place] gives x, y, radius and strength. */
@Composable
private fun Light(c: Color, u: Float, place: () -> FloatArray) { val d = LocalDensity.current; val r = 330 * u; Canvas(Modifier.size(with(d) { (2 * r).toDp() }).sheet { val p = place(); translationX = p[0] - r; translationY = p[1] - r; scaleX = p[2] / r; scaleY = scaleX; alpha = p[3].coerceIn(0f, 1f) }) { glow(c, center.x, center.y, size.width / 2, 1f) } }

/** Everything that lies behind Home. It is made ready under the start page, so nothing has to be built when the film begins. */
@Composable
fun OpeningScene() { val act = Opening.act; if (act != Act.LONG && act != Act.READY) return; val hues = rememberHues(); val look = LocalLook.current; val home = if (isRoom(look.home)) roomSoft(look.bed) else rememberSoft(look.home, Color.Transparent)
    BoxWithConstraints(Modifier.fillMaxSize()) { val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val u = minOf(w / 1920f, h / 1200f); val letters = rememberGlyphs("CinematicOS", 118 * u, true)
        fun hole() = Curve.part(Opening.t, .08f, .62f)
        fun wide(k: Float) = maxOf(w, h) * .62f * k * k * (.35f + .65f * k) + (if (k > 0f) 60 * u * minOf(1f, k * 8f) else 0f)
        // The start page, and in its middle the scene, which opens like a pupil
        Canvas(Modifier.fillMaxSize().sheet { if (hole() >= 1f) alpha = 0f }) { themePaper(hues.ground, hues.accent, hues.light); if (Opening.config.tap) logoButton(hues, 1f, 0f, 1f) }
        Box(Modifier.fillMaxSize().graphicsLayer { val k = hole(); if (k < 1f) { clip = true; shape = Pupil(maxOf(1f, wide(k))) } }) {
            if (hues.skin == Skin.NOTHING) Canvas(Modifier.fillMaxSize().sheet()) { ground(hues) } else Box(Modifier.fillMaxSize().background(hues.dark))
            val x0 = w / 2 - 960 * u; val y0 = h / 2 - 600 * u; val part = if (hues.skin == Skin.NOTHING) .35f else 1f
            fun both(first: Boolean): FloatArray { val t = Opening.t - .35f; val s = Curve.out(Curve.part(t, .45f, 1.4f)); val g = Curve.inOut(Curve.part(t, 1.3f, 2.8f)); val end = 1f - Curve.part(t, 6.15f, 7.15f); val breath = 1f + .12f * sin(t * 2.6f)
                return if (first) floatArrayOf(x0 + (Curve.mix(960f, 540f, g) + 60 * sin(t * 1.5f) * g) * u, y0 + Curve.mix(560f, 840f, g) * u, Curve.mix(120f, 700f, s) * breath * u, .44f * s * end * part) else floatArrayOf(x0 + (Curve.mix(960f, 1470f, g) - 60 * sin(t * 1.3f) * g) * u, y0 + Curve.mix(560f, 250f, g) * u, Curve.mix(80f, 640f, s) * breath * u, .36f * Curve.part(t, 1f, 2f) * end * part) }
            Light(hues.glow, u) { both(true) }; Light(hues.second, u) { both(false) }
            if (home != null) Canvas(Modifier.fillMaxSize().graphicsLayer { val t = Opening.t - .35f; alpha = .55f * Curve.part(t, 4.4f, 5.5f) * (1f - Curve.part(t, 7.0f, 7.2f)); compositingStrategy = CompositingStrategy.ModulateAlpha }) { val k = maxOf(size.width / home.width, size.height / home.height); val iw = (home.width * k).toInt(); val ih = (home.height * k).toInt(); drawImage(home, dstOffset = IntOffset(((size.width - iw) / 2).toInt(), ((size.height - ih) / 2).toInt()), dstSize = IntSize(iw, ih)) }
            Canvas(Modifier.fillMaxSize()) { logo(hues, letters, Opening.t - .35f, u) } }
        Pages(u)
        Canvas(Modifier.fillMaxSize()) { val k = hole(); if (k > 0f && k < 1f) drawCircle(hues.accent.copy(alpha = .8f * (1f - k)), wide(k), style = Stroke(5 * u)) }
    } }

private fun DrawScope.ground(c: Hues) { drawRect(c.dark); if (c.skin == Skin.NOTHING) skinPaper("dots", c.light) }
private fun DrawScope.glow(c: Color, x: Float, y: Float, r: Float, a: Float) { if (a <= .003f || r < 1f) return; val o = Offset(x, y); drawCircle(Brush.radialGradient(0f to c.copy(alpha = a), .45f to c.copy(alpha = a * .35f), 1f to c.copy(alpha = 0f), center = o, radius = r), r, o) }
/** The mark: a lens in the form of a C, and the light that comes out of it. [draw] how much of the C is there, [turn] in degrees, [light] how far the beam reaches. */
fun DrawScope.cinemaMark(side: Float, ink: Color, near: Color, far: Color, draw: Float, turn: Float, light: Float, mirror: Boolean = false) { val k = side / 100f * .86f; val o = center
    fun at(x: Float, y: Float) = Offset(o.x + (x - 50f) * k * (if (mirror) -1 else 1) - k, o.y + (y - 50f) * k)
    if (draw > 0f) { val m = at(46f, 50f); val r = 29 * k; withTransform({ rotate(turn, m); if (mirror) scale(-1f, 1f, m) }) { drawArc(ink, -46f, -268f * draw, false, Offset(m.x - r, m.y - r), Size(2 * r, 2 * r), style = Stroke(10 * k, cap = StrokeCap.Round)) } }
    if (light > 0f) { val x = 42 + 44 * light; val y = 14 * minOf(1f, light) + 0f; val p = Path().apply { val a = at(42f, 47.5f); moveTo(a.x, a.y); at(x, 50f - y).let { lineTo(it.x, it.y) }; at(x, 50f + y).let { lineTo(it.x, it.y) }; at(42f, 52.5f).let { lineTo(it.x, it.y) }; close() }
        val b = Brush.linearGradient(listOf(near, far), at(42f, 50f), at(90f, 50f)); drawPath(p, b); drawPath(p, b, style = Stroke(5 * k, join = StrokeJoin.Round)) } }

private fun DrawScope.logo(c: Hues, letters: List<Glyph>, t: Float, u: Float) { if (t <= .1f || t > 5.1f) return; val x0 = center.x - 960 * u; val y0 = center.y - 600 * u; val n = letters.size; val wide = letters.map { it.wide / u }; val word = wide.sum(); val mids = FloatArray(n); var run = 0f; for (i in 0 until n) { mids[i] = run + wide[i] / 2; run += wide[i] }
    val f = Curve.part(t, .12f, .55f); val la = t - .55f; val y1 = if (la > 0f) 505f else Curve.mix(-300f, 505f, f * f * (.3f + .7f * f)); val sq = if (la > 0f) exp(-6.5f * la) * sin(la * 23f) * .24f else 0f; val fast = if (f > 0f && f < 1f) f else 0f
    val total = 234f + word; val left = 960 - total / 2; val go = Curve.spring(t - 1.5f, .6f, 8f); val home = Curve.inOut(Curve.part(t, 3.72f, 4.35f)); val xT = Curve.mix(Curve.mix(865f, left, go), 865f, home)
    // Trail of light behind the falling tile
    val tr = fast * .9f + if (la > 0f) .9f * (1f - Curve.part(la, 0f, .22f)) else 0f; if (tr > 0f) { val a = Offset(x0 + 905 * u, y0 + (y1 - 560) * u); drawRoundRect(Brush.verticalGradient(0f to Color.Transparent, .8f to c.accent.copy(alpha = .4f * tr), 1f to c.pale.copy(alpha = .6f * tr), startY = a.y, endY = a.y + 620 * u), a, Size(110 * u, 620 * u), CornerRadius(55 * u)) }
    // Rings where it lands; circles in Nothing OS
    for (i in 0..2) { val p = Curve.part(t, .55f + i * .13f, 1.45f + i * .16f); if (p <= 0f || p >= 1f) continue; val s = 190 * u * Curve.mix(1f, 3.6f + i * .9f, Curve.out(p)); val a = .6f * Math.pow((1f - p).toDouble(), 1.8).toFloat() * (1f - i * .22f); val o = Offset(x0 + 960 * u, y0 + 600 * u)
        if (c.skin == Skin.NOTHING) drawCircle(c.ink.copy(alpha = a), s / 2, o, style = Stroke(2.5f * u)) else drawRoundRect(c.accent.copy(alpha = a), Offset(o.x - s / 2, o.y - s / 2), Size(s, s), CornerRadius(s * .28f), style = Stroke(2.5f * u)) }
    // The beam that carries the name
    val on = Curve.part(t, 1.5f, 1.78f) * (1f - Curve.part(t, 2.35f, 2.95f)) + .55f * Curve.part(t, 3.66f, 3.84f) * (1f - Curve.part(t, 4.12f, 4.4f))
    if (on > 0f) { val a = Offset(x0 + (xT + 140) * u, y0 + 600 * u); val len = 1080 * u * if (t < 3f) Curve.out(Curve.part(t, 1.48f, 2f)) else 1f - .75f * Curve.inOut(Curve.part(t, 3.8f, 4.4f)); val e = 26 * u; val b = 260 * u * (.86f + .056f * sin(t * 9f)); if (len > 1f) drawPath(Path().apply { moveTo(a.x, a.y - e); lineTo(a.x + len, a.y - b * len / (1080 * u)); lineTo(a.x + len, a.y + b * len / (1080 * u)); lineTo(a.x, a.y + e); close() }, Brush.horizontalGradient(0f to c.accent.copy(alpha = .6f * on), .45f to c.accent.copy(alpha = .2f * on), .95f to c.accent.copy(alpha = 0f), startX = a.x, endX = a.x + len)) }
    // The letters are thrown out of the tile, a light runs through them, O and S roll, and they are drawn back in
    if (t > 1.55f && t < 4.8f) for (i in 0 until n) { val k = t - (1.6f + i * .062f); if (k <= 0f) continue; val wx = left + 234; val p = (k / .42f).coerceIn(0f, 1f); val s = Curve.spring(k, .55f, 9f); val u2 = t - (2.72f + i * .052f); val hop = if (u2 > 0f && u2 < .42f) sin(PI.toFloat() * u2 / .42f) else 0f; val lit = exp(-((u2 - .16f) / .13f).let { it * it })
        val spread = i * 9f * sin(PI.toFloat() * Curve.part(t, 3.1f, 3.75f)); val roll = if (i >= 9) 2 * PI.toFloat() * Curve.inOut(Curve.part(t, 3.12f + (i - 9) * .1f, 3.62f + (i - 9) * .1f)) else 0f; val q = Curve.part(t, 3.72f + (n - 1 - i) * .035f, 4.08f + (n - 1 - i) * .035f); val e = q * q * (1.6f * q - .6f); if (q >= .88f) continue
        val x = Curve.mix(Curve.mix(left + 95 - (wx + mids[i]), 0f, s), xT + 95 - (wx + mids[i]), e) + spread * (1f - e); val arc = -150 * sin(PI.toFloat() * p * .9f) * (if (i % 2 == 1) 1f else -.75f) * (1f - p * .4f); val y = (if (p < 1f) arc * (1f - p) else 0f) - 44 * hop + (if (i % 2 == 1) -1 else 1) * 70 * sin(PI.toFloat() * q)
        val z = Curve.mix(.25f, 1f, minOf(1.12f, s)) * (1f + .1f * hop) * Curve.mix(1f, .12f, e.coerceIn(0f, 1f)); val turnY = cos(Curve.mix(-115f, 0f, s) * PI.toFloat() / 180f); val tilt = (1f - s) * (if (i % 2 == 1) 26 else -26) + q * (if (i % 2 == 1) -70 else 70)
        val o = Offset(x0 + (wx + mids[i] + x) * u, y0 + (600 + y) * u); val calm = Curve.part(u2, .1f, .4f); val tone = lerp(if (c.light) lerp(c.accent, Color.Black, .25f) else lerp(c.accent, Color.White, .72f), c.ink, calm); val col = lerp(tone, if (c.light) c.accent else Color.White, (lit * .8f).coerceIn(0f, 1f)); val a = (k * 9f).coerceIn(0f, 1f) * (1f - Curve.part(q, .62f, .88f))
        if (lit > .05f && c.skin != Skin.NOTHING) glow(c.accent, o.x, o.y, 90 * u, .34f * lit)
        withTransform({ rotate(tilt, o); scale(z * turnY, z * cos(roll), o) }) { glyph(letters[i], Offset(o.x - letters[i].wide / 2f, o.y - letters[i].high / 2f), col.copy(alpha = a)) } }
    // The tile itself
    val turn = if (t > .8f) 360 * Curve.spring(t - .8f, .72f, 6f) else 0f; val lean = 360 * Curve.inOut(Curve.part(t, 3.72f, 4.5f)) - 15 * exp(-((t - 1.62f) / .12f).let { it * it }) + 7 * exp(-((t - 1.95f) / .14f).let { it * it }); val hop = sin(PI.toFloat() * Curve.part(t, 2.55f, 2.95f)); val dip = if (t > 2.95f) exp(-8 * (t - 2.95f)) * sin((t - 2.95f) * 24f) * .1f else 0f
    var gulp = 0f; for (i in 0 until n) { val q = t - (4.02f + i * .045f); if (q > 0f) gulp += .05f * exp(-11 * q) * sin(minOf(q * 16f, PI.toFloat())) }
    val mor = Curve.inOut(Curve.part(t, 4.45f, 4.98f)); val sc = Curve.mix(1f + gulp * 2.2f, .42f, mor); val stretch = 1f + .45f * sin(PI.toFloat() * mor); val cosY = cos(turn * PI.toFloat() / 180f); val alpha = Curve.part(t, .12f, .2f) * (1f - Curve.part(t, 4.76f, 4.95f)); if (alpha <= 0f) return
    val o = Offset(x0 + (xT + 95) * u, y0 + (y1 + 95 - 46 * hop + sq * 60 + dip * 50) * u); val side = 190 * u
    withTransform({ rotate(lean + hop * -7f, o); scale((1f + sq * .75f - fast * .14f + dip) * sc * stretch * abs(cosY).coerceAtLeast(.02f), (1f - sq + fast * .45f - dip) * sc, o); translate(o.x - center.x, o.y - center.y) }) { tile(c, side, alpha); val dr = Curve.inOut(Curve.part(t, .72f, 1.25f)); val li = if (t > 1.42f) Curve.spring(t - 1.42f, .5f, 13f) else 0f
        cinemaMark(side, Color.White.copy(alpha = alpha), c.pale.copy(alpha = alpha), (if (c.light) lerp(c.accent, Color.White, .6f) else c.accent).copy(alpha = alpha), dr, Curve.mix(-200f, 0f, Curve.out(Curve.part(t, .72f, 1.5f))), li, cosY < 0f) } }
/** The square the mark stands on: glass, solid blue on a light page, black with a thin line in Nothing OS. */
private fun DrawScope.tile(c: Hues, side: Float, a: Float) { val at = Offset(center.x - side / 2, center.y - side / 2); val s = Size(side, side); val r = CornerRadius(side * .28f); val line = side * .009f
    if (c.skin == Skin.NOTHING) { drawRoundRect(Color(0xFF0C0C0C).copy(alpha = a), at, s, r); drawRoundRect(Color.White.copy(alpha = .6f * a), at, s, r, style = Stroke(line * 1.2f)); return }
    if (c.light || c.skin == Skin.ONEUI) drawRoundRect(Brush.linearGradient(listOf(lerp(c.accent, Color.White, .34f), c.accent, lerp(c.accent, Color.Black, if (c.light) 0f else .16f)), at, Offset(at.x + side, at.y + side)), at, s, r, a) else { drawRoundRect(c.dark, at, s, r, alpha = .82f * a); drawRoundRect(Brush.linearGradient(listOf(Color(0x66FFFFFF), Color(0x1FFFFFFF), Color(0x36FFFFFF)), at, Offset(at.x + side, at.y + side)), at, s, r, a) }
    drawRoundRect(Brush.linearGradient(listOf(Color(0xC8FFFFFF), Color(0x40FFFFFF), Color(0x70FFFFFF)), at, Offset(at.x + side, at.y + side)), at, s, r, a, Stroke(line * 1.4f)) }

/** The pages are drawn at this part of their size: they fly by, and six of them have to be kept at once. */
private const val LESS = .6f
private val PAGES = listOf(Triple("Movies", "city", "play"), Triple("Kids", "orbs", "kid"), Triple("Music", "retro", "music"), Triple("Gaming", "planet", "game"), Triple("Apps", "", "apps"), Triple("Settings", "theme", "settings"))
/** The pages of the launcher come out of the depth and pass by. */
@Composable
private fun Pages(u: Float) { val d = LocalDensity.current; val wall = LocalLook.current.wall; val c = rememberHues()
    PAGES.forEachIndexed { i, (name, paper, icon) -> val side = if (i % 2 == 1) 1f else -1f; val lift = floatArrayOf(-250f, 190f, -60f, 260f, -220f, 90f)[i]
        Box(Modifier.fillMaxSize(), Alignment.Center) { Box(Modifier.size(with(d) { (1200 * u * LESS).toDp() }, with(d) { (750 * u * LESS).toDp() }).sheet { val p = Curve.part(Opening.t - .35f, 4.85f + i * .17f, 6.15f + i * .15f); if (p <= 0f || p >= 1f) { alpha = 0f; return@sheet }
            val z = Curve.mix(-5200f, 1120f, Math.pow(p.toDouble(), 1.35).toFloat()); val k = 1500f / (1500f - z); scaleX = k / LESS; scaleY = scaleX; translationX = side * (760 + i % 3 * 90) * k * u; translationY = lift * k * u; rotationY = -side * 24f; rotationZ = side * 2.5f; cameraDistance = 16f * LESS; alpha = (p * 5f).coerceAtMost(1f) * (1f - Curve.part(p, .9f, 1f)) }.clip(RoundedCornerShape(with(d) { (52 * u * LESS).toDp() }))) {
            PaperPicture(paper.ifEmpty { wall }, small = true); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x99000000)))).border(1.5.dp, Color(0x4DFFFFFF), RoundedCornerShape(with(d) { (52 * u * LESS).toDp() })))
            Row(Modifier.align(Alignment.BottomStart).padding(22.dp * LESS), Arrangement.spacedBy(14.dp * LESS), Alignment.CenterVertically) { Box(Modifier.size(54.dp * LESS).clip(CircleShape).background(c.accent), Alignment.Center) { LineIcon(icon, if (c.accent.luminance() > .45f) Color(0xFF10141B) else Color.White, 26.dp * LESS) }; Say(tr(name), 34 * LESS, Color.White, weight = FontWeight.SemiBold) } } } } }

/** The row of tabs that grows out of the mark, tries every tab and goes to its place at the top. */
@Composable
private fun Capsule() { val c = rememberHues(); val icons = listOf("home", "film", "kid", "music", "game", "apps"); val d = LocalDensity.current.density; var last by remember { mutableFloatStateOf(0f) }
    fun lens(v: Float) = if (v < 4.3f) 5 * Curve.inOut(Curve.part(v, 3.1f, 4.3f)) else 5 * (1f - Curve.inOut(Curve.part(v, 4.4f, 5f)))
    BoxWithConstraints(Modifier.fillMaxSize()) { val u = minOf(constraints.maxWidth / 1920f, constraints.maxHeight / 1200f); val mark = CinematicThemeEngine.mark
        Canvas(Modifier.fillMaxSize()) { val v = Opening.t - 2.25f; if (v < 2.6f) return@Canvas; val end = Curve.part(v, 4.25f, 5.25f); val k = Curve.mix(1.5f, 1f, Curve.inOut(end)) * u; val wide = Curve.mix(190 * u, 546 * k, Curve.out(Curve.part(v, 2.7f, 3.25f))); val fly = Curve.inOut(Curve.part(v, 4.45f, 5.2f)); val hh = 70 * k; val x = Curve.mix(center.x - wide / 2, 32 * d, fly); val y = Curve.mix(center.y - 35 * k, 14 * d, fly); val a = Curve.part(v, 2.62f, 2.85f) * (1f - Curve.part(v, 5.2f, 5.38f)); if (a <= 0f) return@Canvas
            val pane = when (c.skin) { Skin.NOTHING -> if (c.light) Color.White else Color(0xFF0E0E0E); Skin.ONEUI -> if (c.light) Color(0xFFF7FAFF) else Color(0xFF1C2742); else -> if (c.light) Color(0xE6E4EAF3) else lerp(Color(0xFF151B2A), c.ground, .3f) }; drawRoundRect(pane.copy(alpha = .9f * a), Offset(x, y), Size(wide, hh), CornerRadius(hh / 2)); drawRoundRect((if (c.light) c.ink else Color.White).copy(alpha = (if (c.skin == Skin.ONEUI) .1f else .34f) * a), Offset(x, y), Size(wide, hh), CornerRadius(hh / 2), style = Stroke(1.4f * u + 1f))
            val st = (546 * k - 16 * k) / 6; val at = lens(v); val quick = abs(lens(v) - lens(v - .033f)); val lw = st * (1f + minOf(.35f, quick * 2.2f)); val lh = (hh - 14 * k) * (1f - minOf(.12f, quick * .6f)); val la = Curve.part(v, 2.85f, 3f) * a; drawRoundRect((mark ?: if (c.light) Color.White else Color.White).copy(alpha = la), Offset(x + 8 * k + st * (at + .5f) - lw / 2, y + (hh - lh) / 2), Size(lw, lh), CornerRadius(lh / 2)) }
        val size = (31 * 1.5f * u / d).dp
        icons.forEachIndexed { i, n -> val under by remember { derivedStateOf { abs(lens(Opening.t - 2.25f) - i) < .5f } }
            Box(Modifier.size(size).sheet { val v = Opening.t - 2.25f; val end = Curve.part(v, 4.25f, 5.25f); val k = Curve.mix(1.5f, 1f, Curve.inOut(end)) * u; val wide = 546 * k; val fly = Curve.inOut(Curve.part(v, 4.45f, 5.2f)); val x = Curve.mix(constraints.maxWidth / 2f - wide / 2, 32 * d, fly); val y = Curve.mix(constraints.maxHeight / 2f - 35 * k, 14 * d, fly); val st = (wide - 16 * k) / 6; val s = k / (1.5f * u); val shown = (Curve.part(v, 2.85f, 3.2f) * 8f - i).coerceIn(0f, 1f)
                translationX = x + 8 * k + st * (i + .5f) - this.size.width / 2; translationY = y + 35 * k - this.size.height / 2; scaleX = s * Curve.mix(.6f, 1f, Curve.out(shown)); scaleY = scaleX; alpha = shown * (1f - Curve.part(v, 5.2f, 5.38f)) }) { LineIcon(n, if (under) (if (mark != null) Color.White else Color(0xFF10141B)) else c.ink, size) } } } }

/** The mark of CinematicOS that waits to be held. [hold]: how much of the press is done, [breath] the calm movement before it, [burst] the light that leaves it at the end. */
private fun DrawScope.logoButton(c: Hues, hold: Float, breath: Float, burst: Float) { val side = 116.dp.toPx(); val o = center; val r = 98.dp.toPx(); val k = Curve.inOut(hold); val calm = c.skin == Skin.NOTHING
    glow(c.glow, o.x, o.y, r * (1.5f + .25f * breath + .9f * k), (if (calm) .16f else .3f) + .38f * k)
    drawCircle(c.ink.copy(alpha = .14f), r, o, style = Stroke(3.dp.toPx())); if (hold <= 0f) drawCircle(c.accent.copy(alpha = .34f * (1f - breath)), r * (1f + .16f * breath), o, style = Stroke(1.6.dp.toPx()))
    if (hold > 0f) { val line = Stroke(5.dp.toPx(), cap = StrokeCap.Round); drawArc(c.accent.copy(alpha = .26f), -90f, 360f * hold, false, Offset(o.x - r, o.y - r), Size(2 * r, 2 * r), style = Stroke(13.dp.toPx(), cap = StrokeCap.Round)); drawArc(if (c.light) c.accent else lerp(c.accent, Color.White, .3f), -90f, 360f * hold, false, Offset(o.x - r, o.y - r), Size(2 * r, 2 * r), style = line)
        val a = (hold * 2 * PI - PI / 2).toFloat(); val tip = Offset(o.x + cos(a) * r, o.y + sin(a) * r); glow(Color.White, tip.x, tip.y, 20.dp.toPx(), .7f); drawCircle(Color.White, 4.5.dp.toPx(), tip) }
    // It gathers itself while it is held, trembles a little near the end, and springs open
    val shake = if (hold > .55f && burst <= 0f) sin(hold * 150f) * (hold - .55f) * 3.2f else 0f; val s = 1f + .025f * breath - .12f * k + .3f * Curve.out(burst)
    withTransform({ rotate(shake, o); scale(s, s, o) }) { tile(c, side, 1f); cinemaMark(side, Color.White, c.pale, if (c.light) lerp(c.accent, Color.White, .6f) else c.accent, 1f, 360f * k, 1f - .7f * sin(PI.toFloat() * minOf(1f, hold)) + .35f * Curve.out(burst)) }
    if (burst > 0f) for (i in 0..1) { val p = (burst * 1.25f - i * .25f).coerceIn(0f, 1f); drawCircle(c.accent.copy(alpha = .75f * (1f - p)), r * (1f + 1.3f * Curve.out(p)), o, style = Stroke((5f - 2f * i).dp.toPx())) } }

/** The logo waits for a long press and answers it before anything opens; let go early and it goes back. [ground]: it stands on a page of its own. */
@Composable
private fun HoldLogo(c: Hues, modifier: Modifier = Modifier.fillMaxSize(), ground: Boolean = false, done: () -> Unit) { val hold = remember { Animatable(0f) }; val burst = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val view = androidx.compose.ui.platform.LocalView.current; val go by rememberUpdatedState(done); var told by remember { mutableStateOf(false) }
    val loop = rememberInfiniteTransition(label = "logo"); val breath by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1700, easing = LinearEasing)), label = "breath")
    suspend fun finish() { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); burst.animateTo(1f, tween(300, easing = LinearEasing)); go() }
    Box(if (ground) modifier.pointerInput(Unit) { detectTapGestures { } } else modifier, Alignment.Center) { if (ground) Canvas(Modifier.fillMaxSize().sheet()) { themePaper(c.ground, c.accent, c.light) }; Canvas(if (ground) Modifier.size(420.dp) else Modifier.fillMaxSize()) { val b = sin(breath * PI.toFloat()); logoButton(c, hold.value, if (hold.value > 0f) 0f else b, burst.value) }
        Box(Modifier.size(210.dp).clip(CircleShape).semantics { contentDescription = say("CinematicOS. Press and hold to open", "CinematicOS. Tekan lama untuk buka"); role = Role.Button; onClick { scope.launch { hold.snapTo(1f); finish() }; true } }.pointerInput(Unit) { detectTapGestures(onPress = { if (burst.value > 0f) return@detectTapGestures
            val run = scope.launch { hold.animateTo(1f, tween(((1f - hold.value) * 900).toInt().coerceAtLeast(1), easing = LinearEasing)); finish() }
            tryAwaitRelease(); if (hold.value < 1f) { run.cancel(); told = true; scope.launch { hold.animateTo(0f, tween(260)) } } }) })
        Say(say("Press and hold", "Tekan lama"), 15, c.ink.copy(alpha = if (told) .95f else .62f), Modifier.offset(y = 136.dp).graphicsLayer { alpha = (1f - hold.value * 3f).coerceIn(0f, 1f) }) } }

/** Everything that lies in front of Home: the button, the lock face, the row of tabs, and the greeting after a long lock. A touch goes past a film that plays. */
@Composable
fun OpeningOver(lock: LockConfig, city: String) { val act = Opening.act; if (act == Act.NONE) return; val context = LocalContext.current; val hues = rememberHues()
    when (act) {
        // The film begins by itself as soon as the launcher is in front, awake and unlocked
        Act.READY -> if (!Opening.config.tap) { val front = androidx.compose.ui.platform.LocalWindowInfo.current; Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { themePaper(hues.ground, hues.accent, hues.light) }
            LaunchedEffect(Unit) { val guard = context.getSystemService(KeyguardManager::class.java); val power = context.getSystemService(PowerManager::class.java); while (!front.isWindowFocused || guard.isKeyguardLocked || !power.isInteractive) kotlinx.coroutines.delay(60); repeat(3) { withFrameNanos { } }; Opening.play(context, Act.LONG) } }
          else HoldLogo(hues, ground = true) { Opening.play(context, Act.LONG) }
        Act.LONG -> Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { Opening.end() } }.semantics { contentDescription = say("Opening. Touch to skip", "Pembukaan. Sentuh untuk langkau") }) { Capsule() }
        else -> Welcome(lock, hues) } }

/** The clock of the lock screen stays, the greeting stands below it, and Home becomes clear behind them. */
@Composable
private fun Welcome(lock: LockConfig, c: Hues) { val look = LocalLook.current; val home = if (isRoom(look.home)) roomSoft(look.bed) else rememberSoft(look.home, Color.Transparent); val text = "Welcome back"
    // A pale clock cannot be read on a light page, so there it takes the ink of the page and keeps everything else
    val face = if (c.light) lock.copy(look = lock.look.copy(ink = c.ink.toArgb(), made = if (lock.look.made == LockInk.GLASS) LockInk.SOLID else lock.look.made)) else lock
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { if (Opening.act == Act.BACK) Opening.end() } }.semantics { contentDescription = text }) { val u = minOf(constraints.maxWidth / 1920f, constraints.maxHeight / 1200f); val wide = maxWidth > maxHeight
        var clock by remember { mutableIntStateOf(0) }; val letters = rememberGlyphs(text, 112 * u, false)
        Canvas(Modifier.fillMaxSize()) { if (Opening.t <= 0f) return@Canvas; val t = Opening.t + 1.35f; val off = 1f - Curve.inOut(Curve.part(t, 2.55f, 3.1f)); if (off > 0f) { if (home != null) { val k = maxOf(size.width / home.width, size.height / home.height) * Curve.mix(1.12f, 1f, Curve.inOut(Curve.part(t, 1.35f, 3.1f))); val iw = (home.width * k).toInt(); val ih = (home.height * k).toInt(); drawImage(home, dstOffset = IntOffset(((size.width - iw) / 2).toInt(), ((size.height - ih) / 2).toInt()), dstSize = IntSize(iw, ih), alpha = off) } else drawRect(c.dark.copy(alpha = off))
            drawRect(c.dark.copy(alpha = off * Curve.mix(if (c.light) .62f else .6f, if (c.light) .4f else 0f, Curve.inOut(Curve.part(t, 1.35f, 2.9f))))) } }
        // The theme's ground goes up
        Canvas(Modifier.fillMaxSize().sheet { val k = Curve.part(Opening.t, 0f, .35f); if (k >= 1f) alpha = 0f else translationY = -size.height * Curve.out(k) }) { themePaper(c.ground, c.accent, c.light) }
        Canvas(Modifier.fillMaxSize()) { val t = Opening.t + 1.35f; if (t <= 1.5f) return@Canvas
            val full = letters.sumOf { it.wide }.toFloat(); var x = center.x - full / 2; letters.forEachIndexed { i, l -> val p = Curve.out(Curve.part(t, 1.5f + i * .032f, 1.95f + i * .032f)); val q = Curve.part(t, 2.25f + i * .012f, 2.45f + i * .012f); val a = p * (1f - q); if (a > 0f) glyph(l, Offset(x, center.y + (96 + Curve.mix(40f, 0f, p) - q * 40) * u - l.high / 2f), c.ink.copy(alpha = a)); x += l.wide } }
        val place = lock.look.place; val at = TransformOrigin(listOf(0f, .5f, 1f)[place % 3], listOf(0f, .5f, 1f)[place / 3])
        Box(Modifier.fillMaxSize().sheet { val t = Opening.t + 1.35f; val m = Curve.inOut(Curve.part(t, 1.3f, 1.85f)); val g = Curve.inOut(Curve.part(t, 2.45f, 3.15f)); val s = Curve.mix(Curve.mix(1f, .72f, m), .1f, g); transformOrigin = at; scaleX = s; scaleY = s; alpha = 1f - Curve.part(t, 2.72f, 2.92f)
            // To the middle above the greeting, then to the clock of the bar
            translationX = Curve.mix((.5f - at.pivotFractionX) * size.width * .3f * m * (if (place % 3 == 1) 0f else 1f), (1f - at.pivotFractionX) * size.width * .8f, g); translationY = Curve.mix((when (place / 3) { 0 -> .11f; 1 -> -.2f; else -> -.44f }) * size.height * m, -at.pivotFractionY * size.height, g) }) { LockTime(face, wide, Modifier.fillMaxSize().padding(horizontal = if (wide) 56.dp else 36.dp).padding(top = 60.dp, bottom = 190.dp)) { clock = it } }
        // The logo stands low in the middle, always clear of the clock: its lower edge is worked out from the clock's own height, and a tall clock makes the logo smaller. It comes softly and goes with the press
        if (Opening.config.tap) { val context = LocalContext.current; val shown by animateFloatAsState(if (Opening.act == Act.HOLD) 1f else 0f, tween(if (Opening.act == Act.HOLD) 320 else 180), label = "arrow")
            if (Opening.act == Act.HOLD || shown > 0f) { val d = LocalDensity.current; val room = maxHeight - 250.dp; val tall = with(d) { clock.toDp() }.coerceAtMost(room); val end = 60.dp + listOf(tall, (room + tall) / 2, room)[place / 3] + lock.look.drop.dp
                // Ring above, words below: 98 dp and 152 dp from the middle
                val fit = ((maxHeight - end - 34.dp) / 250.dp).coerceIn(.62f, 1f); val mid = maxHeight - 152.dp * fit - 22.dp
                if (clock > 0) HoldLogo(c, Modifier.align(Alignment.TopCenter).offset(y = mid - 155.dp).requiredSize(310.dp).graphicsLayer { alpha = shown; val z = (.86f + .14f * shown) * fit; scaleX = z; scaleY = z }) { if (Opening.act == Act.HOLD) Opening.play(context, Act.BACK) } } } } }

/** What the person can choose about the opening, and both films to look at. */
@Composable
fun OpeningPage(h: SetHost) { val c = LocalContext.current; val k = Opening.config; fun save(n: OpenConfig) = Opening.save(c, n)
    @Composable fun pick(done: (String) -> Unit) = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; done(uri.toString()) } }
    fun heard(first: Boolean) { val good = Opening.sound(c, first, true); val text = if (!good) say("That file cannot be played. Choose an mp3, ogg, wav or m4a.", "Fail itu tidak boleh dimainkan. Pilih mp3, ogg, wav atau m4a.") else if (Opening.mute(c)) say("The media volume of the tablet is 0", "Volume media tablet ialah 0") else return; Toast.makeText(c, text, Toast.LENGTH_LONG).show(); if (!good) save(if (first) Opening.config.copy(own = "") else Opening.config.copy(ownBack = "")) }
    val long = pick { save(Opening.config.copy(own = it)); heard(true) }; val short = pick { save(Opening.config.copy(ownBack = it)); heard(false) }; val types = arrayOf("*/*") // Some file apps give mp3 files a type of their own, and would show them greyed out
    SetGroup(say("When it plays", "Bila ia main"), SetKind.OWN, say("No lock screen comes before it. With a PIN, pattern or password the tablet asks for that first; no app may go past it.", "Tiada skrin kunci sebelumnya. Jika ada PIN, corak atau kata laluan, tablet minta itu dahulu; app tidak boleh melangkauinya.")) {
        PanelSwitch(say("After the tablet starts", "Selepas tablet dihidupkan"), say("The opening of CinematicOS", "Pembukaan CinematicOS"), k.boot) { save(k.copy(boot = it)) }
        PanelSwitch(say("After a long lock", "Selepas kunci lama"), say("Welcome back, with the clock of the lock screen", "Welcome back, dengan jam skrin kunci"), k.lock) { save(k.copy(lock = it)) }
        if (k.boot || k.lock) PanelSwitch(say("Wait for the logo", "Tunggu logo ditekan"), say("Hold the logo to go on. Off: it goes on by itself", "Tekan lama logo untuk masuk. Tutup: ia terus sendiri"), k.tap) { save(k.copy(tap = it)) }
        if (k.lock) { val all = listOf(1, 5, 10, 30); PanelChoice(say("Screen off for at least", "Skrin mati sekurang-kurangnya"), all.map { say("$it min", "$it minit") }, all.indexOf(k.minutes)) { save(k.copy(minutes = all[it])) } } }
    SetGroup(say("Sound", "Bunyi"), SetKind.OWN, say("Follows the media volume of the tablet. Quiet while music plays.", "Ikut volume media tablet. Senyap ketika muzik dimainkan.")) {
        PanelSwitch(say("Sound of the opening", "Bunyi pembukaan"), "", k.sound) { save(k.copy(sound = it)) }
        if (k.sound) { SetSlider(say("Volume of the opening", "Volume pembukaan"), k.loud, 0..100) { save(k.copy(loud = it)); heard(false) }
            PanelRow(say("Listen: opening", "Dengar: pembukaan"), "", "play") { heard(true) }; PanelRow(say("Listen: welcome back", "Dengar: welcome back"), "", "play") { heard(false) }
            PanelRow(say("Your own sound: opening", "Bunyi sendiri: pembukaan"), if (k.own.isEmpty()) say("Built in. Press to choose a file", "Terbina dalam. Tekan untuk pilih fail") else say("Your file. Press to change", "Fail awak. Tekan untuk tukar")) { runCatching { long.launch(types) } }; PanelRow(say("Your own sound: welcome back", "Bunyi sendiri: welcome back"), if (k.ownBack.isEmpty()) say("Built in. Press to choose a file", "Terbina dalam. Tekan untuk pilih fail") else say("Your file. Press to change", "Fail awak. Tekan untuk tukar")) { runCatching { short.launch(types) } }
            if (k.own.isNotEmpty() || k.ownBack.isNotEmpty()) PanelRow(say("Back to the built-in sounds", "Kembali ke bunyi terbina dalam"), "", "restore") { save(k.copy(own = "", ownBack = "")) } } }
    SetGroup(say("Look at it now", "Lihat sekarang"), SetKind.OWN) { PanelRow(say("Play the opening", "Main pembukaan"), "") { h.go(""); Opening.ready(c) }; PanelRow(say("Play welcome back", "Main welcome back"), "") { h.go(""); if (Opening.config.tap) Opening.hold(c) else Opening.play(c, Act.BACK) } }
    SetGroup { PanelRow(say("Clock of the lock screen", "Jam skrin kunci"), say("The greeting uses the same clock", "Ucapan guna jam yang sama")) { h.go("lockscreen") }; PanelRow(say("OS theme", "Tema OS"), LocalLook.current.skin.title) { h.go("ostheme") } } }
