package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Kids Zone: chosen videos of official children's channels, played in the tab by YouTube's own embedded player (KidsPlayer.kt)
 * once the parent has set it up (KidsGuard.kt). It is not YouTube Kids and does not claim its filtering. YouTube Kids, its
 * parental controls and Google's accounts are left exactly as they are; its app or website stays available as a way out.
 * The lists come from the public feeds of the makers' own channels; every channel was checked by name and by its newest
 * videos. Channels that also post scary series or adverts for grown-ups are left out.
 */

private const val KIDS = "com.google.android.apps.youtube.kids"
private const val KIDS_SITE = "https://www.youtubekids.com/"
private const val KIDS_HELP = "https://support.google.com/youtubekids/answer/6172308"

private class KidGroup(val en: String, val ms: String, val aboutEn: String, val aboutMs: String, val color: Color, val channels: List<Channel>)
private val groups = listOf(
    KidGroup("Education", "Pendidikan", "Nature, friends and the world", "Alam, kawan dan dunia", Color(0xFF66DDBB), listOf(
        Channel("UCoookXUzPciGrEZEXmh4Jjg", "Sesame Street"), Channel("UCXVCgDuD_QCkI7gTKU7-tpg", "Nat Geo Kids"), Channel("UCRFIPG2u1DxKLNuE3y2SjHA", "SciShow Kids"))),
    KidGroup("Cartoons", "Kartun", "Funny friends and adventures", "Kawan lucu dan pengembaraan", Color(0xFF7FBCFF), listOf(
        Channel("UCR1c65UsjpaVgcLKa7eM1tg", "Les' Copaque · Upin & Ipin"),
        Channel("UCS7H8U-n5mINVJjJsaRtGHg", "Shaun the Sheep"), Channel("UCAOtE1V7Ots4DjM8JLlrYgg", "Peppa Pig"))),
    KidGroup("Music", "Muzik", "Songs to sing along", "Lagu untuk nyanyi bersama", Color(0xFFFF8F7A), listOf(
        Channel("UCr9QW8w8CvVAe3MSWZCAn-Q", "Didi & Friends"), Channel("UCiZL26ScfRZDdEAkkPJgJbA", "Omar & Hana"),
        Channel("UCLsooMJoIpl_7ux2jvdPB-Q", "Super Simple Songs"), Channel("UCcdwLMPsaU2ezNSJU1nFoBQ", "Pinkfong"))),
    KidGroup("Learning", "Belajar", "Numbers, letters and spelling", "Nombor, huruf dan mengeja", Color(0xFFC9A6FF), listOf(
        Channel("UCPlwvN0w4qFSP1FllALB92w", "Numberblocks"), Channel("UC_qs3c0ehDvZkbiEbOj6Drg", "Alphablocks"))))
/** For the parent's page: every category with its channels. */
fun kidsChannels() = groups.map { say(it.en, it.ms) to it.channels }
val KIDS_INK = Color(0xFF10182F)
val KIDS_SUN = Color(0xFFFFD27A)
private val ADVERT = Regex("\\bpromo|\\biklan|giveaway", RegexOption.IGNORE_CASE)

private fun kidsApp(c: Context) = runCatching { c.packageManager.getApplicationInfo(KIDS, 0).enabled }.getOrDefault(false) && c.packageManager.getLaunchIntentForPackage(KIDS) != null

private fun go(c: Context, i: Intent?) = i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
private fun tell(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_LONG).show()
fun kidsWebsite(c: Context, url: String) { if (!go(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)))) tell(c, say("No browser could open this", "Tiada pelayar boleh membukanya")) }
/** The way out: the official YouTube Kids app when it is here and can open, otherwise its official website. */
fun kidsOutside(c: Context, s: KidsState, id: String?) {
    val address = if (id == null) KIDS_SITE else "${KIDS_SITE}watch?v=$id"
    if (s.app) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(address)).setPackage(KIDS)
        if (id != null && i.resolveActivity(c.packageManager) != null && go(c, i)) return
        if (go(c, c.packageManager.getLaunchIntentForPackage(KIDS))) {
            if (id != null) tell(c, say("YouTube Kids does not take video links here. Search for the title in the app.", "YouTube Kids tidak menerima link video di sini. Cari tajuk itu di dalam app."))
            return
        }
    }
    kidsWebsite(c, address)
}

/** One video of the list. [ok] is true once YouTube has confirmed that it is made for kids and may play in other apps. */
class KidClip(val id: String, val title: String, val channel: String, val ok: Boolean) { fun content() = Content("k$id", title, "Kids Zone", channel, emptyList(), "", "", "", id, true, "") }
private const val OWN = "own"

class KidsState(group: MutableIntState) {
    var group by group
    var again by mutableIntStateOf(0)
    /** YouTube Kids is on this tablet and can open. */
    var app by mutableStateOf(false)
    /** Videos per channel. A channel that could not be read is present with null. */
    val lists = mutableStateMapOf<String, List<KidClip>?>()
    var madeWith = ""
    /** Why the marks could not be looked up, or empty. */
    var refused by mutableStateOf("")
    var watching by mutableStateOf<KidClip?>(null)
    var queue by mutableStateOf(listOf<KidClip>())
    /** Open questions: a video that cannot play here yet, one to hide, and a link that leads out of Kids Zone. */
    var ask by mutableStateOf<KidClip?>(null)
    var hide by mutableStateOf<KidClip?>(null)
    var leave by mutableStateOf<String?>(null)
    fun watch(c: KidClip, list: List<KidClip>) { queue = list; watching = c }
    fun tap(c: KidClip, list: List<KidClip>) { if (KidsGuard.ready && c.ok) watch(c, list.filter { it.ok }) else ask = c }
    fun next() { val l = queue.filter { it.id !in KidsGuard.hidden }; if (l.isNotEmpty()) watching = l[(l.indexOfFirst { it.id == watching?.id } + 1) % l.size] }
}

/** Without a key the pictures can be looked at. With one, only videos marked Made for Kids that may be embedded are left. */
private suspend fun marked(c: Context, s: KidsState, list: List<KidClip>): List<KidClip> {
    val key = KidsGuard.key
    if (key.isEmpty() || list.isEmpty()) return list
    return try {
        val marks = KidsApi.status(c, key, list.map { it.id })
        s.refused = ""
        list.mapNotNull { v -> marks[v.id]?.takeIf { it.allowed }?.let { KidClip(v.id, v.title.ifEmpty { it.title }, v.channel.ifEmpty { it.channel }, true) } }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { s.refused = refusal(e); list }
}
private suspend fun loadOwn(c: Context, s: KidsState): List<KidClip>? {
    val ids = KidsGuard.own.flatMap { o ->
        if (!o.list) listOf(o.id) else try { KidsApi.playlist(KidsGuard.key, o.id)?.second.orEmpty() } catch (e: CancellationException) { throw e } catch (e: Exception) { s.refused = refusal(e); return null }
    }.distinct()
    return marked(c, s, ids.map { id -> KidClip(id, KidsGuard.own.find { it.id == id }?.title.orEmpty(), "", false) }).filter { it.title.isNotEmpty() }
}

private suspend fun loadKids(c: Context, s: KidsState, ch: Channel): List<KidClip>? {
    // The first list holds ordinary videos only, without upright clips; the second is the plain channel list
    for (long in listOf(true, false)) try {
        val list = parseTrailers(Feeds.channel(c, ch.id, long), ch.name).filter { !ADVERT.containsMatchIn(it.title) }
        if (list.isNotEmpty()) return marked(c, s, list.map { KidClip(it.id, it.title, ch.name, false) })
    } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    return null
}

@Composable
fun rememberKids(on: Boolean, apps: List<App>): KidsState {
    val context = LocalContext.current
    val group = rememberSaveable { mutableIntStateOf(0) }
    val s = remember { KidsState(group) }
    remember { KidsGuard.open(context); true }
    if (on) {
        // Looked up again on every return, so an app that was just installed or removed shows at once
        WhileVisible(apps) { s.app = kidsApp(context) }
        val made = KidsGuard.key
        LaunchedEffect(s.group, s.again, made) {
            if (s.madeWith != made) { s.lists.clear(); s.madeWith = made }
            coroutineScope {
                groups[s.group].channels.filter { s.lists[it.id] == null }.forEach { ch -> s.lists.remove(ch.id); launch { s.lists[ch.id] = loadKids(context, s, ch) } }
            }
        }
        LaunchedEffect(KidsGuard.own, s.again, made) { if (KidsGuard.own.isEmpty() || made.isEmpty()) s.lists.remove(OWN) else s.lists[OWN] = loadOwn(context, s) }
    }
    return s
}

/** Rows of the opened category, after the parent's own list. */
fun LazyListScope.kidsRows(s: KidsState, quality: Int) {
    if (s.refused.isNotEmpty()) item(key = "refused") { Text(s.refused, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .8f)) }
    if (KidsGuard.own.isNotEmpty()) item(key = OWN) { ChannelRow(s, OWN, say("Chosen by your parent", "Pilihan penjaga"), KIDS_SUN, "", quality) }
    if (!KidsGuard.onlyOwn) items(groups[s.group].channels.filter { it.id !in KidsGuard.off }, key = { it.id }) { ChannelRow(s, it.id, it.name, groups[s.group].color, say("Official channel", "Saluran rasmi"), quality) }
    else if (KidsGuard.own.isEmpty()) item(key = "empty") { Text(say("The parent's list is still empty.", "Senarai penjaga masih kosong."), color = MaterialTheme.colorScheme.onBackground) }
}
@Composable
private fun ChannelRow(s: KidsState, id: String, title: String, color: Color, note: String, quality: Int) {
    val list = s.lists[id]?.filter { it.id !in KidsGuard.hidden }
    KidsRow(title, color, list, id in s.lists, note, quality, s.watching?.id, { s.again++ }, { s.hide = it }) { s.tap(it, list.orEmpty()) }
}

@Composable
fun KidsButton(text: String, main: Boolean, click: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val size by animateFloatAsState(if (touch.collectIsPressedAsState().value) .95f else 1f, spring(.5f, 600f), label = "press")
    Surface(click, Modifier.graphicsLayer { scaleX = size; scaleY = size }, shape = CircleShape, color = if (main) KIDS_SUN else Color.White.copy(alpha = .16f), contentColor = if (main) KIDS_INK else Color.White,
        border = if (main) null else BorderStroke(1.dp, Color.White.copy(alpha = .34f)), interactionSource = touch) {
        Text(text, Modifier.padding(horizontal = 24.dp, vertical = 16.dp), fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun KidsHero(s: KidsState, guard: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().height(272.dp).clip(RoundedCornerShape(32.dp))) {
        KidsSky(Modifier.fillMaxSize())
        Column(Modifier.fillMaxHeight().fillMaxWidth(.57f).padding(start = 32.dp, top = 18.dp, bottom = 18.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Text("Kids Zone", color = Color.White, fontSize = 46.sp, lineHeight = 50.sp, fontWeight = FontWeight.ExtraBold)
            Text(if (KidsGuard.ready) say("Pick a picture and watch it right here.", "Pilih satu gambar dan tonton terus di sini.")
                else say("The player in this tab is not switched on yet. A parent can set it up in two steps.", "Pemain dalam tab ini belum dihidupkan. Penjaga boleh menyediakannya dalam dua langkah."),
                color = Color.White.copy(alpha = .9f), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
                if (KidsGuard.ready) {
                    val rows = (listOf(OWN) + if (KidsGuard.onlyOwn) emptyList() else groups[s.group].channels.map { it.id } - KidsGuard.off).map { id -> s.lists[id].orEmpty().filter { it.ok && it.id !in KidsGuard.hidden } }
                    rows.firstOrNull { it.isNotEmpty() }?.let { list -> KidsButton(say("Play now", "Main sekarang"), true) { s.watch(list.first(), list) } }
                    KidsButton(say("Parent", "Penjaga"), false, guard)
                } else {
                    KidsButton(say("Set up player", "Sediakan pemain"), true, guard)
                    KidsButton(say("Open YouTube Kids", "Buka YouTube Kids"), false) { kidsOutside(context, s, null) }
                }
            }
        }
    }
}

@Composable
fun KidsTiles(s: KidsState, columns: Int) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    groups.withIndex().chunked(columns).forEach { part -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) { part.forEach { (i, g) -> GroupTile(g, i, s.group == i, Modifier.weight(1f)) { s.group = i } } } }
}

/** The launcher's own drawing: a sleepy round moon over soft hills, with clouds and a balloon that move slowly. */
@Composable
private fun KidsSky(modifier: Modifier) {
    val perf = LocalPerf.current
    val time = remember { mutableFloatStateOf(0f) }
    if (perf.moving && LocalHomeAnim.current > 0) WhileVisible(Unit) {
        var last = android.os.SystemClock.uptimeMillis()
        while (true) { delay(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); time.floatValue += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    Canvas(modifier) {
        val t = time.floatValue; val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF131B4A), Color(0xFF2C3C94), Color(0xFF5D63C6))))
        for (i in 0 until 30) {
            val x = (i * 0.6180340f) % 1f * w; val y = (i * 0.3819660f + .07f) % 1f * h * .62f
            drawCircle(Color.White.copy(alpha = .35f + .3f * sin(t * .9f + i * 1.7f)), (1.1f + i % 3 * .7f).dp.toPx(), Offset(x, y))
        }
        // Moon
        val r = h * .29f; val m = Offset(w * .8f, h * .5f + sin(t * .7f) * 5.dp.toPx())
        drawCircle(Brush.radialGradient(0f to KIDS_SUN.copy(alpha = .34f), .62f to KIDS_SUN.copy(alpha = .26f), 1f to Color.Transparent, center = m, radius = r * 1.6f), r * 1.6f, m); drawCircle(KIDS_SUN, r, m)
        drawCircle(Color(0xFFF2BC5E), r * .13f, m + Offset(-r * .52f, -r * .5f)); drawCircle(Color(0xFFF2BC5E), r * .09f, m + Offset(r * .6f, -r * .38f))
        val lid = if (t % 5.2f < .16f) .12f else 1f
        for (side in listOf(-1f, 1f)) {
            drawOval(KIDS_INK, m + Offset(side * r * .34f - r * .075f, -r * .02f - r * .11f * lid), Size(r * .15f, r * .22f * lid))
            drawCircle(Color(0xFFFF9C86).copy(alpha = .75f), r * .13f, m + Offset(side * r * .58f, r * .26f))
        }
        drawArc(KIDS_INK, 20f, 140f, false, m + Offset(-r * .24f, r * .02f), Size(r * .48f, r * .38f), style = Stroke(r * .06f, cap = StrokeCap.Round))
        balloon(Offset(w * .615f, h * .27f + sin(t * .55f + 1f) * 8.dp.toPx()), h * .115f)
        // Hills
        fun hill(color: Color, a: Float, b: Float, c: Float) = drawPath(Path().apply { moveTo(0f, h * a); cubicTo(w * .28f, h * (a - .2f), w * .42f, h * (b + .12f), w * .66f, h * b); cubicTo(w * .82f, h * (b - .08f), w * .92f, h * c, w, h * c); lineTo(w, h); lineTo(0f, h); close() }, color)
        hill(Color(0xFF2A7F9E), .92f, .84f, .78f); hill(Color(0xFF2FB39B), 1.02f, .93f, .86f)
        for (i in 0..2) {
            val wide = h * (.34f - i * .06f); val span = w + wide * 2
            cloud(Offset((w * (.52f + i * .27f) + t * (5f - i).dp.toPx()) % span - wide, h * (.16f + i * .2f)), wide, Color.White.copy(alpha = .9f - i * .2f))
        }
        // Keeps the words readable
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF0C1236).copy(alpha = .78f), Color(0xFF0C1236).copy(alpha = .45f), Color.Transparent), endX = w * .64f))
    }
}
private fun DrawScope.cloud(at: Offset, w: Float, color: Color) {
    // One outline, so the overlaps of a see-through cloud do not show
    val p = Path().apply {
        moveTo(at.x + w * .16f, at.y + w * .36f)
        cubicTo(at.x - w * .06f, at.y + w * .36f, at.x - w * .04f, at.y + w * .12f, at.x + w * .17f, at.y + w * .15f)
        cubicTo(at.x + w * .22f, at.y - w * .1f, at.x + w * .55f, at.y - w * .1f, at.x + w * .62f, at.y + w * .08f)
        cubicTo(at.x + w * .8f, at.y - w * .01f, at.x + w * .92f, at.y + w * .1f, at.x + w * .88f, at.y + w * .18f)
        cubicTo(at.x + w * 1.06f, at.y + w * .2f, at.x + w * 1.02f, at.y + w * .36f, at.x + w * .86f, at.y + w * .36f); close()
    }
    drawPath(p, color)
}
private fun DrawScope.balloon(at: Offset, r: Float) {
    val coral = Color(0xFFFF8F7A)
    drawLine(Color.White.copy(alpha = .7f), at + Offset(-r * .42f, r * .8f), at + Offset(-r * .2f, r * 1.6f), r * .05f); drawLine(Color.White.copy(alpha = .7f), at + Offset(r * .42f, r * .8f), at + Offset(r * .2f, r * 1.6f), r * .05f)
    val skin = Path().apply { moveTo(at.x - r, at.y - r * .1f); cubicTo(at.x - r, at.y - r * 1.4f, at.x + r, at.y - r * 1.4f, at.x + r, at.y - r * .1f); cubicTo(at.x + r, at.y + r * .5f, at.x + r * .5f, at.y + r * .8f, at.x + r * .42f, at.y + r); lineTo(at.x - r * .42f, at.y + r); cubicTo(at.x - r * .5f, at.y + r * .8f, at.x - r, at.y + r * .5f, at.x - r, at.y - r * .1f); close() }
    drawPath(skin, coral)
    drawOval(Color(0xFFFFE3C2), at + Offset(-r * .36f, -r * 1.07f), Size(r * .72f, r * 2.05f))
    drawRoundRect(Color(0xFFC98A5A), at + Offset(-r * .28f, r * 1.55f), Size(r * .56f, r * .42f), CornerRadius(r * .1f))
}

@Composable
private fun GroupTile(g: KidGroup, kind: Int, on: Boolean, modifier: Modifier, click: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val size by animateFloatAsState(if (touch.collectIsPressedAsState().value) .95f else 1f, spring(.5f, 500f), label = "tile")
    val back by animateColorAsState(if (on) g.color else MaterialTheme.colorScheme.surface.copy(alpha = .8f), tween(260), label = "tile colour")
    val ink = if (on) KIDS_INK else MaterialTheme.colorScheme.onBackground
    Surface(click, modifier.graphicsLayer { scaleX = size; scaleY = size }, shape = RoundedCornerShape(26.dp), color = back, contentColor = ink, border = if (on) null else BorderStroke(1.5.dp, g.color.copy(alpha = .55f)), interactionSource = touch) {
        Row(Modifier.padding(16.dp).heightIn(min = 64.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Canvas(Modifier.size(54.dp)) { sign(kind, if (on) KIDS_INK else g.color, if (on) g.color else KIDS_INK) }
            Column {
                Text(say(g.en, g.ms), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                Text(say(g.aboutEn, g.aboutMs), color = ink.copy(alpha = .8f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
/** A leaf, a smile, a note or building blocks, on a round badge. */
private fun DrawScope.sign(kind: Int, badge: Color, line: Color) {
    val u = size.width
    drawCircle(badge)
    when (kind) {
        0 -> { drawPath(Path().apply { moveTo(u * .3f, u * .7f); cubicTo(u * .2f, u * .36f, u * .46f, u * .24f, u * .74f, u * .27f); cubicTo(u * .77f, u * .56f, u * .62f, u * .8f, u * .3f, u * .7f); close() }, line); drawLine(badge, Offset(u * .34f, u * .66f), Offset(u * .6f, u * .41f), u * .045f, StrokeCap.Round) }
        2 -> { drawLine(line, Offset(u * .41f, u * .68f), Offset(u * .41f, u * .3f), u * .07f, StrokeCap.Round); drawLine(line, Offset(u * .69f, u * .62f), Offset(u * .69f, u * .25f), u * .07f, StrokeCap.Round)
            drawLine(line, Offset(u * .41f, u * .31f), Offset(u * .69f, u * .25f), u * .1f, StrokeCap.Round); drawCircle(line, u * .1f, Offset(u * .34f, u * .68f)); drawCircle(line, u * .1f, Offset(u * .62f, u * .62f)) }
        3 -> listOf(Offset(.25f, .5f), Offset(.51f, .5f), Offset(.38f, .24f)).forEach { drawRoundRect(line, Offset(it.x * u, it.y * u), Size(u * .235f, u * .235f), CornerRadius(u * .05f)) }
        else -> { drawCircle(line, u * .06f, Offset(u * .36f, u * .42f)); drawCircle(line, u * .06f, Offset(u * .64f, u * .42f)); drawArc(line, 15f, 150f, false, Offset(u * .29f, u * .3f), Size(u * .42f, u * .42f), style = Stroke(u * .07f, cap = StrokeCap.Round)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KidsRow(title: String, color: Color, list: List<KidClip>?, loaded: Boolean, note: String, quality: Int, now: String?, again: () -> Unit, hide: (KidClip) -> Unit, tap: (KidClip) -> Unit) = Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) {
    val ground = MaterialTheme.colorScheme.onBackground
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Text(title, color = ground, fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.titleLarge)
        if (note.isNotEmpty()) Text(note, color = ground.copy(alpha = .62f), maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
    val shape = RoundedCornerShape(24.dp)
    if (list == null && loaded) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(say("This list could not be loaded.", "Senarai ini tidak dapat dimuatkan."), color = ground.copy(alpha = .75f)); TextButton(again) { Text(say("Try again", "Cuba lagi")) }
    } else if (list == null) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(3) { Box(Modifier.size(256.dp, 144.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .6f), shape)) } }
    else if (list.isEmpty()) Text(say("No video here is marked Made for Kids and allowed in other apps.", "Tiada video di sini yang ditanda Made for Kids dan dibenarkan dalam app lain."), color = ground.copy(alpha = .75f))
    else LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), flingBehavior = rememberGlide()) {
        items(list, key = { it.id }) { v ->
            val touch = remember { MutableInteractionSource() }
            val down = touch.collectIsPressedAsState().value
            val size by animateFloatAsState(if (down) .96f else 1f, spring(.5f, 500f), label = "card")
            Column(Modifier.width(256.dp).graphicsLayer { scaleX = size; scaleY = size }.combinedClickable(touch, null, onLongClick = if (KidsGuard.hasPin) ({ hide(v) }) else null) { tap(v) }, Arrangement.spacedBy(5.dp)) {
                val lit = down || v.id == now
                ContentPicture(remember(v.id) { v.content() }, if (quality == 1) 0 else quality, Modifier.fillMaxWidth().height(144.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).border(if (lit) 3.dp else 0.dp, if (lit) color else Color.Transparent, shape))
                Text(v.title, Modifier.padding(horizontal = 6.dp), color = ground, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(v.channel, Modifier.padding(horizontal = 6.dp), color = ground.copy(alpha = .66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun KidsParents(guard: () -> Unit) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .8f), contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp)) {
            Text(say("For parents", "Untuk penjaga"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(say("Kids Zone shows videos of chosen official channels and checks their Made for Kids mark at YouTube. It is not YouTube Kids and does not have its full filtering. Parental controls in YouTube Kids and Google Family Link are not changed.",
                "Kids Zone memaparkan video daripada saluran rasmi terpilih dan menyemak tanda Made for Kids di YouTube. Ia bukan YouTube Kids dan tiada penapisan penuhnya. Kawalan ibu bapa dalam YouTube Kids dan Google Family Link tidak diubah."),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = .8f), style = MaterialTheme.typography.bodyMedium)
            Row {
                TextButton(guard) { Text(say("Parent's settings", "Tetapan penjaga")) }
                TextButton({ kidsWebsite(context, KIDS_HELP) }) { Text(say("Google's guide to parental controls", "Panduan kawalan ibu bapa daripada Google")) }
            }
        }
    }
}

@Composable
fun KidsDialogs(s: KidsState, guard: () -> Unit) {
    val context = LocalContext.current
    s.hide?.let { v -> PinDialog(say("Hide this video?", "Sembunyikan video ini?"), v.title, { s.hide = null }) { KidsGuard.hide(v.id) } }
    s.leave?.let { url -> PinDialog(say("Leave Kids Zone?", "Keluar dari Kids Zone?"), say("This link opens YouTube outside Kids Zone, without its list.", "Link ini membuka YouTube di luar Kids Zone, tanpa senarainya."), { s.leave = null }) { kidsWebsite(context, url) } }
    s.ask?.let { v ->
        val close = { s.ask = null }
        Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
            KeepFullScreen()
            Surface(Modifier.padding(24.dp).widthIn(max = 620.dp), shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
                Column(Modifier.padding(26.dp), Arrangement.spacedBy(14.dp)) {
                    Text(v.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                    Text(if (!KidsGuard.ready) say("The player in Kids Zone is not switched on yet. A parent can set it up, or the video can be opened in YouTube Kids.", "Pemain dalam Kids Zone belum dihidupkan. Penjaga boleh menyediakannya, atau video ini boleh dibuka di YouTube Kids.")
                        else say("YouTube could not confirm yet that this video is made for kids, so it does not play here. ", "YouTube belum dapat mengesahkan video ini untuk kanak-kanak, jadi ia tidak dimainkan di sini. ") + s.refused, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!KidsGuard.ready) Button({ close(); guard() }) { Text(say("Set up player", "Sediakan pemain")) } else Button({ close(); s.lists.clear(); s.again++ }) { Text(say("Check again", "Semak lagi")) }
                        FilledTonalButton({ close(); kidsOutside(context, s, v.id) }) { Text(say("Open in YouTube Kids", "Buka di YouTube Kids")) }
                        TextButton(close) { Text(say("Close", "Tutup")) }
                    }
                }
            }
        }
    }
}
