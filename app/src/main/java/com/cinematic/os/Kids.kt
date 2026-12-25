package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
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
 * Kids Zone: a doorway to the official YouTube Kids app or website, never a player of its own. YouTube Kids has no player
 * for other apps, so nothing plays here. Its parental controls, accounts and Google services are left exactly as they are.
 * The cards come from the public video lists of the makers' own channels; every channel below was checked by name and by
 * its newest videos. Channels that also post scary series or adverts for grown-ups are left out.
 */

private const val KIDS = "com.google.android.apps.youtube.kids"
private const val KIDS_SITE = "https://www.youtubekids.com/"
private const val KIDS_PAGE = "https://www.youtube.com/kids/"
private const val KIDS_HELP = "https://support.google.com/youtubekids/answer/6172308"

private class KidGroup(val en: String, val ms: String, val aboutEn: String, val aboutMs: String, val color: Color, val channels: List<Channel>)
private val groups = listOf(
    KidGroup("Entertainment", "Hiburan", "Songs to sing along", "Lagu untuk nyanyi bersama", Color(0xFFFF8F7A), listOf(
        Channel("UCr9QW8w8CvVAe3MSWZCAn-Q", "Didi & Friends"), Channel("UCiZL26ScfRZDdEAkkPJgJbA", "Omar & Hana"),
        Channel("UCLsooMJoIpl_7ux2jvdPB-Q", "Super Simple Songs"), Channel("UCcdwLMPsaU2ezNSJU1nFoBQ", "Pinkfong"))),
    KidGroup("Education", "Pendidikan", "Numbers, letters and nature", "Nombor, huruf dan alam", Color(0xFF66DDBB), listOf(
        Channel("UCPlwvN0w4qFSP1FllALB92w", "Numberblocks"), Channel("UC_qs3c0ehDvZkbiEbOj6Drg", "Alphablocks"),
        Channel("UCoookXUzPciGrEZEXmh4Jjg", "Sesame Street"), Channel("UCXVCgDuD_QCkI7gTKU7-tpg", "Nat Geo Kids"))),
    KidGroup("Cartoons", "Kartun", "Funny friends and adventures", "Kawan lucu dan pengembaraan", Color(0xFF7FBCFF), listOf(
        Channel("UCR1c65UsjpaVgcLKa7eM1tg", "Les' Copaque · Upin & Ipin"),
        Channel("UCS7H8U-n5mINVJjJsaRtGHg", "Shaun the Sheep"), Channel("UCAOtE1V7Ots4DjM8JLlrYgg", "Peppa Pig"))))
private val INK = Color(0xFF10182F)
private val SUN = Color(0xFFFFD27A)
private val ADVERT = Regex("\\bpromo|\\biklan|giveaway", RegexOption.IGNORE_CASE)

private const val MISSING = 0; private const val BLOCKED = 1; private const val READY = 2
/** What is really on this tablet: [state] of YouTube Kids, whether Google Play is here, and whether Google Play services are. */
class KidsApp(val state: Int, val play: Boolean, val google: Boolean)
private fun kidsApp(c: Context): KidsApp {
    fun has(pkg: String) = runCatching { c.packageManager.getApplicationInfo(pkg, 0).enabled }
    val kids = has(KIDS)
    return KidsApp(if (kids.isFailure) MISSING else if (kids.getOrDefault(false) && c.packageManager.getLaunchIntentForPackage(KIDS) != null) READY else BLOCKED,
        has("com.android.vending").getOrDefault(false), has("com.google.android.gms").getOrDefault(false))
}

private fun go(c: Context, i: Intent?) = i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
private fun tell(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_LONG).show()
private fun page(id: String?) = if (id == null) KIDS_SITE else "${KIDS_SITE}watch?v=$id"
private fun openWeb(c: Context, url: String) { if (!go(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)))) tell(c, say("No browser could open this", "Tiada pelayar boleh membukanya")) }
/** Opens the official app, at the video when the app itself says it takes such links. False when Android refuses. */
private fun openKids(c: Context, id: String?): Boolean {
    if (id != null) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(page(id))).setPackage(KIDS)
        if (i.resolveActivity(c.packageManager) != null && go(c, i)) return true
    }
    if (!go(c, c.packageManager.getLaunchIntentForPackage(KIDS))) return false
    if (id != null) tell(c, say("YouTube Kids does not take video links here. Search for the title in the app.", "YouTube Kids tidak menerima link video di sini. Cari tajuk itu di dalam app."))
    return true
}
private fun getKids(c: Context, app: KidsApp) {
    if (!(app.play && go(c, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$KIDS")).setPackage("com.android.vending")))) openWeb(c, KIDS_PAGE)
}

class KidsState(group: MutableIntState) {
    var group by group
    var again by mutableIntStateOf(0)
    var app by mutableStateOf<KidsApp?>(null)
    /** Newest videos per channel. A channel that could not be read is present with null. */
    val lists = mutableStateMapOf<String, List<Trailer>?>()
    /** A video that was tapped while the app is not there; the person then picks how to go on. */
    var ask by mutableStateOf<Trailer?>(null)
}

private suspend fun loadKids(c: Context, ch: Channel): List<Trailer>? {
    // The first list holds ordinary videos only, without upright clips; the second is the plain channel list
    for (long in listOf(true, false)) try {
        val list = parseTrailers(Feeds.channel(c, ch.id, long), ch.name).filter { !ADVERT.containsMatchIn(it.title) }
        if (list.isNotEmpty()) return list
    } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    return null
}

@Composable
fun rememberKids(on: Boolean, apps: List<App>): KidsState {
    val context = LocalContext.current
    val group = rememberSaveable { mutableIntStateOf(0) }
    val s = remember { KidsState(group) }
    if (on) {
        // Looked up again on every return, so an app that was just installed or removed shows at once
        WhileVisible(apps) { s.app = kidsApp(context) }
        LaunchedEffect(s.group, s.again) {
            coroutineScope {
                groups[s.group].channels.filter { s.lists[it.id] == null }.forEach { ch -> s.lists.remove(ch.id); launch { s.lists[ch.id] = loadKids(context, ch) } }
            }
        }
    }
    return s
}

fun LazyGridScope.kidsZone(s: KidsState, quality: Int) {
    val line: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    item(span = line) { KidsHero(s) }
    item(span = line) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) { groups.forEachIndexed { i, g -> GroupTile(g, i, s.group == i, Modifier.weight(1f)) { s.group = i } } }
    }
    items(groups[s.group].channels, key = { "kids" + it.id }, span = { GridItemSpan(maxLineSpan) }) { KidsRow(s, it, groups[s.group].color, quality) }
    item(span = line) { Parents(s.app) }
}

@Composable
private fun BigButton(text: String, main: Boolean, click: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val size by animateFloatAsState(if (touch.collectIsPressedAsState().value) .95f else 1f, spring(.5f, 600f), label = "press")
    Surface(click, Modifier.graphicsLayer { scaleX = size; scaleY = size }, shape = CircleShape, color = if (main) SUN else Color.White.copy(alpha = .16f), contentColor = if (main) INK else Color.White,
        border = if (main) null else BorderStroke(1.dp, Color.White.copy(alpha = .34f)), interactionSource = touch) {
        Text(text, Modifier.padding(horizontal = 24.dp, vertical = 16.dp), fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun KidsHero(s: KidsState) {
    val context = LocalContext.current
    val app = s.app
    s.ask?.let { v -> AskWhere(v, app) { s.ask = null } }
    Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(32.dp))) {
        KidsSky(Modifier.fillMaxSize())
        Column(Modifier.fillMaxHeight().fillMaxWidth(.57f).padding(start = 32.dp, top = 20.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Text("Kids Zone", color = Color.White, fontSize = 46.sp, lineHeight = 50.sp, fontWeight = FontWeight.ExtraBold)
            Text(when {
                app == null -> ""
                app.state == READY && !app.google -> say("YouTube Kids is installed, but it may need Google Play services, which this tablet does not have.", "YouTube Kids dipasang, tetapi ia mungkin perlukan Google Play services yang tiada pada tablet ini.")
                app.state == READY -> say("YouTube Kids is ready on this tablet.", "YouTube Kids sedia dibuka pada tablet ini.")
                app.state == BLOCKED -> say("YouTube Kids is installed but switched off, so it cannot open.", "YouTube Kids dipasang tetapi dimatikan, jadi ia tidak boleh dibuka.")
                app.play -> say("YouTube Kids is not installed yet.", "YouTube Kids belum dipasang.")
                else -> say("YouTube Kids is not installed, and this tablet has no Google Play. The official website can be used instead.", "YouTube Kids belum dipasang dan tablet ini tiada Google Play. Laman web rasminya boleh digunakan.")
            }, color = Color.White.copy(alpha = .9f), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            if (app != null) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
                val site = say("Official website", "Laman web rasmi")
                if (app.state == READY) {
                    BigButton(say("Open YouTube Kids", "Buka YouTube Kids"), true) { if (!openKids(context, null)) tell(context, say("YouTube Kids could not open. Try the official website.", "YouTube Kids tidak dapat dibuka. Cuba laman web rasmi.")) }
                    BigButton(site, false) { openWeb(context, KIDS_SITE) }
                } else {
                    BigButton(site, true) { openWeb(context, KIDS_SITE) }
                    if (app.state == BLOCKED) BigButton(say("App settings", "Tetapan app"), false) { go(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$KIDS"))) }
                    else BigButton(if (app.play) say("Install app", "Pasang app") else say("About the app", "Tentang app"), false) { getKids(context, app) }
                }
            }
        }
    }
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
        drawCircle(Brush.radialGradient(0f to SUN.copy(alpha = .34f), .62f to SUN.copy(alpha = .26f), 1f to Color.Transparent, center = m, radius = r * 1.6f), r * 1.6f, m); drawCircle(SUN, r, m)
        drawCircle(Color(0xFFF2BC5E), r * .13f, m + Offset(-r * .52f, -r * .5f)); drawCircle(Color(0xFFF2BC5E), r * .09f, m + Offset(r * .6f, -r * .38f))
        val lid = if (t % 5.2f < .16f) .12f else 1f
        for (side in listOf(-1f, 1f)) {
            drawOval(INK, m + Offset(side * r * .34f - r * .075f, -r * .02f - r * .11f * lid), Size(r * .15f, r * .22f * lid))
            drawCircle(Color(0xFFFF9C86).copy(alpha = .75f), r * .13f, m + Offset(side * r * .58f, r * .26f))
        }
        drawArc(INK, 20f, 140f, false, m + Offset(-r * .24f, r * .02f), Size(r * .48f, r * .38f), style = Stroke(r * .06f, cap = StrokeCap.Round))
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
    val ink = if (on) INK else MaterialTheme.colorScheme.onBackground
    Surface(click, modifier.graphicsLayer { scaleX = size; scaleY = size }, shape = RoundedCornerShape(26.dp), color = back, contentColor = ink, border = if (on) null else BorderStroke(1.5.dp, g.color.copy(alpha = .55f)), interactionSource = touch) {
        Row(Modifier.padding(16.dp).heightIn(min = 64.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Canvas(Modifier.size(54.dp)) { sign(kind, if (on) INK else g.color, if (on) g.color else INK) }
            Column {
                Text(say(g.en, g.ms), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                Text(say(g.aboutEn, g.aboutMs), color = ink.copy(alpha = .8f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
/** A note, building blocks or a smile, on a round badge. */
private fun DrawScope.sign(kind: Int, badge: Color, line: Color) {
    val u = size.width
    drawCircle(badge)
    when (kind) {
        0 -> { drawLine(line, Offset(u * .41f, u * .68f), Offset(u * .41f, u * .3f), u * .07f, StrokeCap.Round); drawLine(line, Offset(u * .69f, u * .62f), Offset(u * .69f, u * .25f), u * .07f, StrokeCap.Round)
            drawLine(line, Offset(u * .41f, u * .31f), Offset(u * .69f, u * .25f), u * .1f, StrokeCap.Round); drawCircle(line, u * .1f, Offset(u * .34f, u * .68f)); drawCircle(line, u * .1f, Offset(u * .62f, u * .62f)) }
        1 -> listOf(Offset(.25f, .5f), Offset(.51f, .5f), Offset(.38f, .24f)).forEach { drawRoundRect(line, Offset(it.x * u, it.y * u), Size(u * .235f, u * .235f), CornerRadius(u * .05f)) }
        else -> { drawCircle(line, u * .06f, Offset(u * .36f, u * .42f)); drawCircle(line, u * .06f, Offset(u * .64f, u * .42f)); drawArc(line, 15f, 150f, false, Offset(u * .29f, u * .3f), Size(u * .42f, u * .42f), style = Stroke(u * .07f, cap = StrokeCap.Round)) }
    }
}

@Composable
private fun KidsRow(s: KidsState, ch: Channel, color: Color, quality: Int) = Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
    val context = LocalContext.current
    val list = s.lists[ch.id]
    val ground = MaterialTheme.colorScheme.onBackground
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Text(ch.name, color = ground, fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.titleLarge)
        Text(say("Official channel", "Saluran rasmi"), color = ground.copy(alpha = .62f), maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
    val shape = RoundedCornerShape(24.dp)
    if (list == null && ch.id in s.lists) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(say("This channel could not be loaded.", "Saluran ini tidak dapat dimuatkan."), color = ground.copy(alpha = .75f)); TextButton({ s.again++ }) { Text(say("Try again", "Cuba lagi")) }
    } else if (list == null) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(3) { Box(Modifier.size(256.dp, 144.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .6f), shape)) } }
    else LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), flingBehavior = rememberGlide()) {
        items(list, key = { it.id }) { v ->
            val touch = remember { MutableInteractionSource() }
            val down = touch.collectIsPressedAsState().value
            val size by animateFloatAsState(if (down) .96f else 1f, spring(.5f, 500f), label = "card")
            Column(Modifier.width(256.dp).graphicsLayer { scaleX = size; scaleY = size }.clickable(touch, null) {
                if (s.app?.state != READY || !openKids(context, v.id)) s.ask = v
            }, Arrangement.spacedBy(6.dp)) {
                ContentPicture(remember(v.id) { v.content("YouTube Kids") }, if (quality == 1) 0 else quality, Modifier.fillMaxWidth().height(144.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).border(if (down) 3.dp else 0.dp, if (down) color else Color.Transparent, shape))
                Text(v.title, Modifier.padding(horizontal = 6.dp), color = ground, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun Parents(app: KidsApp?) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .8f), contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp)) {
            Text(say("For parents", "Untuk ibu bapa"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(say("Videos open in YouTube Kids and do not play here. Some of them may not be available in YouTube Kids. Parental controls, time limits and accounts stay in YouTube Kids and Google Family Link; CinematicOS does not change them.",
                "Video dibuka dalam YouTube Kids dan tidak dimainkan di sini. Sesetengah video mungkin tiada dalam YouTube Kids. Kawalan ibu bapa, had masa dan akaun kekal dalam YouTube Kids dan Google Family Link; CinematicOS tidak mengubahnya."),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = .8f), style = MaterialTheme.typography.bodyMedium)
            TextButton({ openWeb(context, KIDS_HELP) }) { Text(say("Google's guide to parental controls", "Panduan kawalan ibu bapa daripada Google")) }
        }
    }
}

@Composable
private fun AskWhere(v: Trailer, app: KidsApp?, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    val context = LocalContext.current
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 600.dp), shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.padding(26.dp), Arrangement.spacedBy(14.dp)) {
            Text(v.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            Text(say("The YouTube Kids app cannot open this here. The official website can. A parent sets it up the first time. If the browser shows another page, turn on its desktop site option.",
                "App YouTube Kids tidak dapat membukanya di sini. Laman web rasminya boleh. Ibu bapa perlu menyediakannya pada kali pertama. Jika pelayar memaparkan halaman lain, hidupkan pilihan laman desktop."), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button({ close(); openWeb(context, page(v.id)) }) { Text(say("Open website", "Buka laman web")) }
                if (app != null && app.state == MISSING) FilledTonalButton({ close(); getKids(context, app) }) { Text(if (app.play) say("Install app", "Pasang app") else say("About the app", "Tentang app")) }
                TextButton(close) { Text(say("Close", "Tutup")) }
            }
        }
    }
}
