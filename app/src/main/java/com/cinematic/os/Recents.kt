package com.cinematic.os

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * CinematicOS's own recent apps: cards that lie on each other. Android gives an ordinary app no picture of what another app shows and no way to close it, so a card
 * carries what is really known: the app, when it was used, its song and its notifications. Sweeping a card away only takes it off this list.
 * Swipe up and hold opens them: the tablet's own list cannot be removed, so the launcher's own comes in its place as soon as the tablet's appears.
 */
object Recents {
    private var gone by mutableStateOf<Map<String, Long>>(emptyMap()); private var read = false
    private fun file(c: Context) = c.getSharedPreferences("recents", Context.MODE_PRIVATE)
    fun swept(c: Context): Map<String, Long> { if (!read) { read = true; gone = goneFrom(file(c).getString("gone", "").orEmpty()) }; return gone }
    private fun keep(c: Context, g: Map<String, Long>) { gone = g; file(c).edit().putString("gone", goneText(g)).apply() }
    fun sweep(c: Context, all: List<String>) { val now = System.currentTimeMillis(); keep(c, swept(c) + all.map { it to now }) }
    // ---- In place of the tablet's own list ----
    const val SHOW = "com.cinematic.os.RECENTS"
    /** Until when the next screen of the tablet's launcher is learned as its list of recent apps. */
    var learning = 0L; private set
    /** When they were asked for while the launcher itself still had to start. */
    var asked = 0L
    /** When Home was last asked for. A quick swipe passes the tablet's list on its way Home; then nothing is opened. */
    var home = 0L
    fun take(c: Context, on: Boolean) = file(c).edit().putBoolean("take", on).apply()
    fun takes(c: Context) = file(c).getBoolean("take", true)
    fun taught(c: Context) = file(c).getString("taught", "").orEmpty()
    fun learn(c: Context) { learning = SystemClock.uptimeMillis() + 15_000; file(c).edit().remove("taught").apply() }
    fun learned(c: Context, name: String) { learning = 0L; file(c).edit().putString("taught", name).apply() }

    fun opened(c: Context, pkg: String) { if (pkg in swept(c)) keep(c, gone - pkg) }
    /** Apps that came to the front in the last two days, as Android noted them. Read once, when the page opens. */
    fun seen(c: Context): List<Pair<String, Long>> { if (!hasUsageAccess(c)) return emptyList(); val now = System.currentTimeMillis(); val last = HashMap<String, Long>()
        runCatching { val list = c.getSystemService(UsageStatsManager::class.java).queryEvents(now - 48 * 3_600_000L, now); val e = UsageEvents.Event()
            while (list.hasNextEvent()) { list.getNextEvent(e); if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last[e.packageName] = e.timeStamp } }
        // An app that was stopped is not in the background any more. Android tells this much; whether it closed one to save memory it does not tell
        return last.toList().filter { (p, _) -> runCatching { c.packageManager.getApplicationInfo(p, 0).flags and ApplicationInfo.FLAG_STOPPED == 0 }.getOrDefault(true) } }
}

/** Swipe up from the lower edge and hold still: the recent apps. It only watches, and ends when the tablet takes the gesture for itself. */
fun Modifier.holdUp(on: Boolean, open: () -> Unit): Modifier = composed { val now by rememberUpdatedState(open); if (!on) return@composed this
    pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial); if (d.position.y < size.height - 44.dp.toPx()) return@awaitEachGesture
        var at = d.position; var since = SystemClock.uptimeMillis()
        while (true) { val e = withTimeoutOrNull(50) { awaitPointerEvent(PointerEventPass.Initial) }; val t = SystemClock.uptimeMillis()
            if (e != null) { val p = e.changes.firstOrNull { it.id == d.id } ?: break; if (!p.pressed) break; if ((p.position - at).getDistance() > 7.dp.toPx()) { at = p.position; since = t } }
            if (d.position.y - at.y > 64.dp.toPx() && t - since > 240) { now(); break } } } } }

/** Dust a card falls into when it is taken off. */
private class Puff(val x: Float, val y: Float, val w: Float, val h: Float, val color: Color) { val k = Animatable(0f); val grains = kotlin.random.Random(System.nanoTime()).let { r -> List(90) { floatArrayOf(r.nextFloat() - .5f, r.nextFloat() - .5f, r.nextFloat() - .5f, .35f + r.nextFloat() * .65f, r.nextFloat() * .35f) } } }
private fun DrawScope.puff(p: Puff) { for (g in p.grains) { val t = ((p.k.value - g[4]) / (1f - g[4])).coerceIn(0f, 1f); if (t <= 0f || t >= 1f) continue; val out = 1f - (1f - t) * (1f - t)
    drawCircle(lerp(p.color, Color.White, .35f).copy(alpha = (1f - t) * .8f), (1.2f + 3.2f * g[3] * (1f - t * .6f)).dp.toPx(), Offset(size.width / 2 + p.x + p.w * (g[0] * (.9f + .35f * out)) + g[2] * p.w * .12f * out, size.height / 2 + p.y + p.h * g[1] * .8f - p.h * .55f * out * g[3])) } }

@Composable
fun RecentApps(apps: List<App>, own: List<String>, depth: Int, soft: androidx.compose.ui.graphics.ImageBitmap?, dock: List<String>, open: (App) -> Unit, close: () -> Unit) {
    val c = LocalContext.current; val scope = rememberCoroutineScope(); val perf = LocalPerf.current; val calm = perf.level == AnimLevel.LOW || perf.reducedMotion
    var turn by remember { mutableIntStateOf(0) }; var allowed by remember { mutableStateOf(hasUsageAccess(c)) }
    WhileVisible(Unit) { allowed = hasUsageAccess(c); turn++ }
    val seen by produceState<List<Pair<String, Long>>?>(null, turn) { value = withContext(Dispatchers.IO) { Recents.seen(c) } }
    val gone = Recents.swept(c); val byKey = remember(apps) { apps.associateBy { it.pkg } }
    val list = remember(seen, own, gone, byKey) { seen?.let { recentApps(it, own, gone, byKey::containsKey, c.packageName) } }
    val ground = MaterialTheme.colorScheme.background; val ink = MaterialTheme.colorScheme.onBackground; val song = rememberNowPlaying(); val notes = MediaListener.active
    val density = LocalDensity.current.density; val quiet = remember { MutableInteractionSource() }
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { if (soft != null) { screenPicture(soft, Offset.Zero, size.width, size.height); drawRect(ground.copy(alpha = .42f)) } else drawRect(ground.copy(alpha = .88f)) }.clickable(quiet, null, onClick = close)) {
        val wide = maxWidth > maxHeight; val ratio = maxWidth / maxHeight; val one = CinematicThemeEngine.now.let { it == Skin.ONEUI || it == Skin.NOTHING }
        val high = if (wide && one) minOf(maxHeight * .5f, maxWidth * .5f / ratio) else if (wide) minOf(maxHeight * .6f, maxWidth * .58f / ratio) else minOf(maxHeight * .58f, maxWidth * .74f / ratio); val broad = high * ratio
        val px = with(LocalDensity.current) { broad.toPx() }; val tall = with(LocalDensity.current) { high.toPx() }
        val pos = remember { Animatable(0f) }; val come = remember { Animatable(if (calm) 1f else 0f) }; val n = list?.size ?: 0
        LaunchedEffect(list != null) { if (list != null) come.animateTo(1f, spring(.84f, 260f)) }
        LaunchedEffect(n) { if (n > 0 && pos.targetValue > n - 1) pos.animateTo(n - 1f, spring(.9f, 260f)) }
        val step = px * if (one) 1.02f else .62f; val puffs = remember { mutableStateListOf<Puff>() }; var clearing by remember { mutableStateOf(false) }
        val many by rememberUpdatedState(n); val from = remember { floatArrayOf(0f) }
        // Carried out at once, so that no step of the finger can come after its end
        val pull = rememberDraggableState { dx -> scope.launch(start = CoroutineStart.UNDISPATCHED) { val end = (many - 1).coerceAtLeast(0); val out = pos.value < 0f || pos.value > end; pos.snapTo((pos.value + dx / step * if (out) .35f else 1f).coerceIn(-.4f, end + .4f)) } }
        Box(Modifier.fillMaxSize().draggable(pull, Orientation.Horizontal, enabled = n > 0, onDragStarted = { from[0] = pos.value }, onDragStopped = { v -> val aim = restCard(from[0], pos.value, v / step, many); pos.animateTo(aim.toFloat(), spring(.88f, 210f), (v / step).takeIf { it * (aim - pos.value) > 0f } ?: 0f) }), Alignment.Center) {
            list?.forEachIndexed { i, r -> val app = byKey[r.pkg]; if (app != null) key(r.pkg) {
                val place = remember { Animatable(i.toFloat()) }; LaunchedEffect(i) { if (place.value != i.toFloat()) place.animateTo(i.toFloat(), spring(.86f, 240f)) }
                val lift = remember { Animatable(0f) }; val out = remember { Animatable(0f) }
                // It rises, leans back, shrinks and falls into dust; the others close the gap
                suspend fun fade() { if (calm) { out.animateTo(1f, tween(140)); return }
                    if (perf.particles) { val d = place.value - pos.value; val p = Puff(px * (.13f + if (d >= 0f) -.66f * (1f - exp(-.72f * d)) else -d * 1.06f), lift.value - tall * .12f, px * .92f, tall * .92f, Color(app.color)); puffs += p; scope.launch { p.k.animateTo(1f, tween(760, easing = LinearEasing)); puffs -= p } }
                    out.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
                fun sweep() { scope.launch { if (out.value > 0f) return@launch; SoundEngine.play(Fx.DISMISS); fade(); Recents.sweep(c, listOf(r.pkg)) } }
                LaunchedEffect(clearing) { if (clearing) { delay((abs(i - pos.value) * 70).toLong().coerceAtMost(420)); fade() } }
                val up = rememberDraggableState { dy -> scope.launch(start = CoroutineStart.UNDISPATCHED) { lift.snapTo((lift.value + dy * if (lift.value + dy > 0f) .25f else 1f).coerceAtMost(tall * .12f)) } }
                RecentCard(app, r, broad, high, song?.takeIf { it.app == app.real }, notes.count { it.packageName == app.real && !it.isOngoing },
                    { (1f - abs(place.value - pos.value) * 1.7f).coerceIn(0f, 1f) },
                    Modifier.zIndex(-i.toFloat()).graphicsLayer {
                        val d = place.value - pos.value; val k = come.value; val shrink = .075f * depth / 50f
                        if (one) { val o = out.value; translationX = px * 1.02f * d; translationY = lift.value - tall * (if (wide) .13f else .06f) + (1f - k) * tall * .1f - o * tall * .34f; rotationX = o * 26f; cameraDistance = 16f * density; val s = (1f - .12f * abs(d).coerceAtMost(1f)) * (1.1f - .1f * k) * (1f - .3f * o); scaleX = s; scaleY = s; alpha = k.coerceIn(0f, 1f) * (1f + lift.value / tall * .35f).coerceIn(0f, 1f) * (1f - o); return@graphicsLayer }
                        translationX = px * (.13f + if (d >= 0f) -.66f * (1f - exp(-.72f * d)) * k else -d * 1.06f); val o = out.value; translationY = lift.value + (1f - k) * tall * .10f - o * tall * .34f; rotationX = o * 26f; cameraDistance = 16f * density
                        val s = (if (d >= 0f) 1f - shrink * d.coerceAtMost(4f) else 1f) * (1.14f - .14f * k) * (1f - .3f * o); scaleX = s; scaleY = s
                        alpha = (if (d > 3f) (4f - d).coerceIn(0f, 1f) else 1f) * k.coerceIn(0f, 1f) * (1f + lift.value / tall * .35f).coerceIn(0f, 1f) * (1f - o)
                    }.draggable(up, Orientation.Vertical, onDragStopped = { v -> if (lift.value < -tall * .28f || v < -1400f * density) sweep() else scope.launch { lift.animateTo(0f, spring(.8f, 300f)) } }), ::sweep) { open(app) }
            } }
            Canvas(Modifier.fillMaxSize().zIndex(2f)) { puffs.forEach { puff(it) } }
            if (list != null && n == 0) Text(say("No recent apps", "Tiada app terkini"), color = ink.copy(alpha = .8f), fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        val favourites = if (one) dock.mapNotNull(byKey::get).take(if (wide) 7 else 4) else emptyList(); if (favourites.isNotEmpty() && maxHeight > 420.dp) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).clip(RoundedCornerShape(34.dp)).background(ink.copy(alpha = .14f)).padding(12.dp), Arrangement.spacedBy(14.dp)) { favourites.forEach { a -> Box(Modifier.clip(RoundedCornerShape(21.dp)).clickable { open(a) }.semantics { contentDescription = a.name }) { NormalIcon(a, 56.dp, 0) } } }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = if (favourites.isNotEmpty() && maxHeight > 420.dp) 126.dp else 30.dp), Arrangement.spacedBy(12.dp)) {
            if (n > 0) GlassChip(if (one) say("Close all", "Tutup semua") else say("Clear the list", "Kosongkan senarai"), icon = if (one) null else "close") { list?.let { l -> if (!clearing) { clearing = true; SoundEngine.play(Fx.DISMISS); scope.launch { delay(if (calm) 160 else 900); Recents.sweep(c, l.map { it.pkg }); clearing = false; close() } } } }
            if (!allowed) GlassChip(say("Also show apps opened elsewhere", "Tunjuk juga app dari tempat lain"), icon = "open") { runCatching { c.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
        }
    }
}

/** The colours of an icon as a soft wash: so few points that no shape is left. */
private fun wash(icon: ImageBitmap): ImageBitmap? = runCatching { val b = icon.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
    Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 3, 3, true), 48, 48, true).asImageBitmap() }.getOrNull()

@Composable
private fun RecentCard(app: App, r: Recent, w: Dp, h: Dp, song: NowPlaying?, notes: Int, near: () -> Float, modifier: Modifier, sweep: () -> Unit, open: () -> Unit) {
    val skin = CinematicThemeEngine.now; val ink = MaterialTheme.colorScheme.onBackground; val light = MaterialTheme.colorScheme.background.luminance() > .5f
    val radius = when (skin) { Skin.IOS -> 36.dp; Skin.NOTHING -> 22.dp; Skin.ONEUI -> 28.dp; else -> 30.dp }; val shape = RoundedCornerShape(radius)
    val white = skin == Skin.NOTHING && light && song == null; val on = if (white) Color(0xFF111111) else Color.White
    val (top, low) = remember(app.color, skin, light) { val base = Color(app.color).let { if (it.luminance() > .45f) lerp(it, Color(0xFF26406B), .7f) else it }
        if (skin == Skin.NOTHING) (if (light) Color.White to Color(0xFFE9E9E9) else Color(0xFF1B1B1B) to Color(0xFF0C0C0C)) else lerp(base, Color.White, .10f) to lerp(base, Color.Black, .46f) }
    val when_ = if (r.last > 0) say("Used ", "Digunakan ") + ago(r.last) else say("Opened from CinematicOS", "Dibuka dari CinematicOS"); val remove = say("Take off the list", "Buang dari senarai")
    Column(modifier.width(w).semantics(true) { contentDescription = "${app.name}. $when_"; customActions = listOf(CustomAccessibilityAction(remove) { sweep(); true }) }, Arrangement.spacedBy(12.dp)) {
        if (skin == Skin.ONEUI) Row(Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).background(ink.copy(alpha = .15f)).padding(start = 6.dp, end = 16.dp, top = 5.dp, bottom = 5.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { NormalIcon(app, 32.dp, 0); Text(app.name, Modifier.widthIn(max = 200.dp), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        else if (skin == Skin.NOTHING) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFD81921))); Text(app.name.uppercase(), color = ink, fontSize = 15.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        else Row(Modifier.padding(start = 10.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) { AppIcon(app, null, 34.dp)
            Text(app.name, Modifier.graphicsLayer { alpha = near() }, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Box(Modifier.size(w, h).softShadow(70, radius).clip(shape).background(Brush.verticalGradient(listOf(top, low))).border(1.dp, on.copy(alpha = .16f), shape).clickable(onClick = open), Alignment.Center) {
            val cover = song?.picture
            if (cover != null) { Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x22000000), Color(0xCC000000))))) }
            else if (skin == Skin.NOTHING) Canvas(Modifier.fillMaxSize()) { val s = 18.dp.toPx(); var y = s; while (y < size.height) { var x = s; while (x < size.width) { drawCircle(on.copy(alpha = .07f), 1.2.dp.toPx(), Offset(x, y)); x += s }; y += s } }
            else { val wash = remember(app.icon) { wash(app.icon) }; if (wash != null) Image(wash, null, Modifier.fillMaxSize().graphicsLayer { alpha = .34f }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High) }
            if (song == null) { val s = (h.value * .27f).coerceIn(64f, 132f).dp; if (skin == Skin.ONEUI || skin == Skin.NOTHING) NormalIcon(app, s, 0) else AppIcon(app, null, s) }
            if (notes > 0) Text(say(if (notes == 1) "1 notification" else "$notes notifications", "$notes notifikasi"), Modifier.align(Alignment.TopEnd).padding(18.dp).clip(RoundedCornerShape(50)).background(if (skin == Skin.NOTHING) Color(0xFFD81921) else Color(0x59000000)).padding(horizontal = 13.dp, vertical = 6.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Column(Modifier.align(if (song != null) Alignment.BottomStart else Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 20.dp), Arrangement.spacedBy(3.dp)) {
                if (song != null) { Text(song.title, color = on, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(song.artist, if (song.playing) say("Playing", "Sedang dimainkan") else say("Paused", "Dijeda")).filter { it.isNotBlank() }.joinToString(" · "), color = on.copy(alpha = .82f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                else Text(when_, color = on.copy(alpha = .8f), fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}
