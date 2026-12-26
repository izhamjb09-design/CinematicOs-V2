package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The Kids tab: a preview of the real YouTube Kids app, wherever it lives: on Android itself, or inside GBox or GSpace. No website,
 * browser, web view or other player is used. Android lets no launcher show another app's moving picture, so the preview uses what YouTube
 * Kids shares through Android's media controls, and posters of well-known programmes from their makers' official channels.
 */

class KidsEntry(val target: App?, val open: () -> Unit, val choose: () -> Unit)

private fun start(c: Context, i: Intent, sorry: String) { if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) Toast.makeText(c, sorry, Toast.LENGTH_LONG).show() }
/** Only Huawei's own store app, no web page. */
fun openStore(c: Context, pkg: String) = start(c, Intent(Intent.ACTION_VIEW, Uri.parse("appmarket://details?id=$pkg")).setPackage("com.huawei.appmarket"), say("AppGallery could not open. Search for the app there yourself.", "AppGallery tidak dapat dibuka. Cari app itu sendiri di sana."))
fun openHomeSetting(c: Context) = start(c, Intent(Settings.ACTION_HOME_SETTINGS), say("Not available on this device", "Tidak tersedia pada peranti ini"))

/** Apps the person may point at. Browsers, and shortcuts made by them, are left out: those would open a website. */
fun kidsChoices(c: Context, apps: List<App>): List<App> {
    val browsers = takers(c, "https://example.com/").map { it.packageName }.toSet()
    // A helper such as Shortcut Maker owns the shortcuts it makes, so those of other apps count as well; only the containers themselves do not
    return apps.filter { a -> val owner = ownerOf(a.pkg); owner !in browsers && (isShortcut(a.pkg) || !VirtualAppBridge.isHost(owner)) }
        .sortedByDescending { if (it.real == YT_KIDS) 2 else if (it.name.contains("kids", true)) 1 else 0 }
}

/** A children's programme with its maker's official channel. [word]: must be in the title when the channel shows other programmes too. */
class KidsShow(val name: String, val maker: String, val channel: String, val word: String = "")
/** Channel numbers were checked against the channel pages on 25 and 26 December 2026. */
private val shows = listOf(
    KidsShow("Upin & Ipin", "Les' Copaque Production", "UCR1c65UsjpaVgcLKa7eM1tg", "ipin"), KidsShow("BoBoiBoy", "Monsta", "UCfqDvjXc2jbAzaeqlIggkkg", "boboiboy"), KidsShow("BabyBus", "BabyBus", "UC5v3gjCQLFeg8eBXO7ShdpQ"),
    KidsShow("Omar & Hana", "Omar & Hana", "UCiZL26ScfRZDdEAkkPJgJbA"), KidsShow("Didi & Friends", "Didi & Friends", "UCr9QW8w8CvVAe3MSWZCAn-Q"), KidsShow("Ejen Ali", "Ejen Ali", "UC42ZduLx6o3Nqg04kMuMCEw"),
    KidsShow("CoComelon", "CoComelon", "UCbCmjCuTUZos6Inko4u57UQ"), KidsShow("Shaun the Sheep", "Aardman", "UCS7H8U-n5mINVJjJsaRtGHg"), KidsShow("Peppa Pig", "Peppa Pig", "UCAOtE1V7Ots4DjM8JLlrYgg"),
    KidsShow("Numberblocks", "Numberblocks", "UCPlwvN0w4qFSP1FllALB92w"), KidsShow("Pinkfong", "Pinkfong", "UCcdwLMPsaU2ezNSJU1nFoBQ"), KidsShow("Super Simple Songs", "Super Simple", "UCLsooMJoIpl_7ux2jvdPB-Q"))
private val ADVERT = Regex("\\bpromo|\\biklan|giveaway", RegexOption.IGNORE_CASE)

/** The programme with the picture of its newest official video. Only the picture and the title are used; the video is never played here. */
class KidsPoster(val show: KidsShow, val video: String, val title: String) { val wide get() = "https://i.ytimg.com/vi/$video/hq720.jpg"; val small get() = "https://i.ytimg.com/vi/$video/hqdefault.jpg" }
suspend fun loadKidsPosters(c: Context): List<KidsPoster> = coroutineScope {
    shows.map { s -> async {
        for (long in listOf(true, false)) try {
            val list = parseTrailers(Feeds.channel(c, s.channel, long), s.maker).filter { !ADVERT.containsMatchIn(it.title) }
            (list.firstOrNull { s.word.isEmpty() || s.word in it.title.lowercase() } ?: list.firstOrNull())?.let { return@async KidsPoster(s, it.id, it.title) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        null
    } }.awaitAll().filterNotNull()
}

/** One poster of the Kids tab: a video that was played in YouTube Kids, or a programme. */
class KidsSlide(val key: String, val clip: KidsSeen.Clip?, val art: java.io.File?, val poster: KidsPoster?) {
    val name get() = clip?.title ?: poster?.show?.name.orEmpty()
    /** The same poster in the form the backdrop of the Movies tab reads. */
    fun content() = Content(key, name, "YouTube Kids", poster?.show?.maker ?: clip?.channel.orEmpty(), emptyList(), poster?.title.orEmpty(), art?.let { "file://" + it.path }.orEmpty(), "", poster?.video.orEmpty(), true, "")
}
class KidsPage {
    var at by mutableIntStateOf(0); var slides by mutableStateOf<List<KidsSlide>>(emptyList()); var posters by mutableStateOf<List<KidsPoster>>(emptyList())
    var failed by mutableStateOf(false); var again by mutableIntStateOf(0)
    fun slide(offset: Int) = slides.getOrNull((at + offset).mod(slides.size.coerceAtLeast(1)))
    /** What the backdrop shows. */
    val film = StreamState(Source("YouTube Kids", listOf(YT_KIDS), "", emptyList(), ""))
}

/** What the preview shows: the last videos YouTube Kids shared with Android, then posters of well-known programmes. */
@Composable
fun rememberKidsPage(on: Boolean, app: App?): KidsPage {
    val context = LocalContext.current
    val page = remember { KidsPage() }
    remember { KidsSeen.open(context); true }
    SideEffect { KidsSeen.target = app?.pkg.orEmpty() }
    if (on) LaunchedEffect(page.again) {
        if (page.posters.isNotEmpty()) return@LaunchedEffect
        page.failed = false
        page.posters = try { loadKidsPosters(context) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        page.failed = page.posters.isEmpty()
    }
    val seen = KidsSeen.list
    val slides = remember(seen, page.posters, app == null) {
        if (app == null) emptyList() else seen.filter { it.art.isNotEmpty() }.take(3).mapNotNull { v -> KidsSeen.picture(context, v)?.let { KidsSlide(v.key, v, it, null) } } + page.posters.map { KidsSlide(it.video, null, null, it) }
    }
    LaunchedEffect(slides) { page.slides = slides; page.at = 0 }
    val now = page.slide(0)
    SideEffect { if (page.film.now?.key != now?.key) page.film.now = now?.content() }
    return page
}

/** Whether [pkg] says it takes links to one YouTube Kids video. An app that takes any website, such as a browser, does not count. */
private fun takesKids(c: Context, link: String, pkg: String): Boolean {
    fun takes(url: String) = runCatching { c.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg), 0).any { it.activityInfo.exported } }.getOrDefault(false)
    return takes(link) && !takes("https://example.com/")
}
/**
 * Opens YouTube Kids on the chosen programme where Android can hand it over. Inside GBox and GSpace it cannot: Android sees only the container,
 * so the app opens and the programme's name waits in the clipboard for its search.
 */
fun openKidsShow(c: Context, app: App, name: String, video: String, open: () -> Unit) {
    val owner = ownerOf(app.pkg)
    if (video.isNotEmpty()) for (link in listOf("https://www.youtubekids.com/watch?v=$video", "https://www.youtube.com/watch?v=$video")) {
        // The container's own route counts only for links that belong to YouTube Kids alone
        if (isShortcut(app.pkg) && "youtubekids" !in link || !takesKids(c, link, owner)) continue
        if (runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(owner).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) { KidsSeen.start(c, app.pkg); return }
    }
    open()
    if (name.isEmpty()) return
    c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("kids", name))
    val place = VirtualAppBridge.hosts.find { it.pkg == VirtualAppBridge.mainOf(owner) }?.name
    Toast.makeText(c, if (place != null) say("$place takes no links to a programme. \"$name\" is copied: paste it in the search of YouTube Kids.", "$place tidak menerima link rancangan. \"$name\" sudah disalin: tampal di carian YouTube Kids.")
        else say("\"$name\" is copied: paste it in the search of YouTube Kids.", "\"$name\" sudah disalin: tampal di carian YouTube Kids."), Toast.LENGTH_LONG).show()
}

/** The Kids tab in the manner of the Movies tab: living posters to slide through, the programmes, and what was watched. [active] is false while something lies over it. */
@Composable
fun KidsFront(entry: KidsEntry, page: KidsPage, foot: Dp, active: Boolean, guard: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val list = rememberLazyListState()
    QuietWhile { list.isScrollInProgress }
    SideEffect { page.film.scroll = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 5000f } }
    val show = { name: String, video: String -> entry.target?.let { openKidsShow(context, it, name, video, entry.open) }; Unit }
    LazyColumn(modifier, list, contentPadding = PaddingValues(top = 6.dp, bottom = foot), verticalArrangement = Arrangement.spacedBy(26.dp), flingBehavior = rememberGlide()) {
        item(key = "front") { Front(entry, page, active, show, guard) }
        if (entry.target == null) item(key = "steps") { KidsSteps() } else {
            item(key = "shows") { Shows(page) { p -> show(p.show.name, p.video) } }
            if (KidsSeen.list.isNotEmpty()) item(key = "seen") { Seen { v -> show(v.title, "") } }
        }
    }
}

@Composable
private fun Front(entry: KidsEntry, page: KidsPage, active: Boolean, show: (String, String) -> Unit, guard: () -> Unit) {
    val reel = rememberReel()
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    val now = page.slide(0)
    val many = page.slides.size > 1 && entry.target != null
    val turn: (Int) -> Unit = { page.at += it }
    if (many && active && !calm) WhileVisible(Triple(page.at, page.slides, reel.held)) { if (!reel.held) { delay(12_000); reel.settle(1, calm, turn) } }
    BoxWithConstraints(Modifier.fillMaxWidth().posterDrag(reel, many, calm, turn)) {
        val wide = maxWidth > 760.dp
        val panel = if (wide) minOf(maxWidth * .55f, 700.dp) else maxWidth
        val words: @Composable (Modifier) -> Unit = { m ->
            CompositionLocalProvider(LocalContentColor provides Color.White) { Column(m, Arrangement.spacedBy(16.dp)) {
                val app = entry.target
                if (app == null) Missing(entry) else {
                    val context = LocalContext.current
                    val icon by produceState(app.icon, app) { value = withContext(Dispatchers.IO) { VirtualAppBridge.largeIcon(context, app) } }
                    val place = VirtualAppBridge.hosts.find { it.pkg == VirtualAppBridge.mainOf(ownerOf(app.pkg)) }?.name
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(icon, null, Modifier.size(56.dp).clip(RoundedCornerShape(15.dp)))
                        Column {
                            Text(app.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(if (place != null) say("In $place", "Dalam $place") else say("On this tablet", "Dalam tablet ini"), color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Column(Modifier.followReel(reel).widthIn(max = 620.dp), Arrangement.spacedBy(9.dp)) {
                        val clip = now?.clip; val poster = now?.poster
                        val head = now?.name ?: say("Watch in YouTube Kids", "Tonton di YouTube Kids")
                        Text(head, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = if (head.length > 42) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge)
                        Text(if (clip != null) listOf(clip.channel, say("watched ", "ditonton ") + ago(clip.time)).filter { it.isNotEmpty() }.joinToString(" · ") else poster?.title ?: say("Its profiles and parental controls stay as they are.", "Profil dan kawalan ibu bapanya kekal seperti asal."),
                            color = Color.White.copy(alpha = .82f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface({ show(now?.name.orEmpty(), now?.poster?.video.orEmpty()) }, Modifier.semantics { contentDescription = say("Open ", "Buka ") + app.name }, shape = CircleShape, color = KIDS_SUN, contentColor = KIDS_INK) {
                            Row(Modifier.height(48.dp).padding(start = 20.dp, end = 26.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { LineIcon("play", KIDS_INK, 17.dp); Text(say("Open", "Buka"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
                        }
                        Surface(guard, Modifier.size(48.dp).semantics { contentDescription = say("Parent", "Penjaga") }, shape = CircleShape, color = Color.White.copy(alpha = .14f), contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { LineIcon("lock", size = 18.dp) } }
                    }
                }
            } }
        }
        val screen: @Composable () -> Unit = {
            Column(Modifier.width(panel), Arrangement.spacedBy(8.dp)) {
                val shape = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                if (now == null || entry.target == null) KidsSky(shape.clip(RoundedCornerShape(6.dp)))
                else PosterReel(reel, if (many) page.slide(-1) else null, now, if (many) page.slide(1) else null, { it.key }, shape.clickable(onClickLabel = say("Open in YouTube Kids", "Buka dalam YouTube Kids")) { show(now.name, now.poster?.video.orEmpty()) }) { s, middle ->
                    MovingPoster(s.key, Scene(s.art ?: s.poster!!.wide), s.poster?.video.orEmpty(), middle && active, Modifier.fillMaxSize()) {
                        s.poster?.let { AsyncImage(it.small, null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }, contentScale = ContentScale.Crop) }
                    }
                }
                if (entry.target != null) Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(if (now?.clip != null) say("Picture shared by YouTube Kids", "Gambar yang dikongsi oleh YouTube Kids") else now?.poster?.let { say("Picture: official channel of ", "Gambar: saluran rasmi ") + it.show.maker }.orEmpty(), Modifier.weight(1f), color = Color.White.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    ReelDots(page.slides.size, page.at.mod(page.slides.size.coerceAtLeast(1)))
                }
            }
        }
        if (wide) Row(Modifier.heightIn(min = 400.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) { words(Modifier.weight(1f)); screen() }
        else Column(verticalArrangement = Arrangement.spacedBy(18.dp)) { screen(); words(Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun Missing(entry: KidsEntry) {
    val context = LocalContext.current
    val hosts = VirtualAppBridge.hosts
    val native = remember(hosts) { runCatching { context.packageManager.getApplicationInfo(YT_KIDS, 0) }.getOrNull() }
    Text(say("YouTube Kids not found yet", "YouTube Kids belum dijumpai"), color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, maxLines = 2)
    val names = hosts.joinToString(say(" or ", " atau ")) { it.name }
    Text(when {
        native?.enabled == false -> say("The app is on this tablet, but it is switched off in Android's settings.", "App ini ada dalam tablet, tetapi dinyahaktifkan dalam tetapan Android.")
        hosts.isEmpty() -> say("The app is not on this tablet, and neither is GBox or GSpace.", "App ini tiada dalam tablet, dan GBox atau GSpace juga belum dipasang.")
        !VirtualAppBridge.home -> say("If it is in $names, first make CinematicOS the default launcher. Android lets only that one receive shortcuts.", "Jika ia ada dalam $names, jadikan CinematicOS launcher utama dahulu. Android hanya membenarkan launcher utama menerima shortcut.")
        else -> say("If it is in $names, its shortcut has to be made once. Android cannot see inside.", "Jika ia ada dalam $names, buat shortcutnya sekali sahaja. Android tidak dapat melihat ke dalamnya.")
    }, color = Color.White.copy(alpha = .92f), maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        if (native?.enabled == false) KidsButton(say("Open its settings", "Buka tetapannya"), true) { start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$YT_KIDS")), "") }
        if (hosts.isNotEmpty() && !VirtualAppBridge.home) KidsButton(say("Set default launcher", "Tetapkan launcher utama"), true) { openHomeSetting(context) }
        hosts.forEach { h -> KidsButton(say("Open ", "Buka ") + h.name, VirtualAppBridge.home) { VirtualAppBridge.open(context, h.pkg, h.name) } }
        if (hosts.isEmpty()) KidsButton(say("Find GBox in AppGallery", "Cari GBox di AppGallery"), native?.enabled != false) { openStore(context, GBOX) }
        KidsButton(say("Choose the app", "Pilih app sendiri"), false, entry.choose)
    }
}

/** Posters of well-known programmes. A press opens YouTube Kids, on that programme where the app can take it. */
@Composable
private fun Shows(page: KidsPage, open: (KidsPoster) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val ink = MaterialTheme.colorScheme.onBackground
    Text(say("Children's programmes", "Rancangan kanak-kanak"), color = ink, style = MaterialTheme.typography.titleLarge)
    if (page.posters.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (page.failed) { Text(say("The posters could not load. Check the internet connection.", "Poster tidak dapat dimuatkan. Semak sambungan internet."), color = ink); TextButton({ page.again++ }) { Text(say("Try again", "Cuba lagi")) } }
        else { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text(say("Loading…", "Memuatkan…"), color = ink) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) {
        items(page.posters, key = { it.show.name }) { p -> KidsCard(p.small, p.show.name, "", page.slide(0)?.poster === p) { open(p) } }
    }
    if (page.posters.isNotEmpty()) Text(say("Pictures come from each programme's official channel. They are not suggestions by YouTube Kids: what can be watched follows the child's profile in the app.",
        "Gambar datang daripada saluran rasmi setiap rancangan. Ini bukan cadangan YouTube Kids: apa yang boleh ditonton ikut profil anak di dalam app itu."), color = ink.copy(alpha = .66f), style = MaterialTheme.typography.bodySmall)
}
@Composable
private fun KidsCard(picture: Any?, title: String, line: String, on: Boolean, click: () -> Unit) = Column(Modifier.width(236.dp).clip(RoundedCornerShape(Radius.medium)).clickable(onClick = click), Arrangement.spacedBy(3.dp)) {
    val ink = MaterialTheme.colorScheme.onBackground
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(Radius.medium)).background(Color(0xFF26336B)).border(if (on) 2.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(Radius.medium)), Alignment.Center) {
        if (picture != null) AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else LineIcon("play", KIDS_SUN, 30.dp)
    }
    Text(title, Modifier.padding(horizontal = 4.dp), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
    if (line.isNotEmpty()) Text(line, Modifier.padding(start = 4.dp, bottom = 6.dp), color = ink.copy(alpha = .66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
}

/** Only what YouTube Kids itself shared. */
@Composable
private fun Seen(open: (KidsSeen.Clip) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val context = LocalContext.current
    val ink = MaterialTheme.colorScheme.onBackground
    val list = KidsSeen.list
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(say("Watched in YouTube Kids", "Baru ditonton di YouTube Kids"), color = ink, style = MaterialTheme.typography.titleLarge)
        TextButton({ KidsSeen.clear(context) }) { Text(say("Clear", "Kosongkan")) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) {
        items(list, key = { it.key }) { v -> KidsCard(remember(v, list) { KidsSeen.picture(context, v) }, v.title, listOf(v.channel, ago(v.time)).filter { it.isNotEmpty() }.joinToString(" · "), false) { open(v) } }
    }
}

/** How a shortcut gets from GBox or GSpace to the launcher. The words on their buttons differ a little per version. */
@Composable
fun ShortcutSteps(name: String) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    listOf(say("Open GBox or GSpace and make sure $name is installed in it.", "Buka GBox atau GSpace dan pastikan $name sudah dipasang di dalamnya."),
        say("Hold its icon there, then choose \"Create shortcut\" or \"Add to Home Screen\".", "Tekan lama ikonnya di situ, kemudian pilih \"Create shortcut\" atau \"Add to Home Screen\"."),
        say("CinematicOS asks whether to add it. Press \"Add\".", "CinematicOS akan bertanya. Tekan \"Tambah\"."),
        say("Come back here. $name is then opened directly.", "Kembali ke sini. Selepas itu $name dibuka terus.")).forEachIndexed { i, text ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) { Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
@Composable
fun KidsSteps() = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .8f), contentColor = MaterialTheme.colorScheme.onBackground) {
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(14.dp)) {
        Text(say("From GBox or GSpace, once only", "Dari GBox atau GSpace, sekali sahaja"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        ShortcutSteps("YouTube Kids")
    }
}
