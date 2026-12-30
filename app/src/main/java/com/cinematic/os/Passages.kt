package com.cinematic.os

import android.app.Activity
import android.app.Notification
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import android.view.PixelCopy
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* Ways in and out: how pages, panels and tabs come and go. Only shifted, turned, scaled and clipped, so nothing is measured again on the way. */

fun wayName(w: Pass) = when (w) { Pass.DOOR -> say("Door", "Pintu"); Pass.SLIDE -> say("Slide", "Luncur"); Pass.ZOOM -> "Zoom"; Pass.DROP -> say("Water drop", "Titisan air"); Pass.FLIP -> say("Flip", "Selak"); Pass.BLUR -> say("Blur", "Kabur"); Pass.CUBE -> say("Cube", "Kiub"); Pass.STACK -> say("Stack", "Susun") }

/** The page while it is on its way. [k] runs from 0, away, to 1, there. [from]: -1 comes from the left, 1 from the right, 0 from above. */
fun GraphicsLayerScope.travel(way: Pass, k: Float, from: Float, start: Offset? = null) { val a = 1f - k; val part = k.coerceIn(0f, 1f); if (a == 0f) return; cameraDistance = 16f
    when (way) {
        Pass.DOOR -> if (from == 0f) { transformOrigin = TransformOrigin(.5f, 0f); rotationX = -72f * a; val s = 1f - .08f * a; scaleX = s; scaleY = s; alpha = (part * 1.7f).coerceAtMost(1f) } else { transformOrigin = TransformOrigin(if (from < 0) 0f else 1f, .5f); rotationY = 58f * a * from; alpha = (part * 1.7f).coerceAtMost(1f) }
        Pass.SLIDE -> { translationX = size.width * .045f * a * from; if (from == 0f) translationY = -size.height * .05f * a; rotationY = -1.6f * a * from; val s = 1f - .018f * a; scaleX = s; scaleY = s; alpha = (part * 1.5f).coerceAtMost(1f) }
        Pass.ZOOM -> { val s = 1f - .3f * a; scaleX = s; scaleY = s; alpha = part }
        Pass.DROP -> {}
        Pass.FLIP -> { rotationY = 88f * a * if (from == 0f) 1f else from; val s = 1f - .12f * a; scaleX = s; scaleY = s; alpha = if (part < .04f) 0f else 1f }
        Pass.BLUR -> { val s = 1f + .1f * a; scaleX = s; scaleY = s; alpha = part; if (android.os.Build.VERSION.SDK_INT >= 31 && a > .02f) renderEffect = BlurEffect(38f * a + .1f, 38f * a + .1f, TileMode.Clamp) }
        Pass.CUBE -> { val f = if (from == 0f) 1f else from; transformOrigin = TransformOrigin(if (f < 0) 1f else 0f, .5f); translationX = size.width * a * f; rotationY = 74f * a * f; alpha = (part * 3f).coerceAtMost(1f) }
        Pass.STACK -> { translationY = size.height * .42f * a; val s = 1f - .1f * a; scaleX = s; scaleY = s; alpha = (part * 1.6f).coerceAtMost(1f) } } }

/** [travel] for any way. The drop is a round opening that is cut while drawing, so it follows every step of the movement. */
fun Modifier.passes(way: Pass, from: Float, start: Offset? = null, k: () -> Float): Modifier = if (way != Pass.DROP) graphicsLayer { travel(way, k(), from, start) } else drawWithContent { val v = k(); if (v >= .999f) drawContent() else if (v > 0f) { val at = start ?: Offset(size.width / 2, 0f); val r = hypot(maxOf(at.x, size.width - at.x), maxOf(at.y, size.height - at.y)) * v; clipPath(Path().apply { addOval(Rect(at, r)) }) { this@drawWithContent.drawContent() } } }

/** Shows [content] while [open], and lets it go the way it came. */
@Composable
fun Passage(open: Boolean, way: Pass, from: Float = 0f, start: Offset? = null, content: @Composable () -> Unit) { val moves = LocalMoves.current; val k = remember { Animatable(if (open) 1f else 0f) }; var here by remember { mutableStateOf(open) }
    if (open && !here) here = true
    LaunchedEffect(open) { if (open) { if (moves.still) k.snapTo(1f) else k.animateTo(1f, if (moves.level == Moving.FULL) spring(.84f, 260f) else tween(170)) } else if (here) { if (moves.still) k.snapTo(0f) else k.animateTo(0f, tween(if (moves.level == Moving.FULL) 230 else 120, easing = FastOutLinearInEasing)); here = false } }
    if (here) Box(Modifier.fillMaxSize().then(if (moves.travels) Modifier.passes(way, from, start) { k.value } else Modifier.graphicsLayer { alpha = k.value.coerceIn(0f, 1f) })) { content() } }

/** How far the page has stepped back: something lies over it, or another app opened. */
object Depth { val step = Animatable(0f); /** Counts how often the person came back from an app */ var back by mutableIntStateOf(0) }
fun Modifier.standsBack(on: Boolean) = if (!on) this else graphicsLayer { val s = Depth.step.value; if (s != 0f) { val z = 1f - .07f * s; scaleX = z; scaleY = z } }

// ---- A new look spreads from the finger ----

class Spread(val old: ImageBitmap, val at: Offset)
fun shot(a: Activity, scale: Float, done: (ImageBitmap?) -> Unit) { val v = a.window.decorView; if (v.width == 0 || !v.isAttachedToWindow) return done(null); val b = runCatching { Bitmap.createBitmap((v.width * scale).toInt(), (v.height * scale).toInt(), Bitmap.Config.ARGB_8888) }.getOrNull() ?: return done(null)
    runCatching { PixelCopy.request(a.window, b, { r -> done(if (r == PixelCopy.SUCCESS) b.asImageBitmap() else null) }, Handler(Looper.getMainLooper())) }.onFailure { done(null) } }
/** The old picture stays on top and opens like a pupil, from where the finger was. */
@Composable
fun SpreadLayer(s: Spread?, done: () -> Unit) { if (s == null) return; val k = remember(s) { Animatable(0f) }; val end by rememberUpdatedState(done); LaunchedEffect(s) { delay(40); k.animateTo(1f, tween(620, easing = FastOutSlowInEasing)); end() }
    Canvas(Modifier.fillMaxSize()) { val far = hypot(maxOf(s.at.x, size.width - s.at.x), maxOf(s.at.y, size.height - s.at.y)); val r = far * k.value; val hole = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(s.at, r)) }
        clipPath(hole) { drawImage(s.old, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
        if (r > 1f && k.value < 1f) drawCircle(Color.White.copy(alpha = .4f * (1f - k.value)), r, s.at, style = Stroke(3.dp.toPx())) } }
/** A soft beam that crosses once with every new page. */
@Composable
fun Beam(key: Any, on: Boolean) { val k = remember { Animatable(1f) }; var first by remember { mutableStateOf(true) }; LaunchedEffect(key) { if (first) { first = false; return@LaunchedEffect }; if (on) { k.snapTo(0f); k.animateTo(1f, tween(760, easing = LinearOutSlowInEasing)) } }
    Canvas(Modifier.fillMaxSize()) { val v = k.value; if (v >= 1f) return@Canvas; val w = size.width * .34f; val x = -w + (size.width + 2 * w) * v; val c = Color.White.copy(alpha = .06f * (1f - v)); drawRect(Brush.linearGradient(listOf(Color.Transparent, c, Color.Transparent), Offset(x - w / 2, 0f), Offset(x + w / 2, size.height * .22f))) } }
/** Rings that run outwards when something is switched on, inwards when it goes off. */
@Composable
fun PowerRing(on: Boolean, color: Color, modifier: Modifier) { val k = remember { Animatable(1f) }; var was by remember { mutableStateOf(on) }; val moves = LocalMoves.current; LaunchedEffect(on) { if (was != on) { was = on; if (moves.travels) { k.snapTo(0f); k.animateTo(1f, tween(780, easing = LinearOutSlowInEasing)) } } }
    Canvas(modifier) { val v = k.value; if (v >= 1f) return@Canvas; repeat(2) { i -> val p = ((if (on) v else 1f - v) - i * .16f).coerceIn(0f, 1f); drawCircle(color.copy(alpha = .55f * (1f - v)), size.minDimension / 2 * (1f + 1.5f * p), style = Stroke((3f - 2f * p).dp.toPx())) } } }

// ---- The menu of an app ----

private class Beside(val seen: (TransformOrigin) -> Unit) : PopupPositionProvider { override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
    val m = 12; val cx = anchorBounds.center.x; val right = anchorBounds.right + popupContentSize.width + m < windowSize.width; val x = (if (right) anchorBounds.right - anchorBounds.width / 6 else anchorBounds.left + anchorBounds.width / 6 - popupContentSize.width).coerceIn(m, maxOf(m, windowSize.width - popupContentSize.width - m)); val y = (anchorBounds.top + anchorBounds.height / 5).coerceIn(m, maxOf(m, windowSize.height - popupContentSize.height - m))
    seen(TransformOrigin(((cx - x).toFloat() / popupContentSize.width).coerceIn(0f, 1f), ((anchorBounds.center.y - y).toFloat() / popupContentSize.height).coerceIn(0f, 1f))); return IntOffset(x, y) } }
class Deed(val name: String, val icon: String, val red: Boolean = false, val run: () -> Unit)
/** A glass menu that grows out of the icon that was held. */
@Composable
fun OriginMenu(open: Boolean, app: App, close: () -> Unit, deeds: List<Deed>) { val k = remember { Animatable(0f) }; var here by remember { mutableStateOf(false) }; var origin by remember { mutableStateOf(TransformOrigin.Center) }; val moves = LocalMoves.current
    LaunchedEffect(open) { if (open) { here = true; if (moves.travels) k.animateTo(1f, spring(.72f, 360f)) else k.snapTo(1f) } else if (here) { if (moves.travels) k.animateTo(0f, tween(150)); here = false } }
    SoundOn(open, Fx.SELECT, Fx.DIALOG_CLOSE)
    if (!here) return; val light = tintOf(Tone.FOLLOW).light; val ink = if (light) Color(0xFF1B1D26) else Color.White
    Popup(remember { Beside { origin = it } }, close, PopupProperties(focusable = true)) { Pressed { Column(Modifier.graphicsLayer { val v = k.value; transformOrigin = origin; scaleX = .3f + .7f * v; scaleY = .3f + .7f * v; alpha = (v * 1.6f).coerceIn(0f, 1f) }.width(266.dp).clip(RoundedCornerShape(28.dp)).background(if (CinematicThemeEngine.now == Skin.ONEUI) CinematicThemeEngine.menu(light) else if (light) Color(0xDEF6F3F1) else Color(0xCC262938)).drawWithContent { drawContent(); clearRim(28.dp.toPx(), light) }.heightIn(max = 460.dp).verticalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(8.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Image(app.icon, null, Modifier.size(38.dp).clip(RoundedCornerShape(11.dp))); Say(app.name, 16, ink, weight = FontWeight.SemiBold) }
        deeds.forEachIndexed { i, d -> val c = if (d.red) Color(0xFFFF7A7A).let { if (light) Color(0xFFC62F2F) else it } else ink
            Row(Modifier.graphicsLayer { val p = ((k.value - i * .05f) / .7f).coerceIn(0f, 1f); alpha = p; translationY = (1f - p) * 14.dp.toPx() }.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(16.dp)).clickable { close(); d.run() }.padding(horizontal = 12.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { ModIcon(d.icon, 20.dp, c); Say(d.name, 15, c) } } } } } }

// ---- A new message ----

/** A glass card with a message that just came, while the launcher is in front. While the Live Island is there, the card stands below it. */
@Composable
fun BoxScope.MessageCard(look: GlassLook, covered: Boolean) { val c = LocalContext.current; val sys = LocalSys.current; val moves = LocalMoves.current; val scope = rememberCoroutineScope(); val begin = remember { System.currentTimeMillis() }; var last by remember { mutableLongStateOf(begin) }
    val fresh = MediaListener.active.firstOrNull { n -> val f = n.notification.flags; f and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY) == 0 && n.packageName !in sys.muted && n.packageName != c.packageName && n.postTime > last && !n.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) && n.notification.visibility != Notification.VISIBILITY_SECRET }
    var shown by remember { mutableStateOf<StatusBarNotification?>(null) }; var whole by remember { mutableStateOf(false) }; val k = remember { Animatable(0f) }; val pull = remember { Animatable(0f) }; val front = LocalLifecycle()
    fun leave() { scope.launch { if (moves.travels) k.animateTo(0f, tween(430, easing = FastOutSlowInEasing)) else k.snapTo(0f); shown?.let { last = maxOf(last, it.postTime) }; shown = null; whole = false; pull.snapTo(0f) } }
    LaunchedEffect(fresh?.key, fresh?.postTime, covered) { val n = fresh ?: return@LaunchedEffect; if (covered || !front) { last = maxOf(last, n.postTime); return@LaunchedEffect }; shown = n; SoundEngine.play(Fx.NOTIFY); if (moves.travels) k.animateTo(1f, spring(.7f, 135f)) else k.snapTo(1f) }
    LaunchedEffect(shown?.key, whole) { if (shown != null && !whole) { delay(look.popStay * 1000L); leave() } }
    LaunchedEffect(covered) { if (covered && shown != null) leave() }
    val n = shown ?: return; val from = remember(n.key) { senderOf(c, n) }; val x = n.notification.extras; val secret = sys.hide == 2 || sys.hide == 1 && n.notification.visibility == Notification.VISIBILITY_PRIVATE; val t = tintOf(Tone.FOLLOW); val ink = t.ink; val accent = MaterialTheme.colorScheme.primary
    val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(); val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
    fun Modifier.late(i: Int) = graphicsLayer { val p = ((k.value - .56f - i * .1f) / .32f).coerceIn(0f, 1f); alpha = p; translationY = (1f - p) * 10.dp.toPx() }
    // Only as far down as the island needs, and only where the two would meet; it glides when the island comes, grows or goes
    val gap = with(LocalDensity.current) { val isle = IslePlace.now; val wide = LocalView.current.width.toFloat(); val half = minOf(240.dp.toPx(), wide / 2 - 20.dp.toPx()); if (isle == null || isle.isEmpty || isle.right < wide / 2 - half || isle.left > wide / 2 + half) 0f else (isle.bottom + 10.dp.toPx() - WindowInsets.displayCutout.getTop(this) - 18.dp.toPx()).coerceAtLeast(0f) }
    val low by animateFloatAsState(gap, if (moves.travels) spring(.82f, 320f) else snap(), label = "below the island")
    // It drops in as a small island, opens to the full card, and closes to the island again before it goes
    Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 18.dp, start = 20.dp, end = 20.dp).widthIn(max = 480.dp).graphicsLayer { val v = k.value; val drop = (v / .3f).coerceIn(0f, 1f); translationY = -(1f - drop) * (1f - drop) * 74.dp.toPx() + pull.value + low; alpha = (v * 9f).coerceIn(0f, 1f); val z = 1f + (v - 1f).coerceAtLeast(0f) * .35f; scaleX = z; scaleY = z; transformOrigin = TransformOrigin(.5f, 0f) }) {
    Box(Modifier.matchParentSize().graphicsLayer { alpha = ((k.value - .8f) / .2f).coerceIn(0f, 1f) }.softShadow(60, 32.dp))
    Column(Modifier.graphicsLayer { clip = true; shape = Island(k.value) }.fillMaxWidth().background(if (!CinematicThemeEngine.plain) CinematicThemeEngine.menu(t.light) else if (t.light) Color(0xEBF7F4F2) else Color(0xE0282B3A)).then(if (CinematicThemeEngine.now == Skin.NOTHING) Modifier else Modifier.background(Brush.linearGradient(listOf(accent.copy(alpha = .16f), Color.Transparent)))).drawWithContent { drawContent(); val o = Island(k.value).of(size, this); if (o.width >= size.width - 1f) clearRim(32.dp.toPx(), t.light) else drawRoundRect(Color.White.copy(alpha = .3f), Offset(o.left, 0f), Size(o.width, o.height), androidx.compose.ui.geometry.CornerRadius(minOf(o.height / 2, 32.dp.toPx())), style = Stroke(1.2.dp.toPx())) }
        .pointerInput(n.key) { detectVerticalDragGestures(onDragEnd = { if (pull.value < -34.dp.toPx()) leave() else scope.launch { if (pull.value > 30.dp.toPx()) whole = true; pull.animateTo(0f, spring(.6f, 400f)) } }) { p, d -> p.consume(); scope.launch { pull.snapTo((pull.value + d).coerceIn(-size.height.toFloat(), 46.dp.toPx())) } } }
        .clickable(remember { MutableInteractionSource() }, null) { if (openNotification(c, n)) leave() }.semantics { contentDescription = say("New message from ", "Mesej baharu dari ") + from.name; liveRegion = LiveRegionMode.Polite }.then(if (moves.travels) Modifier.animateContentSizeSoft() else Modifier).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.late(0), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (from.icon != null) Image(from.icon, null, Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)), colorFilter = CinematicThemeEngine.grey) else Box(Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = .3f)), Alignment.Center) { ModIcon("bell", 24.dp, ink) }
            Column(Modifier.weight(1f)) { Say(from.name, 13, t.soft); Say(if (secret) say("Text hidden", "Kandungan disorok") else title.ifEmpty { from.name }, 17, ink, weight = FontWeight.SemiBold) }
            if (!secret && text.isNotEmpty()) { val turn by animateFloatAsState(if (whole) 180f else 0f, moves.quick(), label = "chevron"); Box(Modifier.size(44.dp).clip(CircleShape).background(ink.copy(alpha = .1f)).clickable { whole = !whole }.semantics { contentDescription = if (whole) say("Show less", "Tutup kandungan") else say("Show more", "Buka kandungan") }, Alignment.Center) { Box(Modifier.graphicsLayer { rotationZ = turn }) { LineIcon("down", ink, 18.dp) } } } }
        if (!secret && text.isNotEmpty()) Say(text, 15, ink, Modifier.late(1), lines = if (whole) 9 else 2)
        if (whole) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { @Composable fun key(name: String, main: Boolean, run: () -> Unit) = Box(Modifier.weight(1f).height(46.dp).clip(CircleShape).background(if (main) accent else ink.copy(alpha = .12f)).clickable { run() }, Alignment.Center) { Say(name, 15, if (main) MaterialTheme.colorScheme.onPrimary else ink, weight = FontWeight.SemiBold) }
            if (n.isClearable) key(say("Dismiss", "Buang"), false) { SoundEngine.play(Fx.DISMISS); MediaListener.service?.cancelNotification(n.key); leave() }; key(say("Open", "Buka"), true) { if (openNotification(c, n)) leave() } } }
    // What the small island shows
    Row(Modifier.align(Alignment.TopCenter).height(38.dp).graphicsLayer { val v = k.value; alpha = ((v - .12f) / .1f).coerceIn(0f, 1f) * (1f - ((v - .38f) / .16f).coerceIn(0f, 1f)) }, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { if (from.icon != null) Image(from.icon, null, Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)), colorFilter = CinematicThemeEngine.grey) else ModIcon("bell", 18.dp, ink); Say(from.name, 13, ink, Modifier.widthIn(max = 100.dp), weight = FontWeight.SemiBold) } }
}
/** From a small pill in the middle to the whole card. */
private class Island(val v: Float) : androidx.compose.ui.graphics.Shape {
    fun of(s: Size, d: androidx.compose.ui.unit.Density): Rect { val g = ((v - .34f) / .56f).coerceIn(0f, 1f); val e = g * g * (3 - 2 * g); val w = minOf(s.width, with(d) { 164.dp.toPx() }).let { it + (s.width - it) * e }; val h = minOf(s.height, with(d) { 38.dp.toPx() }).let { it + (s.height - it) * e }; return Rect((s.width - w) / 2, 0f, (s.width + w) / 2, h) }
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: androidx.compose.ui.unit.Density) = of(size, density).let { r -> androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(r, androidx.compose.ui.geometry.CornerRadius(minOf(r.height / 2, with(density) { 32.dp.toPx() })))) }
}
private fun Modifier.animateContentSizeSoft() = this.then(Modifier.animateContentSize(spring(.82f, 380f)))
@Composable private fun LocalLifecycle(): Boolean { val o = androidx.lifecycle.compose.LocalLifecycleOwner.current; var on by remember { mutableStateOf(true) }; DisposableEffect(o) { val w = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) on = true else if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) on = false }; o.lifecycle.addObserver(w); onDispose { o.lifecycle.removeObserver(w) } }; return on }

// ---- Settings of the ways ----

/** Where a way can be chosen, with its name. */
private val PARTS get() = listOf("tab" to say("Tabs", "Tab"), "settings" to tr("Settings"), "search" to say("Search", "Carian"))
@Composable
fun WaysGroup(l: GlassLook, save: (GlassLook) -> Unit) { val t = tintOf(Tone.FOLLOW); var part by remember { mutableIntStateOf(0) }; val key = PARTS[part].first; val now = l.way(key); var tries by remember { mutableIntStateOf(0) }; var tried by remember { mutableStateOf(now) }; val k = remember { Animatable(1f) }
    LaunchedEffect(tries) { if (tries > 0) { k.snapTo(0f); k.animateTo(1f, spring(.84f, 210f)) } }
    SetGroup(say("Transitions", "Peralihan"), SetKind.OWN, say("Cube, Flip and Blur ask the most of the tablet. Blur is a soft fade on Android 10 and 11.", "Kiub, Selak dan Kabur paling berat untuk tablet. Kabur jadi pudar lembut pada Android 10 dan 11.")) {
        GlideChoice(PARTS.map { it.second }, part, Modifier.padding(vertical = 8.dp), t.ink, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) { part = it }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(150.dp).clip(RoundedCornerShape(22.dp)).background(t.ink.copy(alpha = .08f)), Alignment.Center) { Box(Modifier.size(210.dp, 118.dp).passes(tried, if (key == "tab") 1f else 0f) { k.value }.clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, t.deep))), Alignment.Center) { Say(wayName(tried), 17, Color.White, weight = FontWeight.SemiBold) } }
        Pass.entries.chunked(4).forEach { row -> Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(10.dp)) { row.forEach { w -> val on = w == now
            Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(18.dp)).background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = .34f) else t.ink.copy(alpha = .08f)).then(if (on) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)) else Modifier).clickable { save(l.with(key, w)); tried = w; tries++ }.semantics { selected = on }.padding(horizontal = 12.dp), Arrangement.Center, Alignment.CenterVertically) { Say(wayName(w), 14, t.ink, weight = if (on) FontWeight.SemiBold else FontWeight.Medium) } } } } }
    SetGroup(say("Card for new messages", "Kad mesej baharu"), SetKind.OWN, say("Shows only while CinematicOS is in front. Android and HarmonyOS keep their own cards over other apps.", "Hanya keluar semasa CinematicOS di hadapan. Dalam app lain, Android dan HarmonyOS guna kad sendiri.")) {
        PanelSwitch(say("Show the card", "Tunjuk kad"), "", l.pop) { save(l.copy(pop = it)) }
        if (l.pop) { val all = listOf(3, 5, 8, 15); PanelChoice(say("Stays for", "Tempoh"), all.map { say("$it seconds", "$it saat") }, all.indexOf(l.popStay)) { save(l.copy(popStay = all[it])) } } } }

/** Toggle in the colours of the theme: it is pressed flat on the way. */
@Composable
fun SquashSwitch(on: Boolean, modifier: Modifier = Modifier, change: ((Boolean) -> Unit)? = null) { val moves = LocalMoves.current; val k by animateFloatAsState(if (on) 1f else 0f, if (moves.travels) spring(.6f, 400f) else tween(90), label = "switch"); val ink = MaterialTheme.colorScheme.onBackground; val accent = CinematicThemeEngine.switchOn ?: MaterialTheme.colorScheme.primary
    Canvas(modifier.then(if (change != null) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { change(!on) } else Modifier).semantics { toggleableState = androidx.compose.ui.state.ToggleableState(on) }.size(54.dp, 32.dp)) { val part = k.coerceIn(0f, 1f); drawRoundRect(lerp(ink.copy(alpha = .22f), accent, part), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height)); val far = 1f - 2 * abs(part - .5f); val m = 4.dp.toPx(); val d = size.height - 2 * m; val w = d * (1f + .45f * far); val h = d * (1f - .16f * far)
        drawRoundRect(Color.White, Offset(m + (size.width - 2 * m - w) * k.coerceIn(-.06f, 1.06f), (size.height - h) / 2), Size(w, h), androidx.compose.ui.geometry.CornerRadius(h)) } }

/** The title of a page: large at the top, small and fixed once the page is scrolled. */
@Composable
fun FoldingTitle(name: String, part: () -> Float, modifier: Modifier = Modifier) = androidx.compose.material3.Text(name, modifier.graphicsLayer { val p = part().coerceIn(0f, 1f); val s = 1f - .34f * p; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, .5f) }, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
