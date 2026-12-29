package com.cinematic.os

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * CinematicOS's own recent apps: cards that lie on each other. Android gives an ordinary app no picture of what another app shows and no way to close it, so a card
 * carries what is really known: the app, when it was used, its song and its notifications. Sweeping a card away only takes it off this list.
 */
object Recents {
    private var gone by mutableStateOf<Map<String, Long>>(emptyMap()); private var read = false
    private fun file(c: Context) = c.getSharedPreferences("recents", Context.MODE_PRIVATE)
    fun swept(c: Context): Map<String, Long> { if (!read) { read = true; gone = goneFrom(file(c).getString("gone", "").orEmpty()) }; return gone }
    private fun keep(c: Context, g: Map<String, Long>) { gone = g; file(c).edit().putString("gone", goneText(g)).apply() }
    fun sweep(c: Context, all: List<String>) { val now = System.currentTimeMillis(); keep(c, swept(c) + all.map { it to now }) }
    fun opened(c: Context, pkg: String) { if (pkg in swept(c)) keep(c, gone - pkg) }
    /** Apps that came to the front in the last two days, as Android noted them. Read once, when the page opens. */
    fun seen(c: Context): List<Pair<String, Long>> { if (!hasUsageAccess(c)) return emptyList(); val now = System.currentTimeMillis(); val last = HashMap<String, Long>()
        runCatching { val list = c.getSystemService(UsageStatsManager::class.java).queryEvents(now - 48 * 3_600_000L, now); val e = UsageEvents.Event()
            while (list.hasNextEvent()) { list.getNextEvent(e); if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last[e.packageName] = e.timeStamp } }
        return last.toList() }
}

@Composable
fun RecentApps(apps: List<App>, own: List<String>, depth: Int, soft: androidx.compose.ui.graphics.ImageBitmap?, open: (App) -> Unit, close: () -> Unit) {
    val c = LocalContext.current; val scope = rememberCoroutineScope(); val perf = LocalPerf.current; val calm = perf.level == AnimLevel.LOW || perf.reducedMotion
    var turn by remember { mutableIntStateOf(0) }; var allowed by remember { mutableStateOf(hasUsageAccess(c)) }
    WhileVisible(Unit) { allowed = hasUsageAccess(c); turn++ }
    val seen by produceState<List<Pair<String, Long>>?>(null, turn) { value = withContext(Dispatchers.IO) { Recents.seen(c) } }
    val gone = Recents.swept(c); val byKey = remember(apps) { apps.associateBy { it.pkg } }
    val list = remember(seen, own, gone, byKey) { seen?.let { recentApps(it, own, gone, byKey::containsKey, c.packageName) } }
    val ground = MaterialTheme.colorScheme.background; val ink = MaterialTheme.colorScheme.onBackground; val song = rememberNowPlaying(); val notes = MediaListener.active
    val density = LocalDensity.current.density; val quiet = remember { MutableInteractionSource() }
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { if (soft != null) { screenPicture(soft, Offset.Zero, size.width, size.height); drawRect(ground.copy(alpha = .42f)) } else drawRect(ground.copy(alpha = .88f)) }.clickable(quiet, null, onClick = close)) {
        val wide = maxWidth > maxHeight; val ratio = maxWidth / maxHeight
        val high = if (wide) minOf(maxHeight * .6f, maxWidth * .58f / ratio) else minOf(maxHeight * .58f, maxWidth * .74f / ratio); val broad = high * ratio
        val px = with(LocalDensity.current) { broad.toPx() }; val tall = with(LocalDensity.current) { high.toPx() }
        val pos = remember { Animatable(0f) }; val come = remember { Animatable(if (calm) 1f else 0f) }; val n = list?.size ?: 0
        LaunchedEffect(list != null) { if (list != null) come.animateTo(1f, spring(.84f, 260f)) }
        LaunchedEffect(n) { if (n > 0 && pos.targetValue > n - 1) pos.animateTo(n - 1f, spring(.9f, 260f)) }
        val step = px * .62f
        val many by rememberUpdatedState(n); val from = remember { floatArrayOf(0f) }
        // Carried out at once, so that no step of the finger can come after its end
        val pull = rememberDraggableState { dx -> scope.launch(start = CoroutineStart.UNDISPATCHED) { val end = (many - 1).coerceAtLeast(0); val out = pos.value < 0f || pos.value > end; pos.snapTo((pos.value + dx / step * if (out) .35f else 1f).coerceIn(-.4f, end + .4f)) } }
        Box(Modifier.fillMaxSize().draggable(pull, Orientation.Horizontal, enabled = n > 0, onDragStarted = { from[0] = pos.value }, onDragStopped = { v -> val aim = restCard(from[0], pos.value, v / step, many); pos.animateTo(aim.toFloat(), spring(.88f, 210f), (v / step).takeIf { it * (aim - pos.value) > 0f } ?: 0f) }), Alignment.Center) {
            list?.forEachIndexed { i, r -> val app = byKey[r.pkg]; if (app != null) key(r.pkg) {
                val place = remember { Animatable(i.toFloat()) }; LaunchedEffect(i) { if (place.value != i.toFloat()) place.animateTo(i.toFloat(), spring(.86f, 240f)) }
                val lift = remember { Animatable(0f) }
                fun sweep() = scope.launch { lift.animateTo(-tall * 1.6f, tween(230)); Recents.sweep(c, listOf(r.pkg)) }
                val up = rememberDraggableState { dy -> scope.launch(start = CoroutineStart.UNDISPATCHED) { lift.snapTo((lift.value + dy * if (lift.value + dy > 0f) .25f else 1f).coerceAtMost(tall * .12f)) } }
                RecentCard(app, r, broad, high, song?.takeIf { it.app == app.real }, notes.count { it.packageName == app.real && !it.isOngoing },
                    { (1f - abs(place.value - pos.value) * 1.7f).coerceIn(0f, 1f) },
                    Modifier.zIndex(-i.toFloat()).graphicsLayer {
                        val d = place.value - pos.value; val k = come.value; val shrink = .075f * depth / 50f
                        translationX = px * (.13f + if (d >= 0f) -.66f * (1f - exp(-.72f * d)) * k else -d * 1.06f); translationY = lift.value + (1f - k) * tall * .10f
                        val s = (if (d >= 0f) 1f - shrink * d.coerceAtMost(4f) else 1f) * (1.14f - .14f * k); scaleX = s; scaleY = s
                        alpha = (if (d > 3f) (4f - d).coerceIn(0f, 1f) else 1f) * k.coerceIn(0f, 1f) * (1f + lift.value / tall * .55f).coerceIn(0f, 1f)
                    }.draggable(up, Orientation.Vertical, onDragStopped = { v -> if (lift.value < -tall * .28f || v < -1400f * density) sweep() else scope.launch { lift.animateTo(0f, spring(.8f, 300f)) } }), ::sweep) { open(app) }
            } }
            if (list != null && n == 0) Text(say("No recent apps", "Tiada app terkini"), color = ink.copy(alpha = .8f), fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp), Arrangement.spacedBy(12.dp)) {
            if (n > 0) GlassChip(say("Clear the list", "Kosongkan senarai"), icon = "close") { list?.let { l -> scope.launch { if (!calm) come.animateTo(0f, tween(200)); Recents.sweep(c, l.map { it.pkg }); close() } } }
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
        Row(Modifier.padding(start = 10.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) { AppIcon(app, null, 34.dp)
            Text(app.name, Modifier.graphicsLayer { alpha = near() }, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Box(Modifier.size(w, h).softShadow(70, radius).clip(shape).background(Brush.verticalGradient(listOf(top, low))).border(1.dp, on.copy(alpha = .16f), shape).clickable(onClick = open), Alignment.Center) {
            val cover = song?.picture
            if (cover != null) { Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x22000000), Color(0xCC000000))))) }
            else if (skin == Skin.NOTHING) Canvas(Modifier.fillMaxSize()) { val s = 18.dp.toPx(); var y = s; while (y < size.height) { var x = s; while (x < size.width) { drawCircle(on.copy(alpha = .07f), 1.2.dp.toPx(), Offset(x, y)); x += s }; y += s } }
            else { val wash = remember(app.icon) { wash(app.icon) }; if (wash != null) Image(wash, null, Modifier.fillMaxSize().graphicsLayer { alpha = .34f }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High) }
            if (song == null) AppIcon(app, null, (h.value * .27f).coerceIn(64f, 132f).dp)
            if (notes > 0) Text(say(if (notes == 1) "1 notification" else "$notes notifications", "$notes notifikasi"), Modifier.align(Alignment.TopEnd).padding(18.dp).clip(RoundedCornerShape(50)).background(if (skin == Skin.NOTHING) Color(0xFFD81921) else Color(0x59000000)).padding(horizontal = 13.dp, vertical = 6.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Column(Modifier.align(if (song != null) Alignment.BottomStart else Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 20.dp), Arrangement.spacedBy(3.dp)) {
                if (song != null) { Text(song.title, color = on, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(song.artist, if (song.playing) say("Playing", "Sedang dimainkan") else say("Paused", "Dijeda")).filter { it.isNotBlank() }.joinToString(" · "), color = on.copy(alpha = .82f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                else Text(when_, color = on.copy(alpha = .8f), fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}
