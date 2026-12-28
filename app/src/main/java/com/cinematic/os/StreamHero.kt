package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private fun view(c: Context, url: String, pkg: String? = null) {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (listOfNotNull(pkg?.let { Intent(i).setPackage(it) }, i).none { runCatching { c.startActivity(it) }.isSuccess })
        Toast.makeText(c, say("Can't open this on this device", "Tidak boleh dibuka pada peranti ini"), Toast.LENGTH_SHORT).show()
}

/** The app the person chose for YouTube. [name] is null until one is chosen; [open] then asks first. YouTube is never opened in a browser. */
class Tube(val name: String?, val open: (String) -> Unit, val choose: () -> Unit)
val LocalTube = staticCompositionLocalOf { Tube(null, {}, {}) }

internal fun takers(c: Context, url: String) = runCatching { c.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE), android.content.pm.PackageManager.MATCH_ALL) }.getOrDefault(emptyList()).map { it.activityInfo }
/** Apps to choose from: those that take a YouTube link first, browsers left out. */
fun tubeApps(c: Context, apps: List<App>): List<App> {
    val browsers = takers(c, "https://example.com/").map { it.packageName }.toSet()
    val direct = takers(c, "https://www.youtube.com/watch?v=x").map { it.packageName }.toSet()
    return apps.filter { it.pkg !in browsers && it.pkg != c.packageName }.sortedByDescending { if (it.pkg in direct) 2 else if (it.real == "com.google.android.youtube") 1 else 0 }
}
/** Opens [url] in [app]. An app that does not take YouTube links simply opens, and the person is told. */
fun openTube(c: Context, app: App, url: String) {
    fun start(i: Intent?) = i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    // An app inside GBox or GSpace takes no links from outside, so only the app itself opens
    if (url.isNotEmpty() && !isShortcut(app.pkg)) {
        val uri = Uri.parse(url)
        val id = runCatching { uri.getQueryParameter("v") }.getOrNull()
        val part = takers(c, url).firstOrNull { it.packageName == app.pkg }
        if (start(Intent(Intent.ACTION_VIEW, uri).setPackage(app.pkg)) || part != null && start(Intent(Intent.ACTION_VIEW, uri).setClassName(part.packageName, part.name)) ||
            id != null && start(Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")).setPackage(app.pkg))) return
    }
    val opened = VirtualAppBridge.launch(c, app.pkg, app.name).ok
    if (!opened) Toast.makeText(c, say("${app.name} could not be opened", "${app.name} tidak dapat dibuka"), Toast.LENGTH_SHORT).show()
    else if (url.isNotEmpty()) Toast.makeText(c, say("${app.name} does not take video links, so only the app was opened", "${app.name} tidak menerima link video, jadi hanya app dibuka"), Toast.LENGTH_LONG).show()
}

/** Opens the store page of an app: the tablet's own store first, then any other, then the official website. */
private fun install(c: Context, pkg: String, web: String) {
    if (Shops.page(c, pkg)) return
    val tries = listOf(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")), Intent(Intent.ACTION_VIEW, Uri.parse(web)))
    if (tries.none { runCatching { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }) Toast.makeText(c, say("No store or browser could open this", "Tiada gedung app atau pelayar boleh membukanya"), Toast.LENGTH_SHORT).show()
}

@Composable
fun ContentPicture(t: Content, quality: Int, modifier: Modifier) {
    var spare by remember(t.key) { mutableStateOf(false) }
    AsyncImage(if (spare) t.spare else t.picture(quality), null, modifier, contentScale = ContentScale.Crop, onError = { spare = true })
}

/** Glass button on the dark picture. */
@Composable
private fun Glassy(click: () -> Unit, label: String? = null, main: Boolean = false, words: @Composable RowScope.() -> Unit) = CompositionLocalProvider(LocalContentColor provides Color.White) {
    Row(Modifier.height(48.dp).thinGlass(24.dp, main).clickable(onClick = click).semantics { label?.let { contentDescription = it } }.padding(horizontal = if (label == null) 20.dp else 13.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, words) }

/** The app behind a title: a known streaming service, or null for a source without an app here. */
private class Home(val name: String, val pkg: String, val web: String)
private fun homeOf(source: String, apps: List<App>): Home? = knownSource(source)?.let { Home(it.name, it.pkgs.first(), it.web) }
    ?: apps.firstOrNull { it.name == source }?.let { Home(it.name, it.pkg, "https://appgallery.huawei.com/") }
    ?: channels.entries.firstOrNull { it.value == source }?.let { Home(source, it.key, sites[it.key]?.home ?: "https://appgallery.huawei.com/") }

/** One scene of a poster. */
class Scene(val url: Any, val zoom: Float = 1f)
/** Two clean scenes of a video, without the writing its thumbnail carries. The third YouTube keeps is often the closing card, so it is not used. */
private suspend fun scenesOf(c: Context, video: String): List<Scene> = (1..2).mapNotNull { i ->
    val url = "https://i.ytimg.com/vi/$video/maxres$i.jpg"
    val r = c.imageLoader.execute(ImageRequest.Builder(c).data(url).size(1280, 720).build())
    // A missing picture comes as a small grey one
    if (((r as? coil.request.SuccessResult)?.drawable?.intrinsicWidth ?: 0) <= 400) null else Scene(url, overBars(c, "https://i.ytimg.com/vi/$video/mq$i.jpg"))
}
/** Films often carry black bars above and below. How much larger the scene must be for them to lie outside the screen, read from its small copy. */
private suspend fun overBars(c: Context, small: String): Float {
    val b = picture(c, small) ?: return 1f
    fun dark(y: Int) = (1..12).all { val p = b.getPixel(b.width * it / 13, y); maxOf(p shr 16 and 255, p shr 8 and 255, p and 255) < 26 }
    var top = 0; while (top < b.height / 4 && dark(top)) top++
    var low = 0; while (low < b.height / 4 && dark(b.height - 1 - low)) low++
    // Both sides, or it is simply a dark scene
    val bar = minOf(top, low) / b.height.toFloat()
    return if (bar in .03f..<.24f) 1f / (1f - 2f * bar) + .02f else 1f
}

/** A still picture that lives: it drifts slowly, and where YouTube keeps further scenes of the same video they take turns. No video is loaded. */
@Composable
fun MovingPoster(key: String, first: Scene, video: String, live: Boolean, modifier: Modifier, fallback: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val moving = live && LocalPerf.current.moving && LocalHomeAnim.current > 0
    var scenes by remember(key) { mutableStateOf(listOf(first)) }
    var at by remember(key) { mutableIntStateOf(0) }
    var asked by remember(key) { mutableStateOf(false) }
    // Mobile data only loads the one picture
    if (moving && LocalPerf.current.background && video.isNotEmpty() && !asked) LaunchedEffect(key) { delay(700); if (!metered(context)) scenesOf(context, video).let { if (it.isNotEmpty()) { scenes = it; at = 0 } }; asked = true }
    if (moving && scenes.size > 1) WhileVisible(key to scenes.size) { while (true) { delay(4200); at = (at + 1) % scenes.size } }
    val time = remember(key) { mutableFloatStateOf(0f) }
    val rest = LocalPerf.current.pause()
    if (moving) WhileVisible(rest) { var last = android.os.SystemClock.uptimeMillis(); while (true) { beat(rest); val t = android.os.SystemClock.uptimeMillis(); if (!scrolling) time.floatValue += (t - last).coerceAtMost(100) / 1000f; last = t } }
    Box(modifier.background(Color(0xFF05070D))) {
        fallback()
        FadeOver(scenes.getOrElse(at) { first }, 1300, Modifier.fillMaxSize()) { s ->
            val start = remember { time.floatValue }
            val way = remember { if (s.url.hashCode() % 2 == 0) 1f else -1f }
            AsyncImage(s.url, null, Modifier.fillMaxSize().graphicsLayer {
                val k = 1f - kotlin.math.cos((time.floatValue - start) / 13f * Math.PI.toFloat())
                scaleX = s.zoom * (1.05f + k * .055f); scaleY = scaleX; translationX = way * (k - 1f) * size.width * .022f; translationY = -k * size.height * .012f
            }, contentScale = ContentScale.Crop)
        }
    }
}

/**
 * What lies over the posters of the Movies tab: the apps, the title and its buttons. The posters themselves fill the screen behind it, and the
 * finger slides through them anywhere on this area. [active] is false when it is scrolled away, covered or another tab is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamHero(state: StreamState, config: StreamConfig, apps: List<App>, active: Boolean, tall: Dp, choose: (Source) -> Unit, add: () -> Unit, watch: Set<String>, keep: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val t = state.now
    val reel = state.reel
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    if (active && config.rotate && state.many) WhileVisible(listOf(t?.key, config.seconds, reel.held)) {
        if (t == null || state.alone >= 40 || reel.held) return@WhileVisible
        delay(maxOf(config.seconds, 8) * 1000L)
        state.alone++; reel.settle(1, calm, state::turn)
    }
    val tube = LocalTube.current; var details by remember(t?.key) { mutableStateOf(false) }; if (details && t != null) ContentDetails(t, config.quality, t.title in watch, { keep(t.title) }) { details = false }
    val home = t?.let { homeOf(it.source, apps) }
    val app = home?.let { h -> state.sources.firstOrNull { it.name == h.name }?.app ?: apps.firstOrNull { it.real == h.pkg || it.pkg == h.pkg } }
    PosterWords(reel, state.many, tall, { dir -> state.alone = 0; state.turn(dir) }, null,
        when { t == null -> ""; t.channel.isNotEmpty() && t.video.isNotEmpty() -> say("Picture: official channel of ", "Gambar: saluran rasmi ") + t.channel; t.show > 0 -> say("Picture: TVmaze", "Gambar: TVmaze"); else -> "" },
        state.list?.size ?: 0, state.list.orEmpty().indexOfFirst { it.key == t?.key }, foot = {
            // Five posters of this app, how far along they are, and what can be done with this one
            val list = state.list.orEmpty(); val at = list.indexOfFirst { it.key == t?.key }.coerceAtLeast(0); val first = (at / 5 * 5).coerceAtMost((list.size - 5).coerceAtLeast(0))
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Row(Modifier.weight(1f, false).then(if (list.size > 1) Modifier.thinGlass(24.dp) else Modifier).padding(8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(9.dp)) { list.drop(first).take(5).forEach { c -> val on = c.key == t?.key; val shape = RoundedCornerShape(14.dp); Box(Modifier.size(112.dp, 72.dp).clip(shape).then(if (on) Modifier.border(2.dp, Color.White, shape) else Modifier).clickable(onClickLabel = c.title) { state.alone = 0; state.show(c) }.semantics { contentDescription = c.title; selected = on }) { ContentPicture(c, 2, Modifier.fillMaxSize().graphicsLayer { alpha = if (on) 1f else .62f }) } } }
                if (t != null) Row(Modifier.padding(start = 16.dp), Arrangement.spacedBy(14.dp)) { val saved = t.title in watch; listOf(Triple(if (saved) "heartf" else "heart", if (saved) say("In watchlist", "Dalam senarai tonton") else say("Add to watchlist", "Tambah ke senarai tonton")) { keep(t.title) }, Triple("info", say("Details", "Butiran")) { details = true }).forEach { (icon, name, click) -> Box(Modifier.size(54.dp).thinGlass(27.dp).clickable(onClick = click).semantics { contentDescription = name }, Alignment.Center) { ModIcon(icon, 24.dp, Color.White) } } } }
                if (list.size > 1) { val k by animateFloatAsState((at + 1f) / list.size, tween(420), label = "place"); androidx.compose.foundation.Canvas(Modifier.size(150.dp, 3.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height); drawRoundRect(Color.White.copy(alpha = .28f), cornerRadius = r); drawRoundRect(Color.White, size = androidx.compose.ui.geometry.Size(size.width * k, size.height), cornerRadius = r) } } } }, top = {
        // The apps stand right below the tabs
        val all = state.sources; val at = all.indexOfFirst { it.name == state.source.name }; var open by remember { mutableStateOf(false) }
        fun step(by: Int) { if (all.isNotEmpty()) { state.alone = 0; choose(all[(at + by + all.size) % all.size]) } }
        // One pill with the name of the app; its list opens below it
        Box(Modifier.padding(top = 4.dp)) {
            val style = LocalSys.current.tabs; val ink = appInk(state.source.name, state.source.app); val tone by androidx.compose.animation.animateColorAsState(ink, tween(320), label = "app colour")
            Row(Modifier.height(48.dp).pillGround(style, tone), verticalAlignment = Alignment.CenterVertically) {
                @Composable fun arrow(icon: String, name: String, by: Int) = Box(Modifier.size(46.dp, 48.dp).clickable(enabled = all.size > 1) { step(by) }.semantics { contentDescription = name }, Alignment.Center) { LineIcon(icon, Color.White, 17.dp) }
                arrow("left", say("App before", "App sebelumnya"), -1)
                Row(Modifier.fillMaxHeight().widthIn(min = 132.dp).then(if (style == 2) Modifier.drawBehind { val w = 4.dp.toPx(); val i = 10.dp.toPx(); drawRoundRect(tone, androidx.compose.ui.geometry.Offset(i, size.height - w), androidx.compose.ui.geometry.Size(size.width - 2 * i, w), androidx.compose.ui.geometry.CornerRadius(w)) } else Modifier).clickable { open = true }.semantics(mergeDescendants = true) { contentDescription = say("Choose app, ", "Pilih app, ") + state.source.name }.padding(horizontal = 8.dp), Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    androidx.compose.animation.AnimatedContent(if (all.isEmpty()) say("Add a movie app", "Tambah app filem") else state.source.name, label = "source") { SheetText(it, if (style == 2) 24f else 21f, color = tone, weight = FontWeight.Bold) }; LineIcon("down", Color.White.copy(alpha = .85f), 15.dp) }
                arrow("right", say("Next app", "App seterusnya"), 1) }
            GlassMenu(open, { open = false }, 58.dp, dark = true) { all.forEach { s -> MenuLine(s.name, s.name == state.source.name, Color.White) { open = false; state.alone = 0; choose(s) } }; MenuLine(say("Add app", "Tambah app"), false, Color.White, "plus") { open = false; add() } }
        }
    }) {
        fun words(c: Content) = Words(c.key, c.title, (listOf(c.source) + c.facts).joinToString("  ·  "), c.short)
        val beside = remember(t?.key, state.list) { state.before()?.let(::words) to state.after()?.let(::words) }
        PosterTitle(reel, beside.first, if (t != null) words(t) else Words(null, when { state.sources.isEmpty() -> say("Add a movie app", "Tambah app filem"); state.failed && !online(context) -> say("No internet connection", "Tiada sambungan internet"); state.failed -> say("The posters could not load", "Poster tidak dapat dimuatkan")
            state.list?.isEmpty() == true -> say("Nothing new from this source", "Tiada yang baharu daripada sumber ini"); else -> say("Loading…", "Memuatkan…") }, "",
            if (state.sources.isEmpty()) say("Press + and choose the apps you watch in. Only their titles are shown here.", "Tekan + dan pilih app yang awak guna. Hanya tajuk daripada app itu dipaparkan di sini.") else ""), beside.second)
        if (state.failed) Glassy({ state.again++ }) { Text(say("Try again", "Cuba lagi")) }
        if (t != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val youtube = home?.name == "YouTube"
            if (home != null) Glassy({ if (youtube) { if (tube.name != null) tube.open("") else tube.choose() } else if (app != null) openApp(app) else install(context, home.pkg, home.web) }, main = true) {
                Text(if (youtube) tube.name?.let { say("Open ", "Buka ") + it } ?: say("Choose YouTube app", "Pilih app YouTube") else (if (app != null) say("Open ", "Buka ") else say("Install ", "Pasang ")) + home.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
            }
            Glassy({ details = true }) { Text(say("Details", "Butiran")) }
            if (youtube && tube.name != null) Glassy(tube.choose) { Text(say("Change app", "Tukar app")) }
        }
    }
}

/** The area over a full-screen poster, used by the Movies and Kids tabs: [top] below the tabs, words at the bottom left, dots at the bottom right. */
@Composable
fun PosterWords(reel: Reel, many: Boolean, tall: Dp, turn: (Int) -> Unit, tap: (() -> Unit)?, credit: String, count: Int, at: Int, foot: (@Composable () -> Unit)? = null, top: @Composable () -> Unit = {}, words: @Composable ColumnScope.() -> Unit) {
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = tall).posterDrag(reel, many, calm, turn).then(if (tap == null) Modifier else Modifier.posterTap(say("Open", "Buka"), tap)), Alignment.BottomStart) {
            val wide = maxWidth > 760.dp
            val room = if (wide) minOf(maxWidth * .6f, 700.dp) else maxWidth
            Column(Modifier.fillMaxWidth().heightIn(min = tall), Arrangement.SpaceBetween) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 24.dp)) { top() }
                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.widthIn(max = room), Arrangement.spacedBy(16.dp), content = words)
                    foot?.invoke()
                    Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(credit, Modifier.weight(1f), color = Color.White.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        if (foot == null) ReelDots(count, at)
                    }
                }
            }
        }
    }
}

/** The words of one poster. */
class Words(val key: String?, val title: String, val line: String = "", val about: String = "")
/**
 * The title in large letters with a line and a few words below it. The words of the two posters beside it are there as well, outside the screen, and come in
 * together with their poster, so there is never a moment without a title. The height goes over from one to the other on the way, and nothing jumps.
 */
@Composable
fun PosterTitle(reel: Reel, before: Words?, now: Words, after: Words?) {
    val base = reel.base
    // Words that no slide brought, for one after a press in the row below, rise a little
    val last = remember { arrayOfNulls<Any>(2) }
    val slid = remember(now.key, now.title) { val s = last[0] != null && last[1] != base; last[0] = now; last[1] = base; s }
    SideEffect { last[1] = base }
    val rise = remember(now.key, now.title) { Animatable(if (slid) 1f else 0f) }
    LaunchedEffect(now.key, now.title) { if (rise.value < 1f) rise.animateTo(1f, tween(260)) }
    // With two posters the same one lies on both sides
    val both = before != null && before.key == after?.key
    val sides = listOf(-1 to before, 0 to now, 1 to after).filter { (place, w) -> w != null && (place == 0 || w.key != now.key) }.distinctBy { it.second!!.key }
    Layout({ sides.forEach { (place, w) -> key(w!!.key) { TitleBlock(w, place == 0) } } }) { list, limits ->
        val rows = list.map { it.measure(limits.copy(minWidth = 0, minHeight = 0)) }
        val away = reel.at.value - base
        val middle = rows[sides.indexOfFirst { it.first == 0 }].height
        val beside = sides.indexOfFirst { it.first == if (away > 0 && !both) 1 else -1 }.takeIf { it >= 0 }?.let { rows[it].height } ?: middle
        val high = (middle + (beside - middle) * abs(away).coerceIn(0f, 1f)).roundToInt()
        layout(limits.maxWidth, high) {
            rows.forEachIndexed { i, r ->
                val place = sides[i].first
                r.placeWithLayer(0, high - r.height) {
                    val off = reel.at.value - reel.base
                    val x = (if (both && place == -1 && off > 0) 1 else place) - off
                    translationX = x * reel.step * .62f
                    alpha = (1f - abs(x) * 1.7f).coerceIn(0f, 1f) * if (place == 0) rise.value else 1f
                    translationY = if (place == 0) (1f - rise.value) * 16.dp.toPx() else 0f
                }
            }
        }
    }
}
@Composable
private fun TitleBlock(w: Words, seen: Boolean) {
    val shade = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = .55f), androidx.compose.ui.geometry.Offset(0f, 2f), 18f)
    // Title, line and story come up one after the other
    val calm = !LocalMoves.current.travels; val k = remember { Animatable(if (seen && !calm) 0f else 1f) }; LaunchedEffect(Unit) { if (k.value < 1f) k.animateTo(1f, tween(620)) }
    fun Modifier.late(i: Int) = graphicsLayer { val p = ((k.value - i * .2f) / .6f).coerceIn(0f, 1f); alpha = p; translationY = (1f - p) * 22.dp.toPx() }
    // The words outside the screen are not read out
    Column(if (seen) Modifier else Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val size = when { w.title.length <= 18 -> MaterialTheme.typography.displayLarge; w.title.length <= 30 -> MaterialTheme.typography.displayMedium; w.title.length <= 52 -> MaterialTheme.typography.displaySmall; else -> MaterialTheme.typography.headlineMedium }
        Text(w.title, Modifier.late(0), fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = size.copy(shadow = shade))
        if (w.line.isNotEmpty()) Text(w.line, Modifier.late(1), color = Color.White.copy(alpha = .9f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge.copy(shadow = shade))
        if (w.about.isNotEmpty()) Text(w.about, Modifier.late(2), color = Color.White.copy(alpha = .86f), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge.copy(shadow = shade))
    }
}

@Composable
private fun ContentDetails(t: Content, quality: Int, saved: Boolean, keep: () -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    val context = LocalContext.current
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 860.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Row(Modifier.height(400.dp)) {
            if (t.poster.isNotEmpty()) AsyncImage(t.poster, null, Modifier.width(270.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(24.dp), Arrangement.spacedBy(12.dp)) {
                if (t.poster.isEmpty()) ContentPicture(t, quality, Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(Radius.medium)))
                Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                Text((listOf(t.source, t.channel).distinct() + t.facts).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                Column(Modifier.weight(1f).smoothScroll()) { Text(t.about.ifBlank { say("The source gave no description.", "Sumber ini tidak memberi sinopsis.") }) }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(keep) { Text(if (saved) say("In watchlist", "Dalam senarai tonton") else say("Add to watchlist", "Tambah ke senarai tonton")) }
                    if (t.link.isNotEmpty() && (t.video.isEmpty() || t.poster.isNotEmpty())) TextButton({ view(context, t.link) }) { Text(if (t.source == "iTunes") "iTunes" else "TVmaze") }
                    TextButton(close) { Text(say("Close", "Tutup")) }
                }
            }
        }
    }
}

@Composable
private fun RowTitle(text: String) = Text(text, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)

/** A card that grows a little under a finger, a pointer or the keyboard. Tap shows it in the hero, hold opens the details. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContentCard(t: Content, tall: Boolean, quality: Int, on: Boolean, info: () -> Unit, pick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val lit = touch.collectIsFocusedAsState().value || touch.collectIsHoveredAsState().value || touch.collectIsPressedAsState().value
    val grow by animateFloatAsState(if (lit) 1.045f else 1f, tween(180), label = "card")
    val colors = MaterialTheme.colorScheme
    val width = if (tall) 168.dp else 280.dp
    Column(Modifier.width(width).graphicsLayer { scaleX = grow; scaleY = grow }.clip(RoundedCornerShape(Radius.medium)).hoverable(touch).combinedClickable(touch, null, onLongClick = info, onClick = pick), Arrangement.spacedBy(3.dp)) {
        val shape = RoundedCornerShape(Radius.medium)
        Box(Modifier.size(width, if (tall) 242.dp else 158.dp).clip(shape).background(colors.surfaceVariant).border(if (on || lit) 2.dp else 0.dp, if (on) colors.primary else if (lit) Color.White.copy(alpha = .7f) else Color.Transparent, shape)) {
            if (tall && t.poster.isNotEmpty()) AsyncImage(t.poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else ContentPicture(t, if (quality == 1) 0 else quality, Modifier.fillMaxSize())
        }
        Text(t.title, Modifier.padding(horizontal = 4.dp), color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        Text((listOf(t.source) + t.facts.filter { !it.endsWith("min") }.take(3)).joinToString(" · "), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp), color = colors.onBackground.copy(alpha = .66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ContentRow(title: String, list: List<Content>, tall: Boolean, quality: Int, now: String?, info: (Content) -> Unit, pick: (Content) -> Unit) {
    if (list.isEmpty()) return
    Column(Modifier.reveal(), Arrangement.spacedBy(10.dp)) {
        if (title.isNotEmpty()) RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) {
            items(list, key = { it.key }, contentType = { if (tall) 1 else 0 }) { t -> ContentCard(t, tall, quality, t.key == now, { info(t) }) { pick(t) } }
        }
    }
}

/** All posters of the chosen app in one row; the one on show has an edge. */
@Composable
fun PosterRow(state: StreamState, quality: Int, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    val list = state.list.orEmpty()
    if (list.size > 1) ContentRow(say("Posters from ", "Poster daripada ") + state.source.name, list, false, quality, state.now?.key, { info = it }, pick)
}

/** The categories in one row of names; only the opened one is loaded. */
@Composable
fun CategoryRow(sources: List<Source>, quality: Int, now: String?, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    val context = LocalContext.current
    var at by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(1) }
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    if (sources.none { it.guide.isNotEmpty() }) return
    val feed = rememberFeed(Triple(at, if (at == 9) watch else null, sources.map { it.name })) { loadCategory(context, at, watch, sources) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { categories.forEach { (i, name) -> GlassChip(name, at == i) { at = i } } }
        val list = feed.data
        // Room for the row stays the same while it loads, so nothing jumps
        Box(Modifier.fillMaxWidth().heightIn(min = 296.dp)) {
            if (list == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (feed.failed) { Text(say("Could not load. Check the internet connection.", "Tidak dapat dimuatkan. Semak sambungan internet."), color = MaterialTheme.colorScheme.onBackground); TextButton(feed.retry) { Text(say("Try again", "Cuba lagi")) } }
                else { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text(say("Loading…", "Memuatkan…"), color = MaterialTheme.colorScheme.onBackground) }
            } else if (list.isEmpty()) Text(if (at == 9) say("Add shows to your watchlist and matching titles appear here.", "Tambah drama ke senarai tonton, dan tajuk yang sepadan akan keluar di sini.") else say("Your apps list nothing here lately.", "App anda tiada senarai baharu di sini buat masa ini."), color = MaterialTheme.colorScheme.onBackground)
            else ContentRow("", list, true, quality, now, { info = it }, pick)
        }
    }
}

@Composable
fun LibraryRows(quality: Int, now: String?, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    if (FilmShelf.picked.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(20.dp)) {
        ContentRow(say("Recently selected", "Baru dipilih"), FilmShelf.picked.take(15), false, quality, now, { info = it }, pick)
    }
}

class StreamKeys(val rotate: (Boolean) -> Unit, val seconds: (Int) -> Unit, val saver: (Boolean) -> Unit, val picture: (Int) -> Unit)

@Composable
fun ColumnScope.StreamSettings(config: StreamConfig, set: StreamKeys) {
    val context = LocalContext.current
    val tube = LocalTube.current
    PanelRow(say("App for YouTube", "App untuk YouTube"), tube.name ?: say("Not chosen yet", "Belum dipilih"), "play", Color(0xFFD8475C)) { tube.choose() }
    PanelSwitch(say("Change by itself", "Tukar sendiri"), say("Slides to the next poster after a while", "Beralih ke poster seterusnya selepas seketika"), config.rotate, set.rotate)
    if (config.rotate) { val times = listOf(8, 12, 20, 30); PanelChoice(say("Time for each poster", "Masa setiap poster"), times.map { "${it}s" }, times.indexOf(config.seconds).coerceAtLeast(0)) { set.seconds(times[it]) } }
    PanelSwitch(say("Data saver", "Jimat data"), say("Small pictures and one scene for each poster", "Gambar kecil dan satu adegan bagi setiap poster"), config.saver, set.saver)
    PanelChoice(say("Picture quality", "Kualiti gambar"), listOf(say("Automatic", "Automatik"), say("Sharpest", "Paling jelas"), say("Small", "Kecil")), config.picture, set.picture)
    PanelRow(say("Clear saved posters", "Kosongkan poster yang disimpan"), say("Saved pictures and lists", "Gambar dan senarai yang disimpan"), "restore", Color(0xFF7A7F8A)) { Toast.makeText(context, say("Freed ", "Dikosongkan ") + formatBytes(clearPreviews(context)), Toast.LENGTH_SHORT).show() }
    PanelRow(say("Clear recently selected", "Kosongkan baru dipilih"), say("The row in the Movies tab", "Baris dalam tab Filem"), "close", Color(0xFFC8553D)) { FilmShelf.forget(context); Toast.makeText(context, say("Cleared", "Dikosongkan"), Toast.LENGTH_SHORT).show() }
    Text(say("The streaming services share no catalogue with other apps. The posters come from TVmaze and from the services' official YouTube channels; no video is played.",
        "Perkhidmatan strim tidak berkongsi katalog dengan app lain. Poster datang daripada TVmaze dan saluran YouTube rasmi perkhidmatan itu; tiada video dimainkan."),
        Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = LocalContentColor.current.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
}
