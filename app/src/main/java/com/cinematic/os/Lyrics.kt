package com.cinematic.os

import android.content.Context
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.net.Uri
import android.os.SystemClock
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * Words of the playing song. A file the person added for that song comes first, then the music app itself, but only few apps
 * hand their words to others. After that
 * comes LRCLIB, an open lyrics database with a public interface: song, artist and length are sent, nothing else.
 * No other app's screen and no search page is read.
 */

class LyricLine(val at: Long, val text: String)
/** [timed] is false when the words are known but not when each line is sung. [near] means the length differs a little from the playing version. */
class Lyrics(val lines: List<LyricLine>, val timed: Boolean, val from: String, val near: Boolean = false)

private const val SEEKING = 0; private const val FOUND = 1; private const val NOTHING = 2; private const val OFFLINE = 3; private const val NO_WORDS = 4
class LyricState(val note: Int, val lyrics: Lyrics? = null, val retry: () -> Unit = {})

private val STAMP = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")
private val INNER = Regex("<\\d{1,3}:[\\d.:]+>")
private val OFFSET = Regex("\\[offset:\\s*([+-]?\\d+)\\s*\\]", RegexOption.IGNORE_CASE)

/** Reads the common "[01:23.45] words" form. One line may carry several times. */
fun parseLrc(text: String): List<LyricLine> {
    val early = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    return text.lines().flatMap { raw ->
        val words = raw.replace(STAMP, "").replace(INNER, "").trim()
        STAMP.findAll(raw).map { m ->
            val part = m.groupValues[3]
            val ms = if (part.isEmpty()) 0L else part.padEnd(3, '0').toLong()
            LyricLine((m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 + ms - early).coerceAtLeast(0L), words)
        }.toList()
    }.sortedBy { it.at }.distinctBy { it.at }
}

/** Words that the music app itself sends along with the song, or null. There is no fixed name for them, so every field called "lyric" counts. */
fun ownWords(data: MediaMetadata?): String? = data?.keySet()?.filter { it.contains("lyric", true) }
    ?.firstNotNullOfOrNull { k -> runCatching { data.getText(k)?.toString() }.getOrNull()?.takeIf { it.isNotBlank() } }

object LyricBook {
    private val EXTRA = Regex("[(\\[（【][^)\\]）】]*(official|video|audio|lyric|lirik|visuali|remaster|live|\\bhd\\b|\\b4k\\b|\\bmv\\b|m/v|feat|\\bft\\b|\\bost\\b|version)[^)\\]）】]*[)\\]）】]", RegexOption.IGNORE_CASE)
    private val GUEST = Regex("\\s+(feat\\.?|ft\\.?)\\s.*$", RegexOption.IGNORE_CASE)
    private val CHANNEL = Regex("(\\s+-\\s+topic|\\s*vevo)$", RegexOption.IGNORE_CASE)
    private val MORE = Regex("\\s*(,|&|;|、|\\sx\\s|\\sfeat\\.?\\s|\\sft\\.?\\s).*$", RegexOption.IGNORE_CASE)

    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    fun clean(title: String) = title.replace(EXTRA, " ").substringBefore(" | ").replace(GUEST, "").replace(Regex("\\s+"), " ").trim().ifEmpty { title.trim() }
    fun first(artist: String) = artist.replace(CHANNEL, "").trim().let { a -> a.replace(MORE, "").trim().ifEmpty { a } }
    private fun JSONObject.word(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.synced() = word("syncedLyrics").isNotBlank()

    /** The same song, by the same artist. Anything less sure is refused, because wrong words are worse than none. */
    private fun fits(r: JSONObject, title: String, artist: String): Boolean {
        val a = plain(clean(r.word("trackName"))); val b = plain(title)
        val x = plain(r.word("artistName")); val y = plain(artist)
        if (a.isEmpty() || b.isEmpty() || x.isEmpty() || y.isEmpty()) return false
        return (a == b || minOf(a.length, b.length) >= 5 && (a.startsWith(b) || b.startsWith(a))) && (x.contains(y) || y.contains(x))
    }

    private suspend fun ask(path: String, vararg values: Pair<String, String>): String? = withContext(Dispatchers.IO) {
        val c = URL("https://lrclib.net/api/$path?" + values.joinToString("&") { "${it.first}=${Uri.encode(it.second)}" }).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "CinematicOS/6.0 (Android tablet launcher)")
        try {
            when (val code = c.responseCode) {
                200 -> c.inputStream.use { it.readBytes().decodeToString() }
                400, 404 -> null
                else -> throw IOException("answer $code")
            }
        } finally { c.disconnect() }
    }
    private suspend fun search(title: String, artist: String): List<JSONObject> {
        if (title.isEmpty() || artist.isEmpty()) return emptyList()
        val a = JSONArray(ask("search", "track_name" to title, "artist_name" to artist) ?: return emptyList())
        return List(a.length()) { a.getJSONObject(it) }.filter { fits(it, title, artist) }
    }

    private suspend fun look(title: String, artist: String, seconds: Int): JSONObject? {
        val name = clean(title); val who = first(artist)
        val found = mutableListOf<JSONObject>()
        if (seconds > 0 && artist.isNotBlank()) ask("get", "track_name" to title, "artist_name" to artist, "duration" to "$seconds")?.let { found += JSONObject(it) }
        if (found.none { it.synced() }) found += search(name, who)
        // Video titles are often written "Artist - Song"
        if (found.none { it.synced() } && " - " in name) found += search(name.substringAfter(" - ").trim(), first(name.substringBefore(" - ")))
        fun away(r: JSONObject) = if (seconds > 0) abs(r.optDouble("duration", 0.0) - seconds) else 0.0
        return found.minByOrNull { away(it) + if (it.synced() && away(it) <= 15) 0 else if (it.word("plainLyrics").isNotBlank()) 1000 else 2000 }
    }

    private fun file(c: Context, key: String) = File(File(c.cacheDir, "lyrics").apply { mkdirs() }, MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) })

    suspend fun find(c: Context, title: String, artist: String, seconds: Int): LyricState = withContext(Dispatchers.IO) {
        val file = file(c, "$title|$artist|$seconds")
        // An empty answer is asked again after three days
        val kept = if (file.exists() && (file.length() > 4 || System.currentTimeMillis() - file.lastModified() < 3 * 86_400_000L)) runCatching { JSONObject(file.readText()) }.getOrNull() else null
        val r = kept ?: try { look(title, artist, seconds) ?: JSONObject() } catch (e: CancellationException) { throw e } catch (e: Exception) { return@withContext LyricState(OFFLINE) }
        if (kept == null) runCatching {
            file.writeText(r.toString())
            file.parentFile?.listFiles()?.sortedByDescending { it.lastModified() }?.drop(200)?.forEach { it.delete() }
        }
        if (r.optBoolean("instrumental")) return@withContext LyricState(NO_WORDS)
        val away = if (seconds > 0) abs(r.optDouble("duration", 0.0) - seconds) else 9.0
        val timed = if (away <= 15) parseLrc(r.word("syncedLyrics")) else emptyList()
        if (timed.isNotEmpty()) return@withContext LyricState(FOUND, Lyrics(timed, true, "LRCLIB", away > 3))
        val words = r.word("plainLyrics").ifBlank { r.word("syncedLyrics").replace(STAMP, "") }
        if (words.isBlank()) LyricState(NOTHING) else LyricState(FOUND, Lyrics(words.lines().map { LyricLine(0, it.trim()) }, false, "LRCLIB"))
    }

    /** Goes up when a file was added or removed. */
    var added by mutableIntStateOf(0); private set
    private fun mineFile(c: Context, key: String) = File(File(c.filesDir, "lrc").apply { mkdirs() }, MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".lrc")
    /** The file the person chose for this song, or null. */
    fun mine(c: Context, key: String): Lyrics? = mineFile(c, key).takeIf { it.exists() }?.let { f -> runCatching { ownLyrics(f.readText()) }.getOrNull() }
    fun ownLyrics(text: String): Lyrics? {
        val from = say("your file", "fail anda")
        val timed = parseLrc(text)
        if (timed.isNotEmpty()) return Lyrics(timed, true, from)
        val lines = text.lines().map { it.trim() }.filter { !it.startsWith("[") }.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
        return if (lines.isEmpty()) null else Lyrics(lines.map { LyricLine(0, it) }, false, from)
    }
    /** Keeps a copy in the launcher. The original file is not changed. False when it holds no readable words. */
    suspend fun keep(c: Context, key: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = c.contentResolver.openInputStream(uri)!!.use { it.readNBytesUpTo(400_000) }
            // Text only: a picture or a song chosen by mistake holds zero bytes
            if (bytes.any { it == 0.toByte() }) return@runCatching false
            val text = bytes.decodeToString().removePrefix("\uFEFF")
            if (ownLyrics(text) == null) return@runCatching false
            mineFile(c, key).writeText(text); true
        }.getOrDefault(false)
    }.also { if (it) added++ }
    fun forget(c: Context, key: String) { mineFile(c, key).delete(); added++ }
    private fun java.io.InputStream.readNBytesUpTo(most: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val part = ByteArray(16_384)
        while (out.size() < most) { val n = read(part); if (n < 0) break; out.write(part, 0, n) }
        return out.toByteArray()
    }

    /** Correction made by the person for one song, in milliseconds. */
    fun shift(c: Context, key: String) = c.getSharedPreferences("lyrics", Context.MODE_PRIVATE).getLong(key, 0L)
    fun shift(c: Context, key: String, value: Long) = c.getSharedPreferences("lyrics", Context.MODE_PRIVATE).edit().run { if (value == 0L) remove(key) else putLong(key, value) }.apply()
}

@Composable
fun rememberLyrics(on: Boolean, title: String?, artist: String, length: Long, own: String?, app: String): LyricState {
    val context = LocalContext.current
    var again by remember { mutableIntStateOf(0) }
    val seconds = (length / 1000f).roundToInt()
    val state by produceState(LyricState(SEEKING), on, title, artist, seconds, own, again, LyricBook.added) {
        if (!on || title.isNullOrBlank()) { value = LyricState(NOTHING); return@produceState }
        withContext(Dispatchers.IO) { LyricBook.mine(context, "$title|$artist") }?.let { value = LyricState(FOUND, it); return@produceState }
        if (own != null) {
            val lines = parseLrc(own)
            if (lines.isNotEmpty()) { value = LyricState(FOUND, Lyrics(lines, true, app)); return@produceState }
            // A single line is the one being sung now; the app changes it by itself
            if ('\n' !in own.trim()) { value = LyricState(FOUND, Lyrics(listOf(LyricLine(0, own.trim())), true, app)); return@produceState }
        }
        value = LyricState(SEEKING)
        delay(500) // song, artist and length often arrive one after another
        val found = LyricBook.find(context, title, artist, seconds)
        value = if (found.lyrics?.timed != true && own != null) LyricState(FOUND, Lyrics(own.lines().map { LyricLine(0, it.trim()) }, false, app)) else LyricState(found.note, found.lyrics) { again++ }
    }
    return state
}

fun songTime(state: PlaybackState?): Long {
    if (state == null) return 0L
    val since = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) SystemClock.elapsedRealtime() - state.lastPositionUpdateTime else 0L
    return state.position + (since * state.playbackSpeed).toLong()
}

/** Number of the line being sung, -1 before the first. It sleeps until the next line instead of checking all the time. */
@Composable
fun rememberLine(l: Lyrics, state: PlaybackState?, shift: Long): Int {
    var at by remember(l) { mutableIntStateOf(-1) }
    val playing = state?.state == PlaybackState.STATE_PLAYING
    WhileVisible(listOf(l, playing, state?.position, state?.lastPositionUpdateTime, state?.playbackSpeed, shift)) {
        while (true) {
            // The change takes a moment to show, so it starts a little early
            val now = songTime(state) + shift + 180
            at = l.lines.indexOfLast { it.at <= now }
            val next = l.lines.getOrNull(at + 1)
            if (!playing || next == null) break
            delay(((next.at - now) / (state?.playbackSpeed ?: 1f).coerceAtLeast(.25f)).toLong().coerceIn(20L, 10_000L))
        }
    }
    return at
}

private class Verse(val at: Int, val before: String, val now: String, val after: String)

/** The line before, the line being sung in large letters, and the line after it. They slide up together when the song moves on. */
@Composable
fun LyricLines(l: Lyrics, at: Int, main: TextUnit, side: TextUnit, modifier: Modifier = Modifier, rows: Int = 3) {
    fun line(i: Int) = l.lines.getOrNull(i)?.text?.ifEmpty { "♪" }.orEmpty()
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    val shadow = Shadow(Color.Black.copy(alpha = .4f), Offset(0f, 2f), 14f)
    AnimatedContent(Verse(at, line(at - 1), if (at < 0) "♪" else line(at), line(at + 1)), modifier, contentKey = { "${it.at}|${it.now}" }, contentAlignment = Alignment.CenterStart, label = "lyrics", transitionSpec = {
        val up = if (targetState.at >= initialState.at) 1 else -1
        val enter = if (calm) fadeIn(tween(250)) else slideInVertically(tween(450, easing = FastOutSlowInEasing)) { it * up / 4 } + fadeIn(tween(380))
        val exit = if (calm) fadeOut(tween(200)) else slideOutVertically(tween(450, easing = FastOutSlowInEasing)) { -it * up / 4 } + fadeOut(tween(220))
        enter togetherWith exit using SizeTransform(clip = false)
    }) { v ->
        Column(verticalArrangement = Arrangement.spacedBy((main.value * .16f).dp)) {
            val small = TextStyle(color = Color.White.copy(alpha = .8f), fontSize = side, lineHeight = side * 1.25f, fontWeight = FontWeight.SemiBold, shadow = shadow)
            Text(v.before, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(v.now, style = TextStyle(color = Color.White, fontSize = main, lineHeight = main * 1.12f, fontWeight = FontWeight.ExtraBold, shadow = shadow), maxLines = rows, overflow = TextOverflow.Ellipsis)
            Text(v.after, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Lets the person add an LRC file of their own to the playing song, or take it away again. */
@Composable
fun LrcButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The song at the moment of the press: another one may be playing when the file comes back
    var song by rememberSaveable { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && song.isNotEmpty()) scope.launch {
            val ok = LyricBook.keep(context, song, uri)
            Toast.makeText(context, if (ok) say("Lyrics added to this song", "Lirik ditambah pada lagu ini") else say("This file holds no lyrics that can be read", "Fail ini tiada lirik yang boleh dibaca"), Toast.LENGTH_SHORT).show()
        }
    }
    val now = "${SongNow.title}|${SongNow.artist}"
    val has = remember(now, LyricBook.added) { LyricBook.mine(context, now) != null }
    if (SongNow.title.isNotEmpty()) TextButton({ if (has) LyricBook.forget(context, now) else { song = now; runCatching { pick.launch(arrayOf("*/*")) } } }) {
        Text(if (has) say("Remove LRC file", "Buang fail LRC") else say("Add LRC file", "Tambah fail LRC"), color = Color.White)
    }
}

/** The words inside the music control. A tap opens them on the whole screen. */
@Composable
fun LyricStrip(s: LyricState, at: Int) = Box(Modifier.fillMaxWidth().animateContentSize(tween(350)), Alignment.CenterStart) {
    val l = s.lyrics
    val open = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.medium)).clickable(onClickLabel = say("Open lyrics", "Buka lirik")) { SongNow.full = true }
    val quiet = Color.White.copy(alpha = .68f)
    when {
        l != null && l.timed -> Box(open.height(140.dp).semantics { contentDescription = say("Lyrics", "Lirik") }, Alignment.CenterStart) { LyricLines(l, at, 32.sp, 16.sp, Modifier.fillMaxWidth(), 2) }
        l != null -> Text(say("Lyrics without timing. Tap to read.", "Lirik tanpa masa. Ketik untuk baca."), open.padding(vertical = 12.dp), color = Color.White)
        s.note == SEEKING -> Text(say("Looking for lyrics…", "Mencari lirik…"), color = quiet, style = MaterialTheme.typography.bodyMedium)
        s.note == NO_WORDS -> Text(say("Instrumental, no lyrics", "Instrumental, tiada lirik"), color = quiet, style = MaterialTheme.typography.bodyMedium)
        s.note == OFFLINE -> Row(verticalAlignment = Alignment.CenterVertically) { Text(say("Lyrics could not load.", "Lirik tidak dapat dimuatkan."), color = quiet, style = MaterialTheme.typography.bodyMedium); TextButton(s.retry) { Text(say("Try again", "Cuba lagi"), color = Color.White) } }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(say("No lyrics found for this song", "Tiada lirik dijumpai untuk lagu ini"), color = quiet, style = MaterialTheme.typography.bodyMedium)
            LrcButton()
        }
    }
}

@Composable
private fun Clock() {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(60_000L - System.currentTimeMillis() % 60_000 + 50) } }
    val locale = Locale(say("en", "ms"))
    val line = with(LocalDensity.current) { 2.dp.toPx() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)).uppercase(locale), color = Color.White.copy(alpha = .9f), fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, style = MaterialTheme.typography.labelLarge)
        Text(now.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm")), style = TextStyle(color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Bold, drawStyle = Stroke(line)))
    }
}

/** Cover on the left, words on the right, the cover's own colours moving behind both. */
@Composable
fun LyricsScreen(close: () -> Unit) {
    BackHandler(onBack = close)
    val view = LocalView.current
    DisposableEffect(SongNow.playing) { view.keepScreenOn = SongNow.playing; onDispose { view.keepScreenOn = false } }
    val style = LocalSongWall.current
    CompositionLocalProvider(LocalContentColor provides Color.White, LocalSongWall provides if (style == 1) 1 else 2) {
        // Touches stay here and do not reach the page below
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
            SongWallpaper(SongNow.key, SongNow.art, SongNow.playing, Modifier.fillMaxSize(), onTop = true)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .22f)))))
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 40.dp, vertical = 24.dp)) {
                val wide = maxWidth > maxHeight
                val side = if (wide) minOf(maxHeight * .6f, maxWidth * .36f) else minOf(maxWidth * .6f, maxHeight * .36f)
                val main = if (wide) minOf(maxWidth.value * .046f, 64f).coerceAtLeast(30f).sp else minOf(maxWidth.value * .062f, 56f).coerceAtLeast(28f).sp
                val s = SongNow.words
                val cover: @Composable () -> Unit = {
                    val shape = RoundedCornerShape(28.dp)
                    Box(Modifier.size(side).clip(shape).background(Color.White.copy(alpha = .12f)).border(2.dp, Color.White.copy(alpha = .55f), shape)) {
                        SongNow.art?.let { a -> Image(remember(SongNow.key) { a.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Box(Modifier.fillMaxSize(), Alignment.Center) { LineIcon("music", size = 64.dp) }
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .72f)))).padding(start = 20.dp, end = 20.dp, top = 44.dp, bottom = 18.dp)) {
                            Text(SongNow.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                            Text(SongNow.artist, color = Color.White.copy(alpha = .85f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                val words: @Composable (Modifier) -> Unit = { m ->
                    Box(m, Alignment.CenterStart) {
                        val l = s?.lyrics
                        when {
                            l != null && l.timed -> LyricLines(l, SongNow.line, main, (main.value * .42f).sp, Modifier.fillMaxWidth())
                            l != null -> Column(Modifier.fillMaxSize().smoothScroll(), Arrangement.spacedBy(6.dp)) { l.lines.forEach { Text(it.text, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold) } }
                            s != null -> LyricStrip(s, -1)
                        }
                    }
                }
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Clock()
                    if (wide) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(52.dp), Alignment.CenterVertically) { cover(); words(Modifier.weight(1f)) }
                    else Column(Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(32.dp)) { cover(); words(Modifier.weight(1f).fillMaxWidth()) }
                    s?.lyrics?.let { l ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                            Text(say("Lyrics: ", "Lirik: ") + l.from + if (l.near) say(" · another version of the song, timing may differ", " · versi lagu lain, masa mungkin lari sedikit") else "",
                                Modifier.weight(1f), color = Color.White.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            if (l.timed && l.lines.size > 1) {
                                TextButton({ SongNow.move(-500) }) { Text(say("Later", "Lambatkan"), color = Color.White) }
                                Text((if (SongNow.shift > 0) "+" else "") + "%.1fs".format(SongNow.shift / 1000f), style = MaterialTheme.typography.labelLarge)
                                TextButton({ SongNow.move(500) }) { Text(say("Earlier", "Awalkan"), color = Color.White) }
                            }
                            LrcButton()
                        }
                    }
                }
                Surface(close, Modifier.align(Alignment.TopEnd).size(48.dp).semantics { contentDescription = say("Close lyrics", "Tutup lirik") }, shape = CircleShape, color = Color.White.copy(alpha = .16f), contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { LineIcon("close") } }
            }
        }
    }
}
