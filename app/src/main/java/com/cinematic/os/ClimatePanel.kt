package com.cinematic.os

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/*
 * The climate control on Home: a bare temperature in the middle of the bedroom that rests small at the bottom left, and small panes along the lower edge.
 * What moves is only shifted and scaled, so nothing is measured or drawn again on the way.
 */

private val lit = Shadow(Color(0x99000000), Offset(0f, 2f), 14f)
/** Words that stand on the picture itself. */
@Composable
private fun Lit(text: String, size: Number, weight: FontWeight = FontWeight.Medium, modifier: Modifier = Modifier, tight: Float = 0f) { val s = with(LocalDensity.current) { size.toFloat().dp.toSp() }
    Text(text, modifier, Color.White, maxLines = 1, softWrap = false, style = TextStyle(fontSize = s, lineHeight = s * 1.12f, fontWeight = weight, letterSpacing = s * tight, fontFamily = if (size.toFloat() >= 30f) CinematicThemeEngine.dots else null, fontFeatureSettings = "tnum", shadow = lit, platformStyle = PlatformTextStyle(includeFontPadding = false))) }
@Composable
private fun LitIcon(name: String, size: Dp, line: Float = 1.8f) = Box { Box(Modifier.offset(y = 1.5.dp)) { ModIcon(name, size, Color(0x73000000), line + .5f) }; ModIcon(name, size, Color.White, line) }

private val VANES = listOf("Swing" to "sv", "Upper half" to "swu", "Lower half" to "swd", "Top" to "d1", "High" to "d2", "Middle" to "d3", "Low" to "d4", "Bottom" to "d5")
private val SIDES = listOf("Swing" to "sh", "Left" to "h1", "Half left" to "h2", "Middle" to "h3", "Half right" to "h4", "Right" to "h5", "Wide" to "wide")
private val SPEEDS = listOf(AcFan.QUIET, AcFan.LOW, AcFan.LOWMID, AcFan.MID, AcFan.MIDHIGH, AcFan.HIGH, AcFan.TURBO)
private val EXTRAS = listOf(AcPart.ECO, AcPart.SLEEP, AcPart.FRESH, AcPart.GENTLE, AcPart.DISPLAY, AcPart.BUZZER, AcPart.HEALTH, AcPart.MOULD, AcPart.TIMER, AcPart.LIMIT, AcPart.CLEAN, AcPart.FEEL)
private val leafy = Color(0xFF76D34F)
/** Ground and mark of something that is on: the colour of the temperature, or what the identity uses for it everywhere. */
private fun lamp(t: Tint): Brush = if (CinematicThemeEngine.plain) Brush.verticalGradient(listOf(t.strong, t.deep)) else SolidColor(CinematicThemeEngine.lamp(t.light))
private fun lampInk(light: Boolean = false) = if (CinematicThemeEngine.now == Skin.IOS && !light) CinematicThemeEngine.faceInk else Color.White
/** Everything the aircond that is connected can do; all of it in the demo. The timer is always there, because the tablet can run one itself. */
private fun AcState.offers(p: AcPart): Boolean { val d = ClimateLink.device; return p !in hidden && when { d == null -> p != AcPart.FEEL; p == AcPart.TIMER -> true; else -> p in d.parts && d.plan?.has(p, this) != false } }
private fun ownTimer(): Boolean { val d = ClimateLink.device; return d != null && AcPart.TIMER !in d.parts }
private fun locked(c: android.content.Context) = Climate.tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup"))

/** [high]: the page it stands in. It fills the page, so that the widgets begin below the screen. */
@Composable
fun ClimatePanel(tone: Tone, high: Dp) {
    val c = LocalContext.current; val s = Climate.state; val plain = tintOf(tone)
    val share by animateFloatAsState(s.share(Climate.held ?: s.degrees), tween(420), label = "heat")
    // An identity keeps its own colours here too; only the launcher's own look goes from ice to red with the temperature
    val t = if (s.tinted && CinematicThemeEngine.plain) remember(share, plain.light) { val h = heatColour(share); val icy = share < .3f; fun of(rgb: Int) = Color(rgb or (0xFF shl 24))
        Tint(plain.light, plain.ink, of(if (plain.light) blend(h, 0x10151F, .42f) else blend(h, 0xFFFFFF, .18f)), of(blend(h, 0x0B2A5E, if (icy) .42f else .14f)), of(blend(h, 0x0B1C40, if (icy) .62f else .38f))) } else plain
    val calm = LocalLook.current.classic; val cold = if (s.on && s.weather && !calm) coldness(share) else 0f; val hot = if (s.on && s.weather && !calm) hotness(share) else 0f
    // The bedroom goes along, and is as it was while the aircond is off
    val follows = s.on && s.tinted; val aim = s.share(Climate.held ?: s.degrees)
    val chill by animateFloatAsState(if (follows) roomChill(aim) else 0f, tween(800), label = "chill"); val warm by animateFloatAsState(if (follows) roomWarmth(aim) else 0f, tween(800), label = "warm")
    SideEffect { Climate.chill = chill; Climate.warm = warm }
    val time = airTime(cold > 0f || hot > 0f)
    WhileVisible(ClimateLink.now) { while (true) { delay(60_000); if (!still) ClimateLink.look() } }
    DisposableEffect(Unit) { onDispose { Climate.held = null } }
    val dim by animateFloatAsState(if (s.on) 1f else .5f, label = "power")
    var open by rememberSaveable { mutableStateOf("") }; fun flip(k: String) { open = if (open == k) "" else k }
    androidx.activity.compose.BackHandler(open.isNotEmpty()) { open = "" }
    // Nobody has touched the temperature for five seconds: it rests small above Mode
    var touched by remember { mutableIntStateOf(0) }; var small by rememberSaveable { mutableStateOf(false) }; val holding = Climate.held != null
    LaunchedEffect(touched, holding, s.degrees) { if (touched > 0 || holding) small = false; if (!holding) { delay(5000); small = true } }
    val upright = onPhone()
    val rest = animateFloatAsState(if (small) 1f else 0f, spring(.82f, 170f), label = "rest"); val lift = animateFloatAsState(if (open == "air" || open == "com" && upright) 1f else 0f, spring(.85f, 320f), label = "lift")
    BoxWithConstraints(Modifier.fillMaxWidth().height(high.coerceAtLeast(520.dp)).padding(bottom = 26.dp)) {
        val w = maxWidth; val slim = w < 560.dp; val half = if (slim) w else minOf(468.dp, w / 2 - 7.dp); val narrow = w < 880.dp
        // On a phone held upright the bars lie one above the other
        val up = if (slim) 70.dp else 0.dp
        // Name, connection, room and power
        Row(Modifier.align(Alignment.TopStart).padding(top = 2.dp).offset(x = (-14).dp).clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = say("Change the aircond app", "Tukar app aircond")) { ClimateLink.picking = true }.padding(horizontal = 14.dp, vertical = 4.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            Column { Lit("coway", 29, FontWeight.Bold); Lit("Air Conditioner", 15) }
            if (!slim) Box(Modifier.padding(horizontal = 20.dp).size(1.5.dp, 46.dp).background(Color(0x80FFFFFF)))
            val fine = ClimateLink.now == LinkNow.READY
            if (slim && !fine) Unit else if (fine || ClimateLink.now == LinkNow.SYNC) Box(Modifier.padding(start = if (slim) 10.dp else 0.dp).size(9.dp).clip(CircleShape).background(if (fine) Color(0xFF6FE07F) else Color(0xB3FFFFFF))) else LitIcon(when (ClimateLink.now) { LinkNow.NOKEY, LinkNow.BADKEY -> "locked"; LinkNow.OPEN -> "open"; else -> "ban" }, 19.dp)
            if (!slim) Lit(AcClock.missed.ifEmpty { if (fine && Climate.note.isEmpty()) "Online" else Climate.status }, 15, modifier = Modifier.padding(start = 10.dp))
        }
        Row(Modifier.align(Alignment.TopEnd).padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.height(46.dp).frost(t, 23.dp).clickable { ClimateLink.picking = true }.padding(horizontal = 17.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { LineIcon("home", t.ink, 19.dp); Say(say("Bedroom", "Bilik tidur"), 15, t.ink); LineIcon("hide", t.soft, 16.dp) }
            Box(contentAlignment = Alignment.Center) { PowerRing(s.on, t.accent, Modifier.size(52.dp)); Box(Modifier.size(52.dp).frost(t, 26.dp).clickable { Climate.power(c) }.semantics { contentDescription = if (s.on) say("Turn the aircond off", "Tutup aircond") else say("Turn the aircond on", "Hidupkan aircond"); role = Role.Button }, Alignment.Center) { if (s.on) Box(Modifier.size(42.dp).clip(CircleShape).background(lamp(t))); ModIcon("power", 26.dp, if (s.on) lampInk(t.light) else t.ink, 2.2f) } }
        }
        // The temperature
        val px = LocalDensity.current.density
        fun Modifier.goes(x: Float, y: Float, k: Float = 1f, fromCorner: Boolean = false) = graphicsLayer { val r = rest.value; translationX = x * px * r; translationY = y * px * r; val z = 1f + (k - 1f) * r; scaleX = z; scaleY = z; if (fromCorner) transformOrigin = TransformOrigin(0f, 0f) }
        val middle = (w.value / 2 - 165) * px
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = 150.dp + up).size(330.dp, 280.dp).graphicsLayer { val r = rest.value; translationX = middle * (1f - r); translationY = -84 * px * (1f - r) - 232 * px * lift.value * r }) {
            Box(Modifier.offset(142.dp, 0.dp).goes(-142f, 229f, .72f)) { LitIcon(if (s.on) modeIcon(s.mode) else "power", 46.dp, 1.7f) }
            val now by rememberUpdatedState(s)
            Row(Modifier.offset(76.dp, 46.dp).goes(-34f, 184f, .4f, true).alpha(dim).pointerInput(s.on, s.lock) { if (s.on && !s.lock) { var way = 0f; var from = 0
                detectHorizontalDragGestures(onDragStart = { way = 0f; from = now.degrees; Climate.held = from }, onDragEnd = { Climate.held?.let { v -> Climate.change(c, now.warmth(v)) }; Climate.held = null; touched++ }, onDragCancel = { Climate.held = null }) { p, d -> p.consume(); way += d; Climate.held = (from + (way / (26 * px)).roundToInt()).coerceIn(now.low, now.high) } } }
                .semantics(mergeDescendants = true) { contentDescription = say("Temperature", "Suhu"); progressBarRangeInfo = ProgressBarRangeInfo((Climate.held ?: s.degrees).toFloat(), s.low.toFloat()..s.high.toFloat()); setProgress { v -> Climate.change(c, now.warmth(v.roundToInt())); true } }) {
                val roll = LocalMoves.current.travels; androidx.compose.animation.AnimatedContent(Climate.held ?: s.degrees, transitionSpec = { val up = if (targetState > initialState) 1 else -1; if (!roll) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None else (androidx.compose.animation.slideInVertically(spring(.8f, 420f)) { it * up / 2 } + fadeIn(tween(170))) togetherWith (androidx.compose.animation.slideOutVertically(tween(190)) { -it * up / 2 } + fadeOut(tween(130))) }, label = "degrees") { d -> Lit("$d", 136, FontWeight(450), tight = -.04f) }; Lit("°C", 40, FontWeight.Normal, Modifier.padding(start = 10.dp, top = 16.dp)) }
            Row(Modifier.offset(41.dp, 186.dp).size(248.dp, 58.dp).graphicsLayer { val r = rest.value; alpha = (1f - r * 2.4f).coerceIn(0f, 1f); translationX = -90 * px * r; translationY = 40 * px * r; scaleX = 1f - .6f * r; scaleY = scaleX }.frost(t, 29.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Triple("minus", -1, say("Cooler", "Lebih sejuk")), Triple("plus", 1, say("Warmer", "Lebih panas"))).forEachIndexed { i, (icon, by, name) -> if (i == 1) Box(Modifier.size(1.5.dp, 28.dp).background(t.faint))
                    Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(!small) { touched++; Climate.step(c, by) }.semantics { contentDescription = name }, Alignment.Center) { ModIcon(icon, 26.dp, t.ink, 2.4f) } } }
            // Only what the aircond itself measures. Some report 0 percent because they have no sensor for it
            val damp = if (s.damp > 0) s.damp else AcState.NONE
            if (s.roomNow != AcState.NONE || damp != AcState.NONE) Row(Modifier.offset(0.dp, 254.dp).width(330.dp).goes(56f, -10f, .94f).alpha(dim), Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                if (s.roomNow != AcState.NONE) Lit(say("Room ", "Bilik ") + "${s.roomNow}°C", 16, FontWeight(550)); if (s.roomNow != AcState.NONE && damp != AcState.NONE) Box(Modifier.size(4.dp).clip(CircleShape).background(Color.White)); if (damp != AcState.NONE) Lit("${damp}%", 16, FontWeight(550)) }
            if (small) Box(Modifier.align(Alignment.BottomStart).size(330.dp, 76.dp).offset(y = 8.dp).clip(RoundedCornerShape(24.dp)).clickable { small = false; touched++ }.semantics { contentDescription = say("Temperature ${s.degrees}°C, press to change", "Suhu ${s.degrees}°C, tekan untuk ubah") })
        }
        // Mode
        Bar(t, cold, hot, time, 1, Modifier.align(Alignment.BottomStart).padding(bottom = 76.dp + up).graphicsLayer { translationY = -232 * px * lift.value }.height(58.dp)) {
            Row(Modifier.then(if (slim) Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState(), flingBehavior = rememberGlide()) else Modifier).fillMaxHeight().padding(start = 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Lead("four", "Mode", open == "mode", t) { flip("mode") }
                AcMode.entries.filter { m -> ClimateLink.device?.let { m in it.modes } != false }.forEach { m -> val on = s.mode == m
                    AnimatedVisibility(on || open == "mode", enter = expandHorizontally(spring(.8f, 380f)) + fadeIn(), exit = shrinkHorizontally(spring(1f, 500f)) + fadeOut()) {
                        Row(Modifier.padding(start = 4.dp).height(46.dp).clip(CircleShape).background(if (on) t.ink.copy(alpha = .13f) else Color.Transparent).clickable { if (!on) { if (s.lock) locked(c) else if (!s.on) Climate.tell(c, why(AcPart.FAN, AcBar.OFF)) else Climate.change(c, s.mode(m)) } else flip("mode") }.padding(start = 4.dp, end = 18.dp).semantics { selected = on; role = Role.Button }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(38.dp).clip(CircleShape).background(if (on && s.on) lamp(t) else SolidColor(t.ink.copy(alpha = .13f))), Alignment.Center) { ModIcon(modeIcon(m), 22.dp, if (on && s.on) lampInk(t.light) else t.ink, 2f) }; Say(modeName(m), 17, t.ink) } } } } }
        // Air flow
        val (ud, lr) = ClimateLink.device?.plan?.swings ?: (true to true); val sweeps = (ud || lr) && (!ud || s.upDown && s.vane == 0) && (!lr || s.leftRight); val mayAim = s.on && !s.lock
        if (s.offers(AcPart.SWING) && (ud || lr)) Bar(t, cold, hot, time, 2, Modifier.align(Alignment.BottomStart).padding(bottom = up).width(half).height(62.dp)) {
            Row(Modifier.fillMaxSize().padding(start = 4.dp, end = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Lead("wind", "Air Flow", open == "air", t) { flip("air") }
                Row(Modifier.clip(CircleShape).clickable { if (s.lock) locked(c) else if (!s.on) Climate.tell(c, why(AcPart.SWING, AcBar.OFF)) else Climate.change(c, if (sweeps) s.aim(if (ud) 5 else s.vane, if (lr) 3 else s.side) else s.aim(if (ud) 0 else s.vane, if (lr) 0 else s.side)) }.alpha(if (mayAim) 1f else .45f).padding(8.dp).semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(sweeps) }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    if (!narrow || slim) Say("Auto Swing", 17, t.ink); val on by animateFloatAsState(if (sweeps) 1f else 0f, spring(.7f, 500f), label = "swing")
                    Canvas(Modifier.size(58.dp, 34.dp)) { drawRoundRect(lerp(t.faint, CinematicThemeEngine.let { it.mark ?: it.switchOn } ?: t.strong, on), cornerRadius = CornerRadius(size.height / 2)); drawCircle(Color.White, size.height * .4f, Offset(size.height / 2 + (size.width - size.height) * on, size.height / 2)) } } } }
        // Zane lies in the free gap between the two bars; where there is none, in the free place above them
        val gap = if (slim) 0.dp else w - half * 2; if (gap >= 78.dp) ZaneButton(t, Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)) else if (open.isEmpty()) ZaneButton(t, Modifier.align(if (slim) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = 76.dp + up))
        // Fan speed
        if (s.offers(AcPart.FAN)) Bar(t, cold, hot, time, 3, Modifier.align(Alignment.BottomEnd).width(half).height(62.dp)) {
            fun set(f: AcFan) { if (s.lock) locked(c) else s.bar(AcPart.FAN)?.let { Climate.tell(c, why(AcPart.FAN, it)) } ?: if (f == AcFan.TURBO && s.bar(AcPart.TURBO) != null) Climate.tell(c, why(AcPart.TURBO, s.bar(AcPart.TURBO)!!)) else if (f == AcFan.QUIET && s.bar(AcPart.QUIET) != null) Climate.tell(c, why(AcPart.QUIET, s.bar(AcPart.QUIET)!!)) else Climate.change(c, s.fan(f)) }
            Row(Modifier.fillMaxSize().padding(start = 4.dp, end = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                val fans = ClimateLink.device?.fans
                Row(Modifier.fillMaxHeight().clip(CircleShape).clickable { if (fans == null || AcFan.AUTO in fans) set(AcFan.AUTO) }.padding(start = 16.dp, end = 10.dp).semantics(mergeDescendants = true) { selected = s.fan == AcFan.AUTO }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    val turn = rememberSlowLoop(9000 - s.fan.ordinal * 900, s.on && alive()); Box(Modifier.graphicsLayer { rotationZ = (turn?.value ?: 0f) * 1080f }) { ModIcon("fan", 30.dp, t.ink) }
                    Column { Say("Fan Speed", 17, t.ink); Say(if (s.fan == AcFan.AUTO) "Auto" else s.fan.label + say(", press for Auto", ", tekan untuk Auto"), 12.5, t.soft) } }
                val list = SPEEDS.filter { fans == null || it in fans }; val at = list.indexOf(s.fan)
                Row(Modifier.alpha(if (mayAim) 1f else .4f), verticalAlignment = Alignment.Bottom) { list.forEachIndexed { i, f -> val on by animateFloatAsState(if (at >= i) 1f else 0f, tween(180, i * 24), label = "bar")
                    Box(Modifier.size(if (narrow) 19.dp else 26.dp, 52.dp).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { set(f) }.semantics { contentDescription = f.label; selected = s.fan == f }, Alignment.BottomCenter) {
                        Canvas(Modifier.padding(bottom = 9.dp).size(if (narrow) 11.dp else 15.dp, (13 + i * 3.4f).dp)) { drawRoundRect(t.faint, cornerRadius = CornerRadius(5.dp.toPx())); if (on > 0f) drawRoundRect(if (CinematicThemeEngine.plain) Brush.verticalGradient(listOf(t.accent, t.strong)) else SolidColor(if (t.light) t.strong else CinematicThemeEngine.passed), cornerRadius = CornerRadius(5.dp.toPx()), alpha = on) } } } } } }
        // Smart
        val quick = listOf(AcPart.ECO, AcPart.SLEEP, AcPart.GENTLE).filter(s::offers); val more = open == "com"
        AnimatedVisibility(!more && !(slim && open == "air"), Modifier.align(Alignment.BottomEnd).padding(bottom = 76.dp + up + if (slim) 66.dp else 0.dp), enter = fadeIn(), exit = fadeOut()) { Bar(t, cold, hot, time, 4, Modifier.width(IntrinsicSize.Max), 26.dp) {
            Column(Modifier.padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 10.dp), Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth().height(28.dp).clip(CircleShape).clickable { flip("com") }.padding(horizontal = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { ModIcon("spark", 17.dp, t.ink, 2f); Say("Smart", 14, t.ink, Modifier.padding(horizontal = 10.dp)); LineIcon("show", t.soft, 16.dp) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { quick.forEach { p -> val on = s.flag(p); val no = s.bar(p); val back by androidx.compose.animation.animateColorAsState(if (on && !CinematicThemeEngine.plain) CinematicThemeEngine.lamp(t.light) else if (on) lerp(when (p) { AcPart.ECO -> leafy; AcPart.SLEEP -> Color(0xFF8FB4FF); else -> t.strong }, Color(0xFF0B1424), .38f) else t.ink.copy(alpha = .13f), label = "quick")
                    Box(Modifier.size(46.dp).alpha(if (no != null || s.lock) .4f else 1f).clip(CircleShape).background(back).clickable { if (s.lock) locked(c) else if (no != null) Climate.tell(c, why(p, no)) else Climate.change(c, s.flip(p, !on)) }.semantics { contentDescription = partName(p); role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }, Alignment.Center) { ModIcon(partIcon(p), 21.dp, if (on) lampInk(t.light) else t.ink, 2f) } } } } } }
        val grow = enterGrow; val go = exitGrow
        AnimatedVisibility(open == "air", Modifier.align(Alignment.BottomStart).padding(bottom = 76.dp + up), enter = grow, exit = go) { AirCard(s, t, half, ud, lr) { open = "" } }
        AnimatedVisibility(more, Modifier.align(Alignment.BottomEnd).padding(bottom = 76.dp + up), enter = grow, exit = go) { Extras(s, t, half) { open = "" } }
    }
}
private val enterGrow = fadeIn(tween(220)) + androidx.compose.animation.scaleIn(spring(.8f, 420f), .95f, TransformOrigin(.5f, 1f)); private val exitGrow = fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(180), .96f, TransformOrigin(.5f, 1f))

/** A pane with the weather of the temperature in it. */
@Composable
private fun Bar(t: Tint, cold: Float, hot: Float, time: State<Float>, seed: Int, modifier: Modifier, round: Dp = 31.dp, content: @Composable () -> Unit) = Box(modifier) {
    Box(Modifier.matchParentSize().frost(t, round)) { if (cold > 0f || hot > 0f) ControlAir(cold, hot, t.light, time, seed, 5, 3, 46.dp, false) }
    content(); if (cold > 0f) Box(Modifier.matchParentSize()) { SnowCap(cold, seed, 11.dp, 7.dp) }
}
@Composable
private fun Lead(icon: String, name: String, open: Boolean, t: Tint, press: () -> Unit) { val turn by animateFloatAsState(if (open) 180f else 0f, spring(.7f, 400f), label = "turn")
    Row(Modifier.fillMaxHeight().clip(CircleShape).clickable(onClick = press).padding(horizontal = 16.dp).semantics { role = Role.Button; stateDescription = if (open) say("Open", "Dibuka") else say("Closed", "Ditutup") }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { ModIcon(icon, if (icon == "wind") 27.dp else 22.dp, t.ink, 1.9f); Say(name, 17, t.ink); Box(Modifier.graphicsLayer { rotationZ = turn }) { LineIcon("show", t.soft, 17.dp) } } }

@Composable
private fun Sheet(title: String, told: String, t: Tint, width: Dp, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.size(width, 224.dp).frost(t, 26.dp).padding(horizontal = 16.dp).padding(top = 9.dp, bottom = 10.dp)) {
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) { Say(title, 14, t.soft, Modifier.weight(1f)); Say(told, 14, t.ink); Box(Modifier.padding(start = 8.dp).size(36.dp, 28.dp).clip(CircleShape).clickable(onClick = close).semantics { contentDescription = say("Close", "Tutup") }, Alignment.Center) { LineIcon("hide", t.ink, 20.dp) } }
    content()
}

/** The two directions of the air, with only the places this aircond knows. */
@Composable
private fun AirCard(s: AcState, t: Tint, width: Dp, ud: Boolean, lr: Boolean, close: () -> Unit) {
    val c = LocalContext.current; val plan = ClimateLink.device?.plan; val may = s.on && !s.lock
    val vs = if (plan == null) VANES.indices.toList() else plan.vanes.ifEmpty { listOf(0, 5) }; val hs = if (plan == null) SIDES.indices.toList() else plan.sides.ifEmpty { listOf(0, 3) }
    val v = if (!ud) "" else VANES.getOrNull(s.vane)?.first ?: say("Held", "Dikekalkan"); val h = if (!lr) "" else SIDES.getOrNull(s.side)?.first ?: say("Held", "Dikekalkan")
    Sheet(say("Air direction", "Arah angin"), if (s.bothSwing) say("Swing both ways", "Swing dua arah") else listOf(v, h).filter { it.isNotEmpty() }.joinToString(", "), t, width, close) {
        Row(Modifier.fillMaxSize().alpha(if (may) 1f else .45f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Flow(s, t, Modifier.weight(1f).fillMaxHeight())
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                @Composable fun keys(name: String, list: List<Int>, all: List<Pair<String, String>>, cur: Int, set: (Int) -> Unit) { Say(name, 12.5, t.soft)
                    list.chunked(4).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { row.forEach { i -> val on = cur == i; Box(Modifier.size(if (width > 440.dp) 50.dp else 40.dp, 31.dp).clip(RoundedCornerShape(11.dp)).background(if (on) (if (CinematicThemeEngine.plain) t.strong else CinematicThemeEngine.lamp(t.light)) else t.ink.copy(alpha = .11f)).clickable { if (s.lock) locked(c) else if (!s.on) Climate.tell(c, why(AcPart.SWING, AcBar.OFF)) else set(i) }.semantics { contentDescription = "$name ${all[i].first}"; selected = on; role = Role.RadioButton }, Alignment.Center) { ModIcon(all[i].second, 21.dp, if (on) lampInk(t.light) else t.ink, 2f) } } } } }
                if (ud) keys(say("Up and down", "Atas bawah"), vs, VANES, s.vane) { Climate.change(c, s.aim(v = it)) }
                if (lr) keys(say("Left and right", "Kiri kanan"), hs, SIDES, s.side) { Climate.change(c, s.aim(h = it)) } } } }
}
/** Streams of air that point where the flaps point; swinging streams swing. */
@Composable
private fun Flow(s: AcState, t: Tint, modifier: Modifier) {
    val go = s.on && alive(); val loop = rememberSlowLoop(6000, go)
    val deg by animateFloatAsState(when (s.vane) { 0 -> 52f; 1 -> 36f; 2 -> 68f; 3 -> 18f; 4 -> 34f; 6 -> 68f; 7 -> 84f; else -> 50f }, spring(.8f, 200f), label = "vane"); val way by animateFloatAsState(when (s.side) { 1 -> -30f; 2 -> -15f; 4 -> 15f; 5 -> 30f; else -> 0f }, spring(.8f, 200f), label = "side"); val wide by animateFloatAsState(if (s.side == 6) 26f else 13f, label = "wide")
    Canvas(modifier) { val k = minOf(size.width / 190f, size.height / 150f); scale(k, Offset.Zero) { val phase = loop?.value ?: 0f; val a = sin(phase * 2 * PI.toFloat())
        val v = deg + if (s.vane < 3 && go) a * (if (s.vane == 0) 28f else 14f) else 0f; val h = way + if (s.side == 0 && go) sin(phase * 2 * PI.toFloat() + 1f) * 22f else 0f; val l = 62 + v * .62f
        for (i in -2..2) { val r = (h + i * wide) * PI.toFloat() / 180; val x = 95 + sin(r) * l + i * 8; val y = 38 + cos(r) * l * (.35f + v / 130); val p = Path().apply { moveTo(95f + i * 19, 38f); quadraticBezierTo(95 + i * 19 + sin(r) * l * .2f, (38 + y) / 2, x, y) }
            drawPath(p, Brush.verticalGradient(listOf(t.accent, t.accent.copy(alpha = .15f)), 38f, y.coerceAtLeast(40f)), if (s.on) 1f else .3f, Stroke(3f, cap = StrokeCap.Round, pathEffect = if (go) PathEffect.dashPathEffect(floatArrayOf(14f, 9f), -phase * 23f * 12) else null)) }
        drawRoundRect(t.ink.copy(alpha = .16f), Offset(26f, 8f), Size(138f, 28f), CornerRadius(9f)); drawRoundRect(t.ink.copy(alpha = .3f), Offset(26f, 8f), Size(138f, 28f), CornerRadius(9f), Stroke(1.2f)); drawLine(t.accent.copy(alpha = if (s.on) 1f else .3f), Offset(38f, 31f), Offset(152f, 31f), 2.6f, StrokeCap.Round) } }
}

private fun lengthOf(half: Int) = if (half == 0) "Off" else hours(half)
@Composable
private fun Extras(s: AcState, t: Tint, width: Dp, close: () -> Unit) {
    val c = LocalContext.current; val list: List<AcPart?> = EXTRAS.filter(s::offers) + null
    Sheet(say("Smart functions", "Fungsi pintar"), "", t, width, close) {
        val wide = width > 420.dp; val columns = if (wide) 4 else 3
        Column(Modifier.fillMaxSize().then(if (wide) Modifier else Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState(), flingBehavior = rememberGlide())), Arrangement.spacedBy(3.dp)) { list.chunked(columns).forEach { row -> Row(Modifier.fillMaxWidth().then(if (wide) Modifier.weight(1f) else Modifier.height(50.dp)), Arrangement.spacedBy(6.dp)) { row.forEach { p -> Box(Modifier.weight(1f).fillMaxHeight()) { Extra(p, s, t, c) } }; repeat(columns - row.size) { Spacer(Modifier.weight(1f)) } } } } }
}
@Composable
private fun Extra(p: AcPart?, s: AcState, t: Tint, c: android.content.Context) {
    var open by remember { mutableStateOf(false) }
    val own = p == AcPart.TIMER && ownTimer(); val on = if (p == null) s.lock else if (own) AcClock.at > 0 else s.flag(p); val bar = p?.let(s::bar); val plan = ClimateLink.device?.plan
    val naps = plan?.napKinds?.takeIf { it.isNotEmpty() } ?: if (plan == null) setOf(0, 1, 2) else emptySet(); val names = listOf(say("Standard", "Biasa"), say("Older", "Warga emas"), say("Child", "Kanak-kanak"))
    val told = when { p == AcPart.SLEEP && naps.isNotEmpty() -> if (s.sleep) names[s.nap] else "Off"; p == AcPart.FRESH -> s.fresh.name.lowercase().replaceFirstChar(Char::uppercase); p == AcPart.LIMIT -> if (s.limit == 0) "Off" else "L${s.limit}"; p == AcPart.TIMER -> if (own) (if (AcClock.at > 0) lengthOf(AcClock.half) else "Off") else lengthOf(s.timer); else -> if (on) "On" else "Off" }
    val lists = p == AcPart.FRESH || p == AcPart.LIMIT || p == AcPart.TIMER || p == AcPart.SLEEP && naps.isNotEmpty()
    val glow = if (!on) t.ink else if (p == AcPart.ECO && CinematicThemeEngine.plain) leafy else t.accent
    Row(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(if (on) t.ink.copy(alpha = .1f) else Color.Transparent).clickable { if (p == null) Climate.change(c, s.copy(lock = !s.lock)) else if (s.lock) locked(c) else if (bar != null) Climate.tell(c, why(p, bar)) else if (lists) open = true else Climate.change(c, s.flip(p, !s.flag(p))) }
        .alpha(if (p != null && (bar != null || s.lock)) .42f else 1f).padding(start = 5.dp, end = 1.dp).semantics(mergeDescendants = true) { stateDescription = told }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        ModIcon(if (p == null) (if (s.lock) "locked" else "unlock") else partIcon(p), 24.dp, glow); Column(Modifier.weight(1f)) { Say(if (p == null) "Child Lock" else partName(p), 11.8, t.ink); Say(told, 12, t.soft) } }
    PanelTheme { androidx.activity.compose.BackHandler(open) { open = false }
        DropdownMenu(open, { open = false }, Modifier.widthIn(min = 200.dp), properties = androidx.compose.ui.window.PopupProperties(focusable = false), shape = RoundedCornerShape(22.dp)) {
            @Composable fun head(text: String) = Text(text, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).widthIn(max = 230.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
            @Composable fun pick(name: String, chosen: Boolean, act: () -> Unit) = DropdownMenuItem({ Text(name) }, { act(); open = false }, trailingIcon = { if (chosen) LineIcon("check", MaterialTheme.colorScheme.primary, 18.dp) })
            when (p) {
                AcPart.SLEEP -> { pick("Off", !s.sleep) { Climate.change(c, s.nap(null)) }; naps.sorted().forEach { k -> pick(names[k], s.sleep && s.nap == k) { Climate.change(c, s.nap(k)) } } }
                AcPart.FRESH -> AcAir.entries.filter { plan == null || it in plan.airs }.forEach { a -> pick(a.name.lowercase().replaceFirstChar(Char::uppercase), s.fresh == a) { Climate.change(c, s.air(a)) } }
                AcPart.LIMIT -> { (0..3).forEach { k -> pick(if (k == 0) "Off" else "L$k", s.limit == k) { Climate.change(c, s.limit(k)) } }; head(say("Limits how much power the aircond draws", "Mengehadkan kuasa yang digunakan aircond")) }
                AcPart.TIMER -> { head(if (s.on) say("Turns off after", "Tutup selepas") else say("Turns on after", "Hidup selepas"))
                    if (own) { listOf(0, 1, 2, 4, 8, 16).forEach { k -> pick(lengthOf(k), AcClock.half == k) { AcClock.set(c, k) } }; head(say("The tablet runs this timer. It has to stay on and connected.", "Tablet yang jalankan pemasa ini. Ia perlu hidup dan bersambung.")) }
                    else (ClimateLink.device?.plan?.hours?.takeIf { it.isNotEmpty() } ?: listOf(0, 1, 2, 4, 8, 16)).filter { it in setOf(0, 1, 2, 4, 6, 8, 12, 16, 24) }.forEach { k -> pick(lengthOf(k), s.timer == k) { Climate.change(c, s.copy(timer = k)) } } }
                else -> {}
            }
        } }
}
