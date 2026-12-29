package com.cinematic.os

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt
import kotlin.reflect.KProperty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * One panel at a time, notifications from the left or controls from the right. [p] is 0 closed, 1 compact, 2 expanded, and everything is drawn from it, so the
 * panel stands under the finger, can be caught on its way, and goes on with the speed it was let go with.
 */
class Sheet(private val scope: CoroutineScope) {
    var side by mutableStateOf<Side?>(null); private set
    var p by mutableFloatStateOf(0f); private set
    var goal by mutableIntStateOf(0); private set
    /** Without movement it is there at once. */
    var calm = false
    private var job: Job? = null; private var pull = 0f; private var from = 0f; private var edge = false
    val open get() = p.coerceIn(0f, 1f); val grown get() = (p - 1f).coerceIn(0f, 1f)
    fun begin(s: Side) { job?.cancel(); if (side != s) { p = if (p > .02f) .4f else 0f; side = s }; pull = Pulling.pull(p); from = p; edge = true; goal = 1 }
    fun take() { job?.cancel(); pull = Pulling.pull(p); from = p; edge = false }
    /** [dy] in dp. */
    fun drag(dy: Float) { pull = (pull + dy).coerceAtLeast(0f); p = Pulling.step(pull) }
    fun let(speed: Float) { val v = speed / 216f; to(Pulling.rest(p, v, from, edge), v) }
    fun show(s: Side, step: Int = 1) { job?.cancel(); if (side != s) { p = if (p > .02f) .4f else 0f; side = s }; to(step) }
    fun to(step: Int, v: Float = 0f) { if (side == null) return; goal = step; job?.cancel(); job = scope.launch { if (calm) p = step.toFloat() else animate(p, step.toFloat(), v, spring(if (step == 0) 1f else .86f, if (step == 0) 280f else 230f, .002f)) { x, _ -> p = x.coerceAtLeast(0f) }; p = step.toFloat(); if (step == 0) side = null } }
    fun shut() { if (side != null) to(0) }
}
/** Lets the rest of the launcher go on saying "controls = true". */
class SheetFlag(private val sheet: Sheet, private val side: Side) {
    operator fun getValue(t: Any?, k: KProperty<*>): Boolean = sheet.side == side && sheet.goal > 0
    operator fun setValue(t: Any?, k: KProperty<*>, v: Boolean) { if (v) sheet.show(side) else if (sheet.side == side) sheet.shut() }
}

/** Finger on the panel itself: up and down moves it. */
fun Modifier.pullsSheet(sheet: Sheet): Modifier = pointerInput(sheet) { val speed = VelocityTracker()
    detectVerticalDragGestures({ speed.resetTracking(); sheet.take() }, { sheet.let(speed.calculateVelocity().y / density) }, { sheet.let(0f) }) { c, dy -> c.consume(); speed.addPointerInputChange(c); sheet.drag(dy / density) } }
/** A list inside the panel scrolls first; what it cannot use moves the panel. */
class SheetScroll(private val sheet: Sheet, private val density: Float) : NestedScrollConnection {
    private var on = false
    private fun move(dy: Float) { if (!on) { on = true; sheet.take() }; sheet.drag(dy / density) }
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (source != NestedScrollSource.UserInput || !on && sheet.p > 1.98f) return Offset.Zero; move(available.y); return Offset(0f, available.y) }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (source != NestedScrollSource.UserInput || available.y == 0f || sheet.goal == 2 && available.y > 0f) return Offset.Zero; move(available.y); return Offset(0f, available.y) }
    override suspend fun onPreFling(available: Velocity): Velocity { if (!on) return Velocity.Zero; on = false; sheet.let(available.y / density); return available }
}

/** Puts every part, named with layoutId, on its place of this moment. Only the size changes measure again; opening and closing only move layers. */
@Composable
fun SheetParts(sheet: Sheet, plan: SheetPlan, places: Map<String, State<Offset>>, held: String?, modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { list, limits -> val q = sheet.grown
    val high = plan.tall(q) + (sheet.p - 2f).coerceAtLeast(0f) * 40f
    val all = list.mapIndexed { i, m -> val id = m.layoutId as String; val s = when (id) { "head" -> Spot(0f, 0f, SheetPlan.wide(q), 34f + 10f * q); "grip" -> Spot(SheetPlan.wide(q) / 2 - 70f, high, 140f, 26f); else -> plan.at(id, q) ?: Spot(0f, 0f, 0f, 0f) }
        Triple(m.measure(Constraints.fixed(s.w.dp.roundToPx(), s.h.dp.roundToPx())), s, id to i) }
    layout(SheetPlan.wide(q).dp.roundToPx(), (high + 26f).dp.roundToPx()) { all.forEach { (b, s, n) -> val (id, i) = n; val moved = places[id]?.value; val seat = plan.seats[id]; val off = if (moved == null || q == 0f) Offset.Zero else (moved - Offset(seat!!.large.x, seat.large.y)) * q
        b.placeWithLayer(((s.x + off.x).dp).roundToPx(), ((s.y + off.y).dp).roundToPx(), if (id == held) 1f else 0f) { val come = ease(sheet.open * 1.5f - i * .04f); val only = seat != null && seat.small == null; alpha = if (only) ease((q - .28f - (i - 9).coerceIn(0, 12) * .015f) * 1.9f) else come; val z = if (only) .8f + .2f * alpha else .74f + .26f * come; scaleX = z; scaleY = z } } } }
private fun ease(k: Float): Float { val c = k.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

@Composable
fun SheetText(text: String, size: Float, modifier: Modifier = Modifier, color: Color = Color.White, weight: FontWeight = FontWeight.Medium, lines: Int = 1, align: TextAlign? = null) { val s = with(LocalDensity.current) { size.dp.toSp() }; Text(text, modifier, color, s, fontFamily = if (size >= 24f) CinematicThemeEngine.dots else null, fontWeight = weight, lineHeight = s * 1.3f, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align) }
val SHEET_SOFT = Color.White.copy(alpha = .82f)
private val BLUE9 get() = CinematicThemeEngine.faceInk
private val FACE get() = CinematicThemeEngine.face

/** Wi-Fi and Bluetooth: the round mark switches, the words open more. */
@Composable
fun LinkTile(sheet: Sheet, icon: String, name: String, state: String, on: Boolean, modifier: Modifier, act: () -> Unit, more: () -> Unit) = Row(modifier.fillMaxSize().glassPane(28.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) CinematicThemeEngine.link else Color.White.copy(alpha = .17f)).clickable(onClick = act).semantics { contentDescription = "$name, $state" }, Alignment.Center) { GlassIcon(icon, 25.dp) }
    Row(Modifier.weight(1f).fillMaxHeight().clickable(onClick = more).semantics(mergeDescendants = true) { contentDescription = name + say(", more", ", lagi") }.padding(start = 11.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { SheetText(name, 15.5f, weight = FontWeight.SemiBold); SheetText(state, 13f, color = SHEET_SOFT, weight = FontWeight.Normal) }; Box(Modifier.graphicsLayer { alpha = sheet.grown }.layout { m, c -> val b = m.measure(c); layout((b.width * sheet.grown).roundToInt(), b.height) { b.place(0, 0) } }) { GlassIcon("right", 17.dp, SHEET_SOFT) } } }

/** A bar that stands up and fills with white. */
@Composable
fun StandBar(icon: String, name: String, value: Float, modifier: Modifier, hold: () -> Unit, change: (Float, Boolean) -> Unit) { val send by rememberUpdatedState(change); val more by rememberUpdatedState(hold); val now by rememberUpdatedState(value); var at by remember { mutableFloatStateOf(0f) }
    val shown by animateFloatAsState(value.coerceIn(0f, 1f), spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh), label = "bar")
    Box(modifier.fillMaxSize().glassPane(28.dp).semantics { contentDescription = "$name ${(value * 100).roundToInt()}%"; progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f); setProgress { v -> send(v.coerceIn(0f, 1f), true); true } }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { more() }) { send((1f - it.y / size.height).coerceIn(0f, 1f), true) } }
        .pointerInput(Unit) { detectVerticalDragGestures({ at = now }, { send(at, true) }, { send(at, true) }) { c, d -> c.consume(); at = (at - d / size.height).coerceIn(0f, 1f); send(at, false) } }
        .drawBehind { val h = size.height * shown; drawRect(CinematicThemeEngine.fill, Offset(0f, size.height - h), Size(size.width, h)) }, Alignment.BottomCenter) { GlassIcon(icon, 27.dp, if (shown > .2f) CinematicThemeEngine.fillInk else Color.White, Modifier.padding(bottom = 20.dp)) } }

/** The song. Its picture grows with the panel. */
@Composable
fun SongTile(sheet: Sheet, modifier: Modifier, cover: @Composable () -> Unit, title: String, artist: String, part: Float, press: () -> Unit, keys: @Composable () -> Unit) = Layout({ Box { cover() }; Column { SheetText(title, 16f, weight = FontWeight.Bold); if (artist.isNotEmpty()) SheetText(artist, 13.5f, color = SHEET_SOFT, weight = FontWeight.Normal, lines = 2) }
    Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .26f)).drawBehind { drawRect(Color.White, size = Size(size.width * part.coerceIn(0f, 1f), size.height)) }); Box(contentAlignment = Alignment.Center) { keys() } }, modifier.fillMaxSize().glassPane(28.dp).clickable(remember { MutableInteractionSource() }, null, onClick = press)) { m, c -> fun px(v: Float): Int { return v.dp.roundToPx() }; val q = sheet.grown; val k = (q * 1.6f).coerceAtMost(1f); val w = c.maxWidth; val h = c.maxHeight
    val art = px(50f + 104f * q); val a = m[0].measure(Constraints.fixed(art, art)); val tx = px(74f + 112f * q); val t = m[1].measure(Constraints(maxWidth = (w - tx - px(12f)).coerceAtLeast(0), maxHeight = px(70f))); val bx = px(16f + 170f * k); val b = m[2].measure(Constraints.fixed((w - bx - px(18f)).coerceAtLeast(0), px(4f))); val nx = px(6f + 172f * k); val n = m[3].measure(Constraints.fixed((w - nx - px(6f)).coerceAtLeast(0), px(58f)))
    layout(w, h) { a.place(px(14f), px(14f)); t.place(tx, px(16f + 10f * q)); b.place(bx, h - px(88f + 4f * q)); n.place(nx, h - n.height - px(10f + 2f * q)) } }

/** A round shortcut with its name below once the panel is large. In edit it can be dragged or taken away. */
@Composable
fun SheetKey(sheet: Sheet, t: String, name: String, on: Boolean, able: Boolean, edit: Boolean, modifier: Modifier, act: () -> Unit, hold: () -> Unit, drag: (Offset, Boolean) -> Unit) { val press by rememberUpdatedState(act); val long by rememberUpdatedState(hold); val move by rememberUpdatedState(drag); val touch = remember { MutableInteractionSource() }; val down by touch.collectIsPressedAsState(); val z by animateFloatAsState(if (down) .9f else 1f, spring(.5f, 600f), label = "key"); val face by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "face")
    Layout({ Box(Modifier.graphicsLayer { scaleX = z; scaleY = z }.glassPane(60.dp).drawBehind { if (face > 0f) drawRect(FACE.copy(alpha = face)) }, Alignment.Center) { GlassIcon(t, 27.dp, if (on) BLUE9 else Color.White.copy(alpha = if (able) 1f else .45f)) }
        SheetText(name, 12f, Modifier.graphicsLayer { alpha = sheet.grown * 2f - 1f }, weight = FontWeight.Medium, align = TextAlign.Center); if (edit) Box(Modifier.size(24.dp).clip(CircleShape).background(Color(0xFFF1F2F5)), Alignment.Center) { Box(Modifier.size(11.dp, 2.5.dp).background(Color(0xFF20232C))) } },
        modifier.semantics(mergeDescendants = true) { contentDescription = name; selected = on; role = Role.Button; onClick { press(); true } }.then(if (edit) Modifier.pointerInput(t) { detectTapGestures { press() } }.pointerInput(t) { var sum = Offset.Zero; detectDragGestures({ sum = Offset.Zero }, { move(sum, true) }, { move(Offset.Zero, true) }) { c, d -> c.consume(); sum += d; move(sum, false) } } else Modifier.pointerInput(t) { detectTapGestures(onLongPress = { long() }) { press() } })) { m, c -> val s = c.maxWidth; val a = m[0].measure(Constraints.fixed(s, c.maxHeight)); val n = m[1].measure(Constraints(maxWidth = s + 28.dp.roundToPx())); val e = m.getOrNull(2)?.measure(Constraints())
        layout(s, c.maxHeight) { a.place(0, 0); n.place((s - n.width) / 2, c.maxHeight + 5.dp.roundToPx()); e?.place(-4.dp.roundToPx(), -4.dp.roundToPx()) } } }

@Composable
fun AirTile(modifier: Modifier) { val c = LocalContext.current; val s = Climate.state
    Row(modifier.fillMaxSize().glassPane(28.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.width(74.dp)) { SheetText("Aircond", 14f, weight = FontWeight.SemiBold); SheetText(if (s.on) modeName(s.mode) else say("Off", "Tutup"), 13f, color = SHEET_SOFT, weight = FontWeight.Normal) }
        @Composable fun step(icon: String, name: String, by: Int) = Box(Modifier.size(42.dp).clip(CircleShape).clickable { Climate.step(c, by) }.semantics { contentDescription = name }, Alignment.Center) { ModIcon(icon, 20.dp, Color.White, 2.3f) }
        Row(Modifier.weight(1f), Arrangement.SpaceBetween, Alignment.CenterVertically) { step("minus", say("Cooler", "Lebih sejuk"), -1); SheetText("${s.degrees}°", 27f, weight = FontWeight.Normal); step("plus", say("Warmer", "Lebih panas"), 1) }
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (s.on) FACE else Color.White.copy(alpha = .17f)).clickable { Climate.power(c) }.semantics { contentDescription = if (s.on) say("Turn the aircond off", "Matikan aircond") else say("Turn the aircond on", "Pasang aircond") }, Alignment.Center) { ModIcon("power", 21.dp, if (s.on) BLUE9 else Color.White, 2.1f) } } }
@Composable
fun MoodRow(modifier: Modifier, after: () -> Unit) { val c = LocalContext.current; val scope = rememberCoroutineScope()
    Row(modifier.fillMaxSize(), Arrangement.SpaceBetween) { Mood.entries.forEach { m -> val on = Moods.now == m; Column(Modifier.width(69.dp).clickable(remember { MutableInteractionSource() }, null) { scope.launch { Moods.run(c, m); after() } }.semantics(mergeDescendants = true) { selected = on; contentDescription = m.title }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(58.dp).glassPane(30.dp).then(if (on) Modifier.background(FACE) else Modifier), Alignment.Center) { ModIcon(m.icon, 22.dp, if (on) BLUE9 else Color.White) }; SheetText(m.title, 11.5f, align = TextAlign.Center) } } } }
@Composable
fun SheetGrip(sheet: Sheet, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { sheet.to(if (sheet.goal == 2) 1 else 2) }.semantics { contentDescription = if (sheet.goal == 2) say("Make the panel smaller", "Kecilkan panel") else say("Make the panel larger", "Kembangkan panel") }, Alignment.Center) { Box(Modifier.size(52.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = .8f))) }
@Composable
fun SheetPill(text: String, modifier: Modifier = Modifier, press: () -> Unit) = Box(modifier.height(44.dp).glassPane(22.dp).clickable(onClick = press).padding(horizontal = 20.dp), Alignment.Center) { SheetText(text, 15f, weight = FontWeight.SemiBold) }
@Composable
fun SheetRound(icon: String, name: String, on: Boolean = false, press: () -> Unit) = Box(Modifier.size(44.dp).glassPane(22.dp).then(if (on) Modifier.background(FACE) else Modifier).clickable(onClick = press).semantics { contentDescription = name }, Alignment.Center) { if (icon == "edit") GlassIcon(icon, 19.dp) else LineIcon(icon, if (on) BLUE9 else Color.White, 19.dp) }
/** Only where it can be used: buttons that fade in with the larger panel do not take touches before. */
@Composable
fun WhenGrown(sheet: Sheet, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) { val here by remember { derivedStateOf { sheet.grown > .5f } }; if (here) Row(modifier.graphicsLayer { alpha = sheet.grown * 2f - 1f }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content) }
